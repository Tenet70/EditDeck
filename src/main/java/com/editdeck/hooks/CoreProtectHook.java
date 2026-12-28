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
        Plugin plugin = Bukkit.getPluginManager().getPlugin("CoreProtect");
        if (plugin instanceof CoreProtect cp) {
            CoreProtectAPI candidate = cp.getAPI();
            if (candidate != null && candidate.isEnabled() && candidate.APIVersion() >= 9) {
                this.api = candidate;
                return;
            }
        }
        this.api = null;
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
