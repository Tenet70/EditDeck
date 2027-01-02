package com.editdeck.proxy.bungee;

import com.editdeck.proxy.common.EditDeckBridgeProtocol;
import net.md_5.bungee.api.ChatColor;
import net.md_5.bungee.api.CommandSender;
import net.md_5.bungee.api.chat.TextComponent;
import net.md_5.bungee.api.config.ServerInfo;
import net.md_5.bungee.api.connection.Server;
import net.md_5.bungee.api.event.PluginMessageEvent;
import net.md_5.bungee.api.plugin.Command;
import net.md_5.bungee.api.plugin.Listener;
import net.md_5.bungee.api.plugin.Plugin;
import net.md_5.bungee.event.EventHandler;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Built-in BungeeCord proxy companion for EditDeck.
 * Relays plugin messages over {@code editdeck:sync} between backend servers
 * and provides {@code /edproxy status|reload|ping}.
 */
public class EditDeckBungeePlugin extends Plugin implements Listener {

    private static final long BACKEND_STATUS_TTL_MILLIS = 5 * 60 * 1000L;
    private final Map<String, BackendStatus> detectedBackends = new ConcurrentHashMap<>();

    @Override
    public void onEnable() {
        getProxy().registerChannel(EditDeckBridgeProtocol.CHANNEL);
        getProxy().getPluginManager().registerListener(this, this);
        getProxy().getPluginManager().registerCommand(this, new ProxyAdminCommand());

        getLogger().info("EditDeck BungeeCord bridge v" + getDescription().getVersion()
                + " enabled on channel '" + EditDeckBridgeProtocol.CHANNEL + "'.");
    }

    @Override
    public void onDisable() {
        getProxy().unregisterChannel(EditDeckBridgeProtocol.CHANNEL);
        getProxy().getPluginManager().unregisterListener(this);
        detectedBackends.clear();
    }

    @EventHandler
    public void onPluginMessage(PluginMessageEvent event) {
        if (!EditDeckBridgeProtocol.CHANNEL.equals(event.getTag())) {
            return;
        }
        // Only trust messages originating from a backend server, never directly from a client
        if (!(event.getSender() instanceof Server sourceServer)) {
            event.setCancelled(true);
            return;
        }

        byte[] data = event.getData();
        event.setCancelled(true);

        String sourceName = sourceServer.getInfo().getName();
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
            getLogger().warning("Malformed EditDeck bridge packet from " + sourceName + ": " + e.getMessage());
        }
    }

    private void forwardToOthers(String excludeServer, byte[] data) {
        for (ServerInfo info : getProxy().getServers().values()) {
            if (info.getName().equalsIgnoreCase(excludeServer)) {
                continue;
            }
            if (!info.getPlayers().isEmpty()) {
                info.sendData(EditDeckBridgeProtocol.CHANNEL, data);
            }
        }
    }

    private void broadcastToAll(byte[] data) {
        for (ServerInfo info : getProxy().getServers().values()) {
            if (!info.getPlayers().isEmpty()) {
                info.sendData(EditDeckBridgeProtocol.CHANNEL, data);
            }
        }
    }

    private void pruneStaleBackends() {
        long cutoff = System.currentTimeMillis() - BACKEND_STATUS_TTL_MILLIS;
        detectedBackends.entrySet().removeIf(entry -> entry.getValue().lastSeenMs() < cutoff);
    }

    private record BackendStatus(String version, String platform, long lastSeenMs) {
    }

    private final class ProxyAdminCommand extends Command {

        ProxyAdminCommand() {
            super("editdeckproxy", "editdeck.proxy.admin", "edproxy", "ednet");
        }

        @Override
        public void execute(CommandSender sender, String[] args) {
            if (args.length == 0 || args[0].equalsIgnoreCase("status")) {
                pruneStaleBackends();
                sender.sendMessage(TextComponent.fromLegacy(
                        ChatColor.DARK_GRAY + "[" + ChatColor.AQUA + "EditDeck-Bungee" + ChatColor.DARK_GRAY + "] "
                                + ChatColor.GREEN + "Bridge active on channel " + ChatColor.WHITE
                                + EditDeckBridgeProtocol.CHANNEL + ChatColor.GRAY
                                + " (v" + getDescription().getVersion() + ")"
                ));
                if (detectedBackends.isEmpty()) {
                    sender.sendMessage(TextComponent.fromLegacy(
                            ChatColor.GRAY + "No recent backend reports. Run " + ChatColor.WHITE + "/edproxy ping"
                                    + ChatColor.GRAY + " while at least one player is online."
                    ));
                } else {
                    for (Map.Entry<String, BackendStatus> entry : detectedBackends.entrySet()) {
                        BackendStatus s = entry.getValue();
                        sender.sendMessage(TextComponent.fromLegacy(
                                ChatColor.GRAY + "- " + ChatColor.WHITE + entry.getKey()
                                        + ChatColor.GRAY + ": " + ChatColor.AQUA + s.platform()
                                        + ChatColor.GRAY + " (EditDeck v" + s.version() + ")"
                        ));
                    }
                }
                return;
            }

            if (args[0].equalsIgnoreCase("ping")) {
                broadcastToAll(EditDeckBridgeProtocol.encodePing());
                sender.sendMessage(TextComponent.fromLegacy(
                        ChatColor.DARK_GRAY + "[" + ChatColor.AQUA + "EditDeck-Bungee" + ChatColor.DARK_GRAY + "] "
                                + ChatColor.YELLOW + "Sent ping to all populated backend servers."
                ));
                return;
            }

            if (args[0].equalsIgnoreCase("reload")) {
                broadcastToAll(EditDeckBridgeProtocol.encodeReloadNetwork(sender.getName()));
                sender.sendMessage(TextComponent.fromLegacy(
                        ChatColor.DARK_GRAY + "[" + ChatColor.AQUA + "EditDeck-Bungee" + ChatColor.DARK_GRAY + "] "
                                + ChatColor.GREEN + "Broadcasted EditDeck reload to all populated backend servers."
                ));
                return;
            }

            sender.sendMessage(TextComponent.fromLegacy(
                    ChatColor.RED + "Usage: /edproxy <status|ping|reload>"
            ));
        }
    }
}
