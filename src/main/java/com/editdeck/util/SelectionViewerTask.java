package com.editdeck.util;

import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.regions.Region;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Renders lightweight particle bounding boxes for active WorldEdit selections (Selection Viewer)
 * as well as schematic paste previews.
 */
public class SelectionViewerTask {

    private static final Particle.DustOptions SELECTION_DUST = new Particle.DustOptions(Color.fromRGB(0, 220, 255), 1.0f);
    private static final Particle.DustOptions SCHEMATIC_DUST = new Particle.DustOptions(Color.fromRGB(110, 255, 130), 1.0f);

    private final Plugin plugin;
    private final WorldEditHook worldEditHook;
    private final Set<UUID> activeSelectionViewers = ConcurrentHashMap.newKeySet();
    private final Map<UUID, SchematicBox> activeSchematicPreviews = new ConcurrentHashMap<>();
    private SchedulerUtil.TaskHandle task;

    public SelectionViewerTask(Plugin plugin, WorldEditHook worldEditHook) {
        this.plugin = plugin;
        this.worldEditHook = worldEditHook;
    }

    public void start(long intervalTicks) {
        stop();
        long period = Math.max(5L, intervalTicks);
        task = SchedulerUtil.runGlobalTimer(plugin, this::tick, period, period);
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        activeSelectionViewers.clear();
        activeSchematicPreviews.clear();
    }

    public boolean toggleSelectionViewer(Player player) {
        UUID uuid = player.getUniqueId();
        if (activeSelectionViewers.remove(uuid)) {
            return false;
        }
        activeSelectionViewers.add(uuid);
        return true;
    }

    public void enableSelectionViewer(Player player) {
        activeSelectionViewers.add(player.getUniqueId());
    }

    public boolean isSelectionViewerEnabled(UUID uuid) {
        return activeSelectionViewers.contains(uuid);
    }

    public boolean toggleSchematicPreview(Player player, String name, BlockVector3 dimensions, int durationSeconds) {
        Location loc = player.getLocation();
        return toggleSchematicPreview(player, name, dimensions,
                loc.getBlockX(), loc.getBlockY(), loc.getBlockZ(), durationSeconds);
    }

    public boolean toggleSchematicPreview(Player player, String name, BlockVector3 dimensions,
                                          int originX, int originY, int originZ, int durationSeconds) {
        UUID uuid = player.getUniqueId();
        SchematicBox existing = activeSchematicPreviews.get(uuid);
        if (existing != null && existing.name().equals(name)) {
            activeSchematicPreviews.remove(uuid);
            return false;
        }
        Location loc = player.getLocation();
        long expiresAt = System.currentTimeMillis() + (Math.max(5, durationSeconds) * 1000L);
        activeSchematicPreviews.put(uuid, new SchematicBox(
                name,
                loc.getWorld().getUID(),
                originX,
                originY,
                originZ,
                dimensions.x(),
                dimensions.y(),
                dimensions.z(),
                expiresAt
        ));
        return true;
    }

    public void clearPlayer(UUID uuid) {
        activeSelectionViewers.remove(uuid);
        activeSchematicPreviews.remove(uuid);
    }

