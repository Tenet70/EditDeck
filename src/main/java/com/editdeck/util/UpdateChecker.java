package com.editdeck.util;

import com.editdeck.plugin.EditDeckPlugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lightweight async SpigotMC update checker for resource 142095.
 */
public class UpdateChecker implements Listener {

    private static final String RESOURCE_ID = "142095";
    private static final String API_URL = "https://api.spigotmc.org/legacy/update.php?resource=" + RESOURCE_ID;
    private static final String RESOURCE_URL = "https://www.spigotmc.org/resources/" + RESOURCE_ID + "/";

    private final EditDeckPlugin plugin;
    private final Set<UUID> notifiedAdmins = ConcurrentHashMap.newKeySet();
    private volatile String latestVersion;

    public UpdateChecker(EditDeckPlugin plugin) {
        this.plugin = plugin;
    }

    public void checkAsync() {
        if (!plugin.getConfigManager().isUpdateCheckerEnabled()) {
            return;
        }
        String current = plugin.getPluginMeta().getVersion();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                HttpClient client = HttpClient.newBuilder()
                        .connectTimeout(Duration.ofSeconds(5))
                        .build();
                HttpRequest req = HttpRequest.newBuilder()
                        .uri(URI.create(API_URL))
                        .timeout(Duration.ofSeconds(5))
                        .GET()
                        .build();
                HttpResponse<String> resp = client.send(req, HttpResponse.BodyHandlers.ofString());
                if (resp.statusCode() != 200) {
                    return;
                }
                String remote = resp.body().trim();
                if (!remote.isEmpty() && isNewerVersion(current, remote)) {
                    this.latestVersion = remote;
                    plugin.getLogger().info("A new EditDeck update is available: v" + remote
                            + " (current: v" + current + ") — " + RESOURCE_URL);
                }
            } catch (Exception ignored) {
                // Silent fail when offline or SpigotMC API is unreachable
            }
        });
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        if (latestVersion == null) {
            return;
        }
        Player player = event.getPlayer();
        if (!player.hasPermission("editdeck.admin")) {
            return;
        }
        if (!notifiedAdmins.add(player.getUniqueId())) {
            return;
        }
        String prefix = plugin.getConfigManager().getPrefix();
        String current = plugin.getPluginMeta().getVersion();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!player.isOnline()) {
                return;
            }
            Component msg = MessageUtil.color(prefix + "&eUpdate available: &fv" + latestVersion
                            + " &7(current &fv" + current + "&7) — &b&nClick to download")
                    .clickEvent(ClickEvent.openUrl(RESOURCE_URL))
                    .hoverEvent(HoverEvent.showText(MessageUtil.color("&bOpen SpigotMC resource page")));
            player.sendMessage(msg);
        }, 40L);
    }

    private boolean isNewerVersion(String current, String remote) {
        String[] cParts = current.replaceAll("[^0-9.]", "").split("\\.");
        String[] rParts = remote.replaceAll("[^0-9.]", "").split("\\.");
        int len = Math.max(cParts.length, rParts.length);
        for (int i = 0; i < len; i++) {
            int c = i < cParts.length && !cParts[i].isEmpty() ? Integer.parseInt(cParts[i]) : 0;
            int r = i < rParts.length && !rParts[i].isEmpty() ? Integer.parseInt(rParts[i]) : 0;
            if (r > c) return true;
            if (r < c) return false;
        }
        return false;
    }
}
