package com.editdeck.modules.palette;

import com.editdeck.plugin.EditDeckPlugin;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Manages active working palettes and persistent per-player saved palettes in palettes.yml.
 */
public class PaletteManager {

    private final EditDeckPlugin plugin;
    private final File palettesFile;
    private YamlConfiguration palettesConfig;

    private final Map<UUID, Map<Integer, PaletteEntry>> activePalettes = new ConcurrentHashMap<>();
    private final Map<UUID, Material> replaceTargets = new ConcurrentHashMap<>();

    public PaletteManager(EditDeckPlugin plugin) {
        this.plugin = plugin;
        this.palettesFile = new File(plugin.getDataFolder(), "palettes.yml");
        loadFile();
    }

    public void loadFile() {
        if (!palettesFile.exists()) {
            try {
                plugin.getDataFolder().mkdirs();
                palettesFile.createNewFile();
            } catch (IOException e) {
                plugin.getLogger().warning("Could not create palettes.yml: " + e.getMessage());
            }
        }
        palettesConfig = YamlConfiguration.loadConfiguration(palettesFile);
    }

    private void saveFile() {
        try {
            palettesConfig.save(palettesFile);
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save palettes.yml: " + e.getMessage());
        }
    }

    public Map<Integer, PaletteEntry> getActivePalette(UUID playerId) {
        return activePalettes.computeIfAbsent(playerId, k -> new LinkedHashMap<>());
    }

    public Material getReplaceTarget(UUID playerId) {
        return replaceTargets.get(playerId);
    }

    public void setReplaceTarget(UUID playerId, Material material) {
        if (material == null) {
            replaceTargets.remove(playerId);
        } else {
            replaceTargets.put(playerId, material);
        }
    }

    public String buildPatternString(UUID playerId) {
        Map<Integer, PaletteEntry> entries = getActivePalette(playerId);
        if (entries.isEmpty()) {
            return "";
        }
        return entries.values().stream()
                .map(PaletteEntry::toWorldEditToken)
                .collect(Collectors.joining(","));
    }

    public void savePalette(UUID playerId, String name) {
        String safeName = name.replaceAll("[^a-zA-Z0-9_\\- ]", "").trim();
        if (safeName.isEmpty()) {
            safeName = "palette_" + System.currentTimeMillis();
        }
        String basePath = "players." + playerId + "." + safeName;
        palettesConfig.set(basePath, null);

        Map<Integer, PaletteEntry> entries = getActivePalette(playerId);
        List<String> serialized = new ArrayList<>();
        for (Map.Entry<Integer, PaletteEntry> entry : entries.entrySet()) {
            serialized.add(entry.getKey() + ":" + entry.getValue().getMaterial().name() + ":" + entry.getValue().getWeight());
        }
        palettesConfig.set(basePath + ".entries", serialized);
        palettesConfig.set(basePath + ".pattern", buildPatternString(playerId));
        saveFile();
    }

    public Map<String, SavedPalette> getSavedPalettes(UUID playerId) {
        ConfigurationSection section = palettesConfig.getConfigurationSection("players." + playerId);
        if (section == null) {
            return Collections.emptyMap();
        }
        Map<String, SavedPalette> result = new LinkedHashMap<>();
        for (String name : section.getKeys(false)) {
            List<String> rawEntries = section.getStringList(name + ".entries");
            Map<Integer, PaletteEntry> parsed = new LinkedHashMap<>();
            for (String raw : rawEntries) {
                String[] parts = raw.split(":");
                if (parts.length == 3) {
                    try {
                        int slot = Integer.parseInt(parts[0]);
                        Material mat = Material.matchMaterial(parts[1]);
                        int weight = Integer.parseInt(parts[2]);
                        if (mat != null && mat.isBlock() && slot >= 0 && slot < 27) {
                            parsed.put(slot, new PaletteEntry(mat, weight));
                        }
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
            String pattern = section.getString(name + ".pattern", "");
            result.put(name, new SavedPalette(name, parsed, pattern));
        }
        return result;
    }

    public void loadPaletteIntoActive(UUID playerId, SavedPalette saved) {
        Map<Integer, PaletteEntry> active = getActivePalette(playerId);
        active.clear();
        for (Map.Entry<Integer, PaletteEntry> e : saved.entries().entrySet()) {
            active.put(e.getKey(), new PaletteEntry(e.getValue().getMaterial(), e.getValue().getWeight()));
        }
    }

    public void deleteSavedPalette(UUID playerId, String name) {
        palettesConfig.set("players." + playerId + "." + name, null);
        saveFile();
    }

    public record SavedPalette(String name, Map<Integer, PaletteEntry> entries, String pattern) {
    }
}
