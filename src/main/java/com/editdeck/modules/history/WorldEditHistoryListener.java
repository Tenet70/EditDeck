package com.editdeck.modules.history;

import com.editdeck.plugin.EditDeckPlugin;
import com.editdeck.util.WorldEditHook;
import com.sk89q.worldedit.EditSession;
import com.sk89q.worldedit.event.extent.EditSessionEvent;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.regions.Region;
import com.sk89q.worldedit.util.eventbus.Subscribe;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;

import java.util.Optional;
import java.util.UUID;

/**
 * Listens to WorldEdit commands and EditSession events to populate EditHistoryManager.
 */
public class WorldEditHistoryListener implements Listener {

    private final EditDeckPlugin plugin;

    public WorldEditHistoryListener(EditDeckPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerCommand(PlayerCommandPreprocessEvent event) {
        String msg = event.getMessage().trim();
        if (msg.startsWith("//") || msg.toLowerCase().startsWith("/we ") || msg.toLowerCase().startsWith("/worldedit ")) {
            plugin.getEditHistoryManager().setLastCommandSummary(event.getPlayer().getUniqueId(), msg);
        }
    }

    @Subscribe
    public void onEditSession(EditSessionEvent event) {
        if (!plugin.getConfigManager().isHistoryEnabled()) {
            return;
        }
        if (event.getStage() != EditSession.Stage.BEFORE_HISTORY) {
            return;
        }
        if (event.getActor() == null || !event.getActor().isPlayer()) {
            return;
        }

        UUID playerId = event.getActor().getUniqueId();
        String worldName = event.getWorld() != null ? event.getWorld().getName() : "unknown";
        String summary = plugin.getEditHistoryManager().consumeCommandSummary(playerId);

        // Skip duplicate recording if EditDeck already recorded a manual edit command
        if (summary.equals("WorldEdit EditSession")) {
            Player bukkitPlayer = Bukkit.getPlayer(playerId);
            if (bukkitPlayer == null) {
                return;
            }
            recordFromPlayer(bukkitPlayer, worldName, summary);
        } else {
            Player bukkitPlayer = Bukkit.getPlayer(playerId);
            if (bukkitPlayer != null) {
                recordFromPlayer(bukkitPlayer, worldName, summary);
            }
        }
    }

    private void recordFromPlayer(Player player, String worldName, String summary) {
        Optional<Region> regionOpt = plugin.getWorldEditHook().getSelection(player);
        String bounds;
        double cx, cy, cz;
        long approxBlocks;
        if (regionOpt.isPresent()) {
            Region r = regionOpt.get();
            bounds = WorldEditHook.formatBounds(r);
            BlockVector3 min = r.getMinimumPoint();
            BlockVector3 max = r.getMaximumPoint();
            cx = (min.x() + max.x()) / 2.0 + 0.5;
            cy = max.y() + 1.0;
            cz = (min.z() + max.z()) / 2.0 + 0.5;
            approxBlocks = r.getVolume();
        } else {
            Location loc = player.getLocation();
            bounds = String.format("(%d, %d, %d)", loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
            cx = loc.getX();
            cy = loc.getY();
            cz = loc.getZ();
            approxBlocks = 0L;
        }

        plugin.getEditHistoryManager().recordEdit(player.getUniqueId(), new EditRecord(
                System.currentTimeMillis(),
                worldName,
                bounds,
                cx, cy, cz,
                approxBlocks,
                summary
        ));
    }
}
