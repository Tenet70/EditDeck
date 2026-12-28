package com.editdeck.modules.selection;

import com.editdeck.plugin.EditDeckPlugin;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.regions.Region;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Manages per-player saved WorldEdit region bookmarks in regions.yml.
 */
public class RegionManager {

    private final EditDeckPlugin plugin;
    private final File regionsFile;
    private YamlConfiguration regionsConfig;

    public RegionManager(EditDeckPlugin plugin) {
        this.plugin = plugin;
        this.regionsFile = new File(plugin.getDataFolder(), "regions.yml");
        loadFile();
    }

    public void loadFile() {
        if (!regionsFile.exists()) {
            try {
                plugin.getDataFolder().mkdirs();
                regionsFile.createNewFile();
            } catch (IOException e) {
                plugin.getLogger().warning("Could not create regions.yml: " + e.getMessage());
            }
        }
        regionsConfig = YamlConfiguration.loadConfiguration(regionsFile);
    }

    private void saveFile() {
        try {
            regionsConfig.save(regionsFile);
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save regions.yml: " + e.getMessage());
        }
    }

    public void saveRegion(UUID playerId, String name, String worldName, Region region) {
        String safeName = name.replaceAll("[^a-zA-Z0-9_\\- ]", "").trim();
        if (safeName.isEmpty()) {
            safeName = "region_" + System.currentTimeMillis();
        }
        BlockVector3 min = region.getMinimumPoint();
        BlockVector3 max = region.getMaximumPoint();
        String base = "players." + playerId + "." + safeName;
        regionsConfig.set(base + ".world", worldName);
        regionsConfig.set(base + ".min", min.x() + "," + min.y() + "," + min.z());
        regionsConfig.set(base + ".max", max.x() + "," + max.y() + "," + max.z());
        saveFile();
    }

    public Map<String, SavedRegion> getSavedRegions(UUID playerId) {
        ConfigurationSection section = regionsConfig.getConfigurationSection("players." + playerId);
        if (section == null) {
            return Collections.emptyMap();
        }
        Map<String, SavedRegion> result = new LinkedHashMap<>();
        for (String name : section.getKeys(false)) {
            String world = section.getString(name + ".world");
            BlockVector3 min = parseVec(section.getString(name + ".min"));
            BlockVector3 max = parseVec(section.getString(name + ".max"));
            if (world != null && min != null && max != null) {
                result.put(name, new SavedRegion(name, world, min, max));
            }
        }
        return result;
    }

    public void deleteRegion(UUID playerId, String name) {
        regionsConfig.set("players." + playerId + "." + name, null);
        saveFile();
    }

    private BlockVector3 parseVec(String raw) {
        if (raw == null) return null;
        String[] parts = raw.split(",");
        if (parts.length != 3) return null;
        try {
            return BlockVector3.at(
                    Integer.parseInt(parts[0].trim()),
                    Integer.parseInt(parts[1].trim()),
                    Integer.parseInt(parts[2].trim())
            );
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public record SavedRegion(String name, String worldName, BlockVector3 min, BlockVector3 max) {
        public long volume() {
            return (long) (max.x() - min.x() + 1)
                    * (max.y() - min.y() + 1)
                    * (max.z() - min.z() + 1);
        }
    }
}
