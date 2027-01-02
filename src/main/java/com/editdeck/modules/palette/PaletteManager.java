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
    private final Map<UUID, Boolean> preserveStates = new ConcurrentHashMap<>();

    public PaletteManager(EditDeckPlugin plugin) {
        this.plugin = plugin;
        this.palettesFile = new File(plugin.getDataFolder(), "palettes.yml");
        loadFile();
    }

    public void loadFile() {
        if (!palettesFile.exists()) {
            try {
                plugin.getDataFolder().mkdirs();
                if (plugin.getResource("palettes.yml") != null) {
                    plugin.saveResource("palettes.yml", false);
                } else {
                    palettesFile.createNewFile();
                }
            } catch (Exception e) {
                plugin.getLogger().warning("Could not create palettes.yml: " + e.getMessage());
            }
        }
        palettesConfig = YamlConfiguration.loadConfiguration(palettesFile);
        seedDefaultPresetsIfMissing();
    }

    private void seedDefaultPresetsIfMissing() {
        ConfigurationSection presets = palettesConfig.getConfigurationSection("presets");
        if (presets != null && !presets.getKeys(false).isEmpty()) {
            return;
        }
        boolean changed = false;
        changed |= ensurePreset("stone_weathering", List.of(
                "0:STONE:40", "1:COBBLESTONE:30", "2:ANDESITE:20", "3:CRACKED_STONE_BRICKS:10"
        ), "40%stone,30%cobblestone,20%andesite,10%cracked_stone_bricks");
        changed |= ensurePreset("deepslate_fade", List.of(
                "0:DEEPSLATE:35", "1:COBBLED_DEEPSLATE:30", "2:TUFF:20", "3:BASALT:15"
        ), "35%deepslate,30%cobbled_deepslate,20%tuff,15%basalt");
        changed |= ensurePreset("mossy_ruin", List.of(
                "0:MOSSY_COBBLESTONE:35", "1:MOSSY_STONE_BRICKS:30", "2:MOSS_BLOCK:20", "3:CRACKED_STONE_BRICKS:15"
        ), "35%mossy_cobblestone,30%mossy_stone_bricks,20%moss_block,15%cracked_stone_bricks");
        changed |= ensurePreset("desert_sand", List.of(
                "0:SAND:35", "1:SANDSTONE:30", "2:SMOOTH_SANDSTONE:20", "3:CUT_SANDSTONE:15"
        ), "35%sand,30%sandstone,20%smooth_sandstone,15%cut_sandstone");
        changed |= ensurePreset("forest_floor", List.of(
                "0:GRASS_BLOCK:40", "1:MOSS_BLOCK:25", "2:COARSE_DIRT:20", "3:PODZOL:15"
        ), "40%grass_block,25%moss_block,20%coarse_dirt,15%podzol");
        if (changed) {
            saveFile();
        }
    }

    private boolean ensurePreset(String id, List<String> entries, String pattern) {
        String basePath = "presets." + id;
        if (palettesConfig.isConfigurationSection(basePath)) {
            return false;
        }
        palettesConfig.set(basePath + ".entries", entries);
        palettesConfig.set(basePath + ".pattern", pattern);
        return true;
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

    public boolean isPreserveBlockStates(UUID playerId) {
        return preserveStates.getOrDefault(playerId, false);
    }

    public boolean togglePreserveBlockStates(UUID playerId) {
        boolean next = !isPreserveBlockStates(playerId);
        preserveStates.put(playerId, next);
        return next;
    }

    public String buildPatternString(UUID playerId) {
        return buildPatternString(playerId, false);
    }

    public String buildPatternString(UUID playerId, boolean preserveState) {
        Map<Integer, PaletteEntry> entries = getActivePalette(playerId);
        if (entries.isEmpty()) {
            return "";
        }
        return entries.values().stream()
                .map(entry -> preserveState
                        ? entry.getWeight() + "%^" + entry.getMaterial().name().toLowerCase()
                        : entry.toWorldEditToken())
                .collect(Collectors.joining(","));
    }

    public Map<String, SavedPalette> getStarterPresets() {
        return readPaletteSection("presets");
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

    public void saveSyncedPreset(String name, List<String> entries, String pattern) {
        String safeName = name.replaceAll("[^a-zA-Z0-9_\\- ]", "").trim();
        if (safeName.isEmpty()) {
            safeName = "synced_" + System.currentTimeMillis();
        }
        String basePath = "presets." + safeName;
        palettesConfig.set(basePath + ".entries", entries);
        palettesConfig.set(basePath + ".pattern", pattern);
        saveFile();
    }

    public Map<String, SavedPalette> getSavedPalettes(UUID playerId) {
        return readPaletteSection("players." + playerId);
    }

    private Map<String, SavedPalette> readPaletteSection(String path) {
        ConfigurationSection section = palettesConfig.getConfigurationSection(path);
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
