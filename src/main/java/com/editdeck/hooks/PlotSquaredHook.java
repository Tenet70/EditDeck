package com.editdeck.hooks;

import com.plotsquared.bukkit.util.BukkitUtil;
import com.plotsquared.core.plot.Plot;
import com.plotsquared.core.plot.PlotArea;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.regions.CuboidRegion;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.Optional;
import java.util.Set;

/**
 * Isolated PlotSquared v7 integration wrapper.
 */
public class PlotSquaredHook {

    public record PlotBounds(BlockVector3 min, BlockVector3 max, String plotId) {}

    public boolean canBuild(Player player, Location location) {
        com.plotsquared.core.location.Location psLoc = BukkitUtil.adapt(location);
        PlotArea area = psLoc.getPlotArea();
        if (area == null) {
            return true; // Not in a PlotSquared world/area
        }
        Plot plot = psLoc.getPlot();
        return plot != null && plot.isAdded(player.getUniqueId());
    }

    public Optional<PlotBounds> getCurrentPlotBounds(Player player) {
        Location loc = player.getLocation();
        com.plotsquared.core.location.Location psLoc = BukkitUtil.adapt(loc);
        Plot plot = psLoc.getPlot();
        if (plot == null || !plot.isAdded(player.getUniqueId())) {
            return Optional.empty();
        }
        Set<CuboidRegion> regions = plot.getRegions();
        if (regions.isEmpty()) {
            return Optional.empty();
        }
        CuboidRegion first = regions.iterator().next();
        int minY = loc.getWorld().getMinHeight();
        int maxY = loc.getWorld().getMaxHeight() - 1;
        BlockVector3 min = BlockVector3.at(first.getMinimumPoint().x(), minY, first.getMinimumPoint().z());
        BlockVector3 max = BlockVector3.at(first.getMaximumPoint().x(), maxY, first.getMaximumPoint().z());
        return Optional.of(new PlotBounds(min, max, plot.getId().toString()));
    }
}
