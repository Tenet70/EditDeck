package com.editdeck.plugin;

import com.editdeck.modules.palette.PaletteEntry;
import com.editdeck.modules.palette.PaletteManager;
import com.editdeck.proxy.common.EditDeckBridgeProtocol;
import com.editdeck.util.MessageUtil;
import com.editdeck.util.SchedulerUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.plugin.messaging.PluginMessageListener;
import org.jetbrains.annotations.NotNull;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Backend plugin-messaging bridge for BungeeCord and Velocity proxies.
 * Uses the shared {@code editdeck:sync} channel for palette sync, network reloads, and status pings.
 */
public class ProxyBridgeListener implements PluginMessageListener {

    private final EditDeckPlugin plugin;
    private boolean registered = false;

    public ProxyBridgeListener(EditDeckPlugin plugin) {
        this.plugin = plugin;
    }

    public void register() {
        if (registered || !plugin.getConfigManager().isProxyEnabled()) {
            return;
        }
        var messenger = plugin.getServer().getMessenger();
        messenger.registerOutgoingPluginChannel(plugin, EditDeckBridgeProtocol.CHANNEL);
        messenger.registerIncomingPluginChannel(plugin, EditDeckBridgeProtocol.CHANNEL, this);
        registered = true;
    }

    public void unregister() {
        if (!registered) {
            return;
        }
        var messenger = plugin.getServer().getMessenger();
        messenger.unregisterOutgoingPluginChannel(plugin, EditDeckBridgeProtocol.CHANNEL);
        messenger.unregisterIncomingPluginChannel(plugin, EditDeckBridgeProtocol.CHANNEL, this);
        registered = false;
    }

    @Override
    public void onPluginMessageReceived(@NotNull String channel, @NotNull Player player, byte @NotNull [] message) {
        if (!EditDeckBridgeProtocol.CHANNEL.equals(channel) || !plugin.getConfigManager().isProxyEnabled()) {
            return;
        }
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(message))) {
            String type = in.readUTF();
            switch (type) {
                case EditDeckBridgeProtocol.TYPE_PING -> sendPong(player);
                case EditDeckBridgeProtocol.TYPE_PALETTE_SYNC -> handlePaletteSync(in);
                case EditDeckBridgeProtocol.TYPE_RELOAD_NETWORK -> handleReloadNetwork(in);
                case EditDeckBridgeProtocol.TYPE_BROADCAST_NOTICE -> handleBroadcastNotice(in);
                default -> {
                }
            }
        } catch (IOException e) {
            plugin.getLogger().warning("Malformed EditDeck proxy bridge packet: " + e.getMessage());
        }
    }

    private void sendPong(Player carrier) {
        byte[] payload = EditDeckBridgeProtocol.encodePong(
                plugin.getPluginMeta().getVersion(),
                SchedulerUtil.getPlatformName()
        );
        carrier.sendPluginMessage(plugin, EditDeckBridgeProtocol.CHANNEL, payload);
    }

    public boolean sendPaletteSync(Player player, String paletteName) {
        if (!registered || !plugin.getConfigManager().isProxySyncPalettes()) {
            return false;
        }
        Map<Integer, PaletteEntry> entries = plugin.getPaletteManager().getActivePalette(player.getUniqueId());
        if (entries.isEmpty()) {
            return false;
        }
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<Integer, PaletteEntry> entry : entries.entrySet()) {
            if (sb.length() > 0) {
                sb.append(';');
            }
            sb.append(entry.getKey())
                    .append(':')
                    .append(entry.getValue().getMaterial().name())
                    .append(':')
                    .append(entry.getValue().getWeight());
        }
        String pattern = plugin.getPaletteManager().buildPatternString(player.getUniqueId());
        byte[] payload = EditDeckBridgeProtocol.encodePaletteSync(
                player.getName(),
                paletteName,
                sb.toString(),
                pattern
        );
        player.sendPluginMessage(plugin, EditDeckBridgeProtocol.CHANNEL, payload);
        return true;
    }

    public boolean sendReloadNetwork(Player player) {
        if (!registered) {
            return false;
        }
        byte[] payload = EditDeckBridgeProtocol.encodeReloadNetwork(player.getName());
        player.sendPluginMessage(plugin, EditDeckBridgeProtocol.CHANNEL, payload);
        return true;
    }

    private void handlePaletteSync(DataInputStream in) throws IOException {
        if (!plugin.getConfigManager().isProxySyncPalettes()) {
            return;
        }
        String senderName = in.readUTF();
        String paletteName = in.readUTF();
        String serializedEntries = in.readUTF();
        String pattern = in.readUTF();

        List<String> entryList = new ArrayList<>();
        if (!serializedEntries.isBlank()) {
            for (String token : serializedEntries.split(";")) {
                String[] parts = token.split(":");
                if (parts.length == 3 && Material.matchMaterial(parts[1]) != null) {
                    entryList.add(token);
                }
            }
        }
        if (entryList.isEmpty()) {
            return;
        }

        SchedulerUtil.runGlobal(plugin, () -> {
            plugin.getPaletteManager().saveSyncedPreset(paletteName, entryList, pattern);
            String prefix = plugin.getConfigManager().getPrefix();
            notifyPlayers("editdeck.use", prefix, "&b[Network] &7Synced palette &f" + paletteName
                    + " &7from &f" + senderName + "&7.");
        });
    }

    private void handleReloadNetwork(DataInputStream in) throws IOException {
        String senderName = in.readUTF();
        SchedulerUtil.runGlobal(plugin, () -> {
            plugin.reload();
            plugin.getLogger().info("Reloaded EditDeck via proxy network command from " + senderName + ".");
            String prefix = plugin.getConfigManager().getPrefix();
            notifyPlayers("editdeck.admin", prefix, "&b[Network] &aEditDeck reloaded by &f"
                    + senderName + "&a.");
        });
    }

    private void handleBroadcastNotice(DataInputStream in) throws IOException {
        String notice = in.readUTF();
        if (notice.isBlank()) {
            return;
        }
        SchedulerUtil.runGlobal(plugin, () -> {
            String prefix = plugin.getConfigManager().getPrefix();
            notifyPlayers("editdeck.use", prefix, "&b[Network] &7" + notice);
        });
    }

    private void notifyPlayers(String permission, String prefix, String message) {
        for (Player online : Bukkit.getOnlinePlayers()) {
            SchedulerUtil.runEntity(plugin, online, () -> {
                if (online.isOnline() && online.hasPermission(permission)) {
                    MessageUtil.send(online, prefix, message);
                }
            });
        }
    }
}