    private void tick() {
        for (UUID uuid : activeSelectionViewers) {
            Player player = Bukkit.getPlayer(uuid);
            if (player == null) {
                activeSelectionViewers.remove(uuid);
                continue;
            }
            SchedulerUtil.runEntity(plugin, player, () -> {
                if (!player.isOnline() || !activeSelectionViewers.contains(uuid)) {
                    activeSelectionViewers.remove(uuid);
                    return;
                }
                drawSelectionFor(player);
            });
        }

        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, SchematicBox> entry : activeSchematicPreviews.entrySet()) {
            UUID uuid = entry.getKey();
            SchematicBox box = entry.getValue();
            Player player = Bukkit.getPlayer(uuid);
            if (player == null || now > box.expiresAt()) {
                activeSchematicPreviews.remove(uuid);
                continue;
            }
            SchedulerUtil.runEntity(plugin, player, () -> {
                if (!player.isOnline()
                        || now > box.expiresAt()
                        || activeSchematicPreviews.get(uuid) != box) {
                    activeSchematicPreviews.remove(uuid, box);
                    return;
                }
                drawSchematicBoxFor(player, box);
            });
        }
    }

    private void drawSelectionFor(Player player) {
        if (!player.isOnline()) {
            return;
        }
        Optional<Region> regionOpt = worldEditHook.getSelection(player);
        if (regionOpt.isPresent()) {
            Region region = regionOpt.get();
            BlockVector3 min = region.getMinimumPoint();
            BlockVector3 max = region.getMaximumPoint();
            drawBox(player, player.getWorld(),
                    min.x(), min.y(), min.z(),
                    max.x() + 1.0, max.y() + 1.0, max.z() + 1.0,
                    SELECTION_DUST);
        }
    }

    private void drawSchematicBoxFor(Player player, SchematicBox box) {
        if (!player.isOnline() || !player.getWorld().getUID().equals(box.worldId())) {
            return;
        }
        drawBox(player, player.getWorld(),
                box.x(), box.y(), box.z(),
                box.x() + box.width(), box.y() + box.height(), box.z() + box.length(),
                SCHEMATIC_DUST);
    }

    private void drawBox(Player player, World world,
                         double minX, double minY, double minZ,
                         double maxX, double maxY, double maxZ,
                         Particle.DustOptions dust) {
        double maxSpan = Math.max(maxX - minX, Math.max(maxY - minY, maxZ - minZ));
        double step = Math.max(0.5, maxSpan / 40.0);

        Location pLoc = player.getLocation();
        double maxDistSq = 96.0 * 96.0;

        // 4 edges along X
        for (double x = minX; x <= maxX; x += step) {
            spawnIfNear(player, pLoc, world, x, minY, minZ, maxDistSq, dust);
            spawnIfNear(player, pLoc, world, x, minY, maxZ, maxDistSq, dust);
            spawnIfNear(player, pLoc, world, x, maxY, minZ, maxDistSq, dust);
            spawnIfNear(player, pLoc, world, x, maxY, maxZ, maxDistSq, dust);
        }
        // 4 edges along Y
        for (double y = minY; y <= maxY; y += step) {
            spawnIfNear(player, pLoc, world, minX, y, minZ, maxDistSq, dust);
            spawnIfNear(player, pLoc, world, maxX, y, minZ, maxDistSq, dust);
            spawnIfNear(player, pLoc, world, minX, y, maxZ, maxDistSq, dust);
            spawnIfNear(player, pLoc, world, maxX, y, maxZ, maxDistSq, dust);
        }
        // 4 edges along Z
        for (double z = minZ; z <= maxZ; z += step) {
            spawnIfNear(player, pLoc, world, minX, minY, z, maxDistSq, dust);
            spawnIfNear(player, pLoc, world, maxX, minY, z, maxDistSq, dust);
            spawnIfNear(player, pLoc, world, minX, maxY, z, maxDistSq, dust);
            spawnIfNear(player, pLoc, world, maxX, maxY, z, maxDistSq, dust);
        }
    }

    private void spawnIfNear(Player player, Location pLoc, World world,
                             double x, double y, double z, double maxDistSq,
                             Particle.DustOptions dust) {
        double dx = x - pLoc.getX();
        double dy = y - pLoc.getY();
        double dz = z - pLoc.getZ();
        if (dx * dx + dy * dy + dz * dz <= maxDistSq) {
            player.spawnParticle(Particle.DUST, x, y, z, 1, 0, 0, 0, 0, dust);
        }
    }

    private record SchematicBox(
            String name,
            UUID worldId,
            int x,
            int y,
            int z,
            int width,
            int height,
            int length,
            long expiresAt
    ) {
    }
}
