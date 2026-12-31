package com.editdeck.hooks;

import com.editdeck.plugin.ConfigManager;
import com.editdeck.plugin.EditDeckPlugin;
import com.editdeck.util.MessageUtil;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.regions.Region;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.plugin.PluginManager;

import java.util.ArrayList;
import java.util.List;

/**
 * Central manager for optional third-party plugin integrations.
 * Never loads third-party classes unless the plugin is enabled.
 */
public class HookManager {

    private final EditDeckPlugin plugin;

    private WorldGuardHook worldGuardHook;
    private PlotSquaredHook plotSquaredHook;
    private CoreProtectHook coreProtectHook;
    private GriefPreventionHook griefPreventionHook;
    private PlaceholderAPIHook placeholderAPIHook;

    public HookManager(EditDeckPlugin plugin) {
        this.plugin = plugin;
    }

    public void init() {
        shutdown();

        ConfigManager cfg = plugin.getConfigManager();
        PluginManager pm = Bukkit.getPluginManager();
        List<String> active = new ArrayList<>();

        if (cfg.isHookWorldGuardEnabled() && pm.isPluginEnabled("WorldGuard")) {
            try {
                this.worldGuardHook = new WorldGuardHook();
                active.add("WorldGuard");
            } catch (Throwable t) {
                plugin.getLogger().warning("Could not hook into WorldGuard: " + t.getMessage());
            }
        }
        if (cfg.isHookPlotSquaredEnabled() && pm.isPluginEnabled("PlotSquared")) {
            try {
                this.plotSquaredHook = new PlotSquaredHook();
                active.add("PlotSquared");
            } catch (Throwable t) {
                plugin.getLogger().warning("Could not hook into PlotSquared: " + t.getMessage());
            }
        }
        if (cfg.isHookCoreProtectEnabled() && pm.isPluginEnabled("CoreProtect")) {
            try {
                CoreProtectHook cp = new CoreProtectHook();
                if (cp.isAvailable()) {
                    this.coreProtectHook = cp;
                    active.add("CoreProtect");
                } else {
                    plugin.getLogger().info("CoreProtect detected but API is unavailable/disabled; skipping hook.");
                }
            } catch (Throwable t) {
                plugin.getLogger().warning("Could not hook into CoreProtect: " + t.getMessage());
            }
        }
        if (cfg.isHookGriefPreventionEnabled() && pm.isPluginEnabled("GriefPrevention")) {
            try {
                this.griefPreventionHook = new GriefPreventionHook();
                active.add("GriefPrevention");
            } catch (Throwable t) {
                plugin.getLogger().warning("Could not hook into GriefPrevention: " + t.getMessage());
            }
        }
        if (cfg.isHookPlaceholderApiEnabled() && pm.isPluginEnabled("PlaceholderAPI")) {
            try {
                this.placeholderAPIHook = new PlaceholderAPIHook(plugin);
                active.add("PlaceholderAPI");
            } catch (Throwable t) {
                plugin.getLogger().warning("Could not hook into PlaceholderAPI: " + t.getMessage());
            }
        }

        plugin.getLogger().info("Active hooks: " + (active.isEmpty() ? "None" : String.join(", ", active)));
    }

    public void shutdown() {
        if (placeholderAPIHook != null) {
            try {
                placeholderAPIHook.unregister();
            } catch (Exception ignored) {
            }
            placeholderAPIHook = null;
        }
        worldGuardHook = null;
        plotSquaredHook = null;
        coreProtectHook = null;
        griefPreventionHook = null;
    }

    public WorldGuardHook getWorldGuardHook() {
        return worldGuardHook;
    }

    public PlotSquaredHook getPlotSquaredHook() {
        return plotSquaredHook;
    }

    public CoreProtectHook getCoreProtectHook() {
        return coreProtectHook;
    }

    public GriefPreventionHook getGriefPreventionHook() {
        return griefPreventionHook;
    }

    /**
     * Checks protection hooks for a single location.
     */
    public boolean canModifyLocation(Player player, Location location) {
        if (player.hasPermission("editdeck.bypass.protection")) {
            return true;
        }
        ConfigManager cfg = plugin.getConfigManager();
        if (worldGuardHook != null && cfg.isHookWorldGuardEnforce() && !worldGuardHook.canBuild(player, location)) {
            return false;
        }
        if (plotSquaredHook != null && cfg.isHookPlotSquaredEnforce() && !plotSquaredHook.canBuild(player, location)) {
            return false;
        }
        if (griefPreventionHook != null && cfg.isHookGriefPreventionEnforce() && !griefPreventionHook.canBuild(player, location)) {
            return false;
        }
        return true;
    }

