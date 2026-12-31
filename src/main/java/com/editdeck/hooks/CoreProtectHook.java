package com.editdeck.hooks;

import net.coreprotect.CoreProtect;
import net.coreprotect.CoreProtectAPI;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/**
 * Isolated CoreProtect integration wrapper (API v9+).
 */
public class CoreProtectHook {

    private final CoreProtectAPI api;

    public CoreProtectHook() {
        CoreProtectAPI found = null;
        try {
            Plugin plugin = Bukkit.getPluginManager().getPlugin("CoreProtect");
            if (plugin != null && plugin.isEnabled() && plugin instanceof CoreProtect cp) {
                CoreProtectAPI candidate = cp.getAPI();
                if (candidate != null && candidate.isEnabled() && candidate.APIVersion() >= 9) {
                    found = candidate;
                }
            }
        } catch (Throwable ignored) {
            // CoreProtect may be disabled or incompatible on newer server versions (e.g. 26.4)
        }
        this.api = found;
    }

    public boolean isAvailable() {
        return api != null;
    }

    public void logBlockChange(Player player, Location location,
                               Material oldMat, BlockData oldData,
                               Material newMat, BlockData newData) {
        if (api == null) return;
        String user = player.getName();
        if (oldMat != null && !oldMat.isAir()) {
            api.logRemoval(user, location, oldMat, oldData);
        }
        if (newMat != null && !newMat.isAir()) {
            api.logPlacement(user, location, newMat, newData);
        }
    }
}
