package com.editdeck.proxy.velocity;

import com.editdeck.proxy.common.EditDeckBridgeProtocol;
import com.google.inject.Inject;
import com.velocitypowered.api.command.CommandManager;
import com.velocitypowered.api.command.CommandMeta;
import com.velocitypowered.api.command.SimpleCommand;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.PluginMessageEvent;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.event.proxy.ProxyShutdownEvent;
import com.velocitypowered.api.plugin.Plugin;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.ServerConnection;
import com.velocitypowered.api.proxy.messages.MinecraftChannelIdentifier;
import com.velocitypowered.api.proxy.server.RegisteredServer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.slf4j.Logger;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Built-in Velocity proxy companion for EditDeck.
 * Relays plugin messages over {@code editdeck:sync} between backend servers
 * and provides {@code /edproxy status|reload|ping}.
 */
@Plugin(
        id = "editdeck",
        name = "EditDeck",
        version = VelocityBuildInfo.VERSION,
        description = "Built-in Velocity proxy bridge for EditDeck.",
        authors = {"EditDeck"}
)
public class EditDeckVelocityPlugin {

    private static final long BACKEND_STATUS_TTL_MILLIS = 5 * 60 * 1000L;
    private static final MinecraftChannelIdentifier CHANNEL =
            MinecraftChannelIdentifier.from(EditDeckBridgeProtocol.CHANNEL);

    private final ProxyServer proxy;
    private final Logger logger;
    private final Map<String, BackendStatus> detectedBackends = new ConcurrentHashMap<>();

    @Inject
    public EditDeckVelocityPlugin(ProxyServer proxy, Logger logger) {
        this.proxy = proxy;
        this.logger = logger;
    }

    @Subscribe
    public void onProxyInitialize(ProxyInitializeEvent event) {
        proxy.getChannelRegistrar().register(CHANNEL);

        CommandManager cmdManager = proxy.getCommandManager();
        CommandMeta meta = cmdManager.metaBuilder("editdeckproxy")
                .aliases("edproxy", "ednet")
                .plugin(this)
                .build();
        cmdManager.register(meta, new ProxyAdminCommand());

        logger.info("EditDeck Velocity bridge enabled on channel '{}'.", EditDeckBridgeProtocol.CHANNEL);
    }

    @Subscribe
    public void onProxyShutdown(ProxyShutdownEvent event) {
        proxy.getChannelRegistrar().unregister(CHANNEL);
        detectedBackends.clear();
    }

    @Subscribe
    public void onPluginMessage(PluginMessageEvent event) {
        if (!CHANNEL.equals(event.getIdentifier())) {
            return;
        }
        // Only trust messages originating from a backend server, never directly from a client
        if (!(event.getSource() instanceof ServerConnection sourceServer)) {
            event.setResult(PluginMessageEvent.ForwardResult.handled());
            return;
        }

        byte[] data = event.getData();
        event.setResult(PluginMessageEvent.ForwardResult.handled());

        String sourceName = sourceServer.getServerInfo().getName();
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(data))) {
            String type = in.readUTF();
            switch (type) {
                case EditDeckBridgeProtocol.TYPE_PONG -> {
                    String version = in.readUTF();
                    String platform = in.readUTF();
                    detectedBackends.put(sourceName, new BackendStatus(version, platform, System.currentTimeMillis()));
                }
                case EditDeckBridgeProtocol.TYPE_PALETTE_SYNC,
                     EditDeckBridgeProtocol.TYPE_RELOAD_NETWORK,
                     EditDeckBridgeProtocol.TYPE_BROADCAST_NOTICE -> forwardToOthers(sourceName, data);
                default -> {
                }
            }
        } catch (IOException e) {
            logger.warn("Malformed EditDeck bridge packet from {}: {}", sourceName, e.getMessage());
        }
    }

    private void forwardToOthers(String excludeServer, byte[] data) {
        for (RegisteredServer server : proxy.getAllServers()) {
            if (server.getServerInfo().getName().equalsIgnoreCase(excludeServer)) {
                continue;
            }
            if (!server.getPlayersConnected().isEmpty()) {
                server.sendPluginMessage(CHANNEL, data);
            }
        }
    }

    private void broadcastToAll(byte[] data) {
        for (RegisteredServer server : proxy.getAllServers()) {
            if (!server.getPlayersConnected().isEmpty()) {
                server.sendPluginMessage(CHANNEL, data);
            }
        }
    }

    private record BackendStatus(String version, String platform, long lastSeenMs) {
    }

    private final class ProxyAdminCommand implements SimpleCommand {

        @Override
        public boolean hasPermission(Invocation invocation) {
            return invocation.source().hasPermission("editdeck.proxy.admin");
        }

        @Override
        public List<String> suggest(Invocation invocation) {
            if (invocation.arguments().length <= 1) {
                return List.of("status", "ping", "reload");
            }
            return List.of();
        }

        @Override
        public void execute(Invocation invocation) {
            String[] args = invocation.arguments();
            var source = invocation.source();

            if (args.length == 0 || args[0].equalsIgnoreCase("status")) {
                pruneStaleBackends();
                source.sendMessage(Component.text("[EditDeck-Velocity] ", NamedTextColor.AQUA)
                        .append(Component.text("Bridge active on channel " + EditDeckBridgeProtocol.CHANNEL, NamedTextColor.GREEN)));
                if (detectedBackends.isEmpty()) {
                    source.sendMessage(Component.text("No recent backend reports. Run /edproxy ping while a player is online.", NamedTextColor.GRAY));
                } else {
                    for (Map.Entry<String, BackendStatus> entry : detectedBackends.entrySet()) {
                        BackendStatus s = entry.getValue();
                        source.sendMessage(Component.text("- " + entry.getKey() + ": ", NamedTextColor.WHITE)
                                .append(Component.text(s.platform() + " (EditDeck v" + s.version() + ")", NamedTextColor.AQUA)));
                    }
                }
                return;
            }

            if (args[0].equalsIgnoreCase("ping")) {
                broadcastToAll(EditDeckBridgeProtocol.encodePing());
                source.sendMessage(Component.text("[EditDeck-Velocity] ", NamedTextColor.AQUA)
                        .append(Component.text("Sent ping to all populated backend servers.", NamedTextColor.YELLOW)));
                return;
            }

            if (args[0].equalsIgnoreCase("reload")) {
                String senderName = source.toString();
                if (source instanceof com.velocitypowered.api.proxy.Player p) {
                    senderName = p.getUsername();
                } else if (source instanceof com.velocitypowered.api.proxy.ConsoleCommandSource) {
                    senderName = "Console";
                }
                broadcastToAll(EditDeckBridgeProtocol.encodeReloadNetwork(senderName));
                source.sendMessage(Component.text("[EditDeck-Velocity] ", NamedTextColor.AQUA)
                        .append(Component.text("Broadcasted EditDeck reload to all populated backend servers.", NamedTextColor.GREEN)));
                return;
            }

            source.sendMessage(Component.text("Usage: /edproxy <status|ping|reload>", NamedTextColor.RED));
        }
    }

    private void pruneStaleBackends() {
        long cutoff = System.currentTimeMillis() - BACKEND_STATUS_TTL_MILLIS;
        detectedBackends.entrySet().removeIf(entry -> entry.getValue().lastSeenMs() < cutoff);
    }
}
