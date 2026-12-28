package com.editdeck.modules.history;

import com.editdeck.plugin.EditDeckPlugin;
import com.editdeck.util.WorldEditHook;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.regions.Region;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks up to N recent WorldEdit operations per player in memory.
 */
public class EditHistoryManager {

    private final EditDeckPlugin plugin;
    private final Map<UUID, Deque<EditRecord>> historyMap = new ConcurrentHashMap<>();
    private final Map<UUID, String> lastCommandSummary = new ConcurrentHashMap<>();

    public EditHistoryManager(EditDeckPlugin plugin) {
        this.plugin = plugin;
    }

    public void setLastCommandSummary(UUID playerId, String summary) {
        lastCommandSummary.put(playerId, summary);
    }

    public String consumeCommandSummary(UUID playerId) {
        String summary = lastCommandSummary.remove(playerId);
        return summary != null ? summary : "WorldEdit EditSession";
    }

    public void recordEdit(UUID playerId, EditRecord record) {
        int maxEntries = plugin.getConfigManager().getMaxHistoryEntries();
        Deque<EditRecord> deque = historyMap.computeIfAbsent(playerId, k -> new ArrayDeque<>());
        synchronized (deque) {
            deque.addFirst(record);
            while (deque.size() > maxEntries) {
                deque.removeLast();
            }
        }
    }

    public void recordManualEdit(Player player, String summary, long affectedBlocks) {
        Optional<Region> regionOpt = plugin.getWorldEditHook().getSelection(player);
        String bounds;
        double cx, cy, cz;
        if (regionOpt.isPresent()) {
            Region r = regionOpt.get();
            bounds = WorldEditHook.formatBounds(r);
            BlockVector3 min = r.getMinimumPoint();
            BlockVector3 max = r.getMaximumPoint();
            cx = (min.x() + max.x()) / 2.0 + 0.5;
            cy = max.y() + 1.0;
            cz = (min.z() + max.z()) / 2.0 + 0.5;
        } else {
            Location loc = player.getLocation();
            bounds = String.format("(%d, %d, %d)", loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
            cx = loc.getX();
            cy = loc.getY();
            cz = loc.getZ();
        }
        recordEdit(player.getUniqueId(), new EditRecord(
                System.currentTimeMillis(),
                player.getWorld().getName(),
                bounds,
                cx, cy, cz,
                affectedBlocks,
                summary
        ));
    }

    public List<EditRecord> getHistory(UUID playerId) {
        Deque<EditRecord> deque = historyMap.get(playerId);
        if (deque == null) {
            return Collections.emptyList();
        }
        synchronized (deque) {
            return new ArrayList<>(deque);
        }
    }

    public void clearHistory(UUID playerId) {
        historyMap.remove(playerId);
    }
}