    /**
     * Fast protection check across a WorldEdit Region (samples 8 corners + center + grid steps on large regions).
     * Sends a clear chat message and returns false if any protection hook denies access.
     */
    public boolean checkRegionAccess(Player player, Region region) {
        if (player.hasPermission("editdeck.bypass.protection")) {
            return true;
        }
        if (worldGuardHook == null && plotSquaredHook == null && griefPreventionHook == null) {
            return true;
        }

        World world = player.getWorld();
        BlockVector3 min = region.getMinimumPoint();
        BlockVector3 max = region.getMaximumPoint();

        // Always check all 8 corners + center first
        int[] xs = {min.x(), max.x()};
        int[] ys = {min.y(), max.y()};
        int[] zs = {min.z(), max.z()};
        for (int x : xs) {
            for (int y : ys) {
                for (int z : zs) {
                    if (!canModifyLocation(player, new Location(world, x, y, z))) {
                        denyProtection(player);
                        return false;
                    }
                }
            }
        }

        Location center = new Location(world,
                (min.x() + max.x()) / 2.0,
                (min.y() + max.y()) / 2.0,
                (min.z() + max.z()) / 2.0);
        if (!canModifyLocation(player, center)) {
            denyProtection(player);
            return false;
        }

        // Sample interior grid points for large selections (step >= 8 blocks)
        int stepX = Math.max(8, (max.x() - min.x()) / 4);
        int stepZ = Math.max(8, (max.z() - min.z()) / 4);
        int midY = (min.y() + max.y()) / 2;
        for (int x = min.x(); x <= max.x(); x += stepX) {
            for (int z = min.z(); z <= max.z(); z += stepZ) {
                if (!canModifyLocation(player, new Location(world, x, midY, z))) {
                    denyProtection(player);
                    return false;
                }
            }
        }

        return true;
    }

    public boolean checkCenterAndRadiusAccess(Player player, double radius) {
        if (player.hasPermission("editdeck.bypass.protection")) {
            return true;
        }
        Location c = player.getLocation();
        int r = (int) Math.ceil(radius);
        Location[] points = {
                c,
                c.clone().add(r, 0, 0),
                c.clone().add(-r, 0, 0),
                c.clone().add(0, 0, r),
                c.clone().add(0, 0, -r)
        };
        for (Location pt : points) {
            if (!canModifyLocation(player, pt)) {
                denyProtection(player);
                return false;
            }
        }
        return true;
    }

    public void logBlockChange(Player player, Location location,
                               Material oldMat, BlockData oldData,
                               Material newMat, BlockData newData) {
        if (coreProtectHook != null && plugin.getConfigManager().isHookCoreProtectLogEdits()) {
            coreProtectHook.logBlockChange(player, location, oldMat, oldData, newMat, newData);
        }
    }

    public record BlockSnapshot(Location location, Material oldMat, BlockData oldData) {}

    public List<BlockSnapshot> captureSnapshotsIfLogging(Player player, Region region) {
        if (coreProtectHook == null || !plugin.getConfigManager().isHookCoreProtectLogEdits()) {
            return List.of();
        }
        if (region == null || region.getVolume() > 200_000L) {
            return List.of();
        }
        World world = player.getWorld();
        List<BlockSnapshot> list = new ArrayList<>((int) region.getVolume());
        for (BlockVector3 vec : region) {
            org.bukkit.block.Block b = world.getBlockAt(vec.x(), vec.y(), vec.z());
            list.add(new BlockSnapshot(b.getLocation(), b.getType(), b.getBlockData().clone()));
        }
        return list;
    }

    public void logSnapshotDiffs(Player player, List<BlockSnapshot> snapshots) {
        if (snapshots.isEmpty() || coreProtectHook == null) {
            return;
        }
        for (BlockSnapshot snap : snapshots) {
            org.bukkit.block.Block b = snap.location().getBlock();
            Material newMat = b.getType();
            BlockData newData = b.getBlockData();
            if (snap.oldMat() != newMat || !snap.oldData().equals(newData)) {
                logBlockChange(player, snap.location(), snap.oldMat(), snap.oldData(), newMat, newData);
            }
        }
    }

    private void denyProtection(Player player) {
        MessageUtil.send(player, plugin.getConfigManager().getPrefix(),
                "&cEdit cancelled: your selection overlaps a protected region, plot, or claim.");
    }
}
