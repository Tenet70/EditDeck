package com.editdeck.gui;

import com.editdeck.plugin.ConfigManager;
import com.editdeck.plugin.EditDeckPlugin;
import com.editdeck.util.MessageUtil;
import com.editdeck.util.SchedulerUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

/**
 * Central inventory and player-cleanup listener for EditDeck GUIs.
 */
public class GuiListener implements Listener {

    private final EditDeckPlugin plugin;

    public GuiListener(EditDeckPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof MenuHolder holder) {
            holder.getMenu().handleClick(event);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof MenuHolder holder) {
            holder.getMenu().handleDrag(event);
        }
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof MenuHolder holder) {
            holder.getMenu().handleClose(event);
        }
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        ConfigManager cfg = plugin.getConfigManager();
        if (!player.hasPermission("editdeck.use")) {
            return;
        }

        if (cfg.isAutoEnableSelectionViewer()) {
            plugin.getSelectionViewerTask().enableSelectionViewer(player);
        }

        if (!cfg.isNotifyOnJoin()) {
            return;
        }

        SchedulerUtil.runEntityLater(plugin, player, () -> {
            if (!player.isOnline()) {
                return;
            }
            String prefix = cfg.getPrefix();
            if (!cfg.getJoinMessage().isBlank()) {
                MessageUtil.send(player, prefix, cfg.getJoinMessage());
            }
            if (cfg.isAutoEnableSelectionViewer()) {
                MessageUtil.send(player, prefix, "&7Selection Viewer is &aactive &7— your WorldEdit selection is highlighted (&f/ed viewer &7to toggle).");
            }
            if (Bukkit.getPluginManager().getPlugin("YamlDeck") != null && player.hasPermission("yamldeck.admin")) {
                MessageUtil.send(player, prefix, "&dYamlDeck &7is also loaded — use &f/yd &7to edit plugin configs.");
            }
            String url = cfg.getWebsiteUrl();
            String siteLine = cfg.getJoinWebsiteMessage();
            if (url != null && !url.isBlank() && siteLine != null && !siteLine.isBlank()) {
                Component msg = MessageUtil.color(prefix + siteLine.replace("{url}", url))
                        .clickEvent(ClickEvent.openUrl(url))
                        .hoverEvent(HoverEvent.showText(MessageUtil.color("&bClick to open &f" + url)));
                player.sendMessage(msg);
            }
        }, cfg.getBannerDelayTicks());
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        plugin.getSelectionViewerTask().clearPlayer(event.getPlayer().getUniqueId());
        plugin.getGhostPreviewManager().clearPreview(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        plugin.getGhostPreviewManager().clearPreview(event.getPlayer().getUniqueId());
    }
}
