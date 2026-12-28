package com.editdeck.hooks;

import me.ryanhamshire.GriefPrevention.GriefPrevention;
import org.bukkit.Location;
import org.bukkit.entity.Player;

/**
 * Isolated GriefPrevention integration wrapper.
 */
public class GriefPreventionHook {

    public boolean canBuild(Player player, Location location) {
        return GriefPrevention.instance.allowBuild(player, location) == null;
    }
}
