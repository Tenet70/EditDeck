package com.editdeck.modules.schematic;

import com.editdeck.plugin.EditDeckPlugin;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Persists per-player schematic favorites and tags in schematics-meta.yml.
 */
public class SchematicMetaManager {

    private final EditDeckPlugin plugin;
    private final File file;
    private YamlConfiguration yaml;

    public SchematicMetaManager(EditDeckPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "schematics-meta.yml");
        reload();
    }

    public void reload() {
        if (!file.exists()) {
            try {
                plugin.getDataFolder().mkdirs();
                file.createNewFile();
            } catch (IOException e) {
                plugin.getLogger().warning("Could not create schematics-meta.yml: " + e.getMessage());
            }
        }
        this.yaml = YamlConfiguration.loadConfiguration(file);
    }

    public boolean isFavorite(UUID uuid, String relativePath) {
        return getFavorites(uuid).contains(relativePath);
    }

    public boolean toggleFavorite(UUID uuid, String relativePath) {
        List<String> list = new ArrayList<>(yaml.getStringList("players." + uuid + ".favorites"));
        boolean added;
        if (list.contains(relativePath)) {
            list.remove(relativePath);
            added = false;
        } else {
            list.add(relativePath);
            added = true;
        }
        yaml.set("players." + uuid + ".favorites", list);
        save();
        return added;
    }

    public Set<String> getFavorites(UUID uuid) {
        return new HashSet<>(yaml.getStringList("players." + uuid + ".favorites"));
    }

    public String getTag(UUID uuid, String relativePath) {
        return yaml.getString("players." + uuid + ".tags." + encodeKey(relativePath), "");
    }

    public void setTag(UUID uuid, String relativePath, String tag) {
        String key = "players." + uuid + ".tags." + encodeKey(relativePath);
        if (tag == null || tag.isBlank() || tag.equalsIgnoreCase("clear")) {
            yaml.set(key, null);
        } else {
            yaml.set(key, tag.trim());
        }
        save();
    }

    public List<String> getAllTags(UUID uuid) {
        var sec = yaml.getConfigurationSection("players." + uuid + ".tags");
        if (sec == null) return List.of();
        Set<String> tags = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (String k : sec.getKeys(false)) {
            String val = sec.getString(k, "").trim();
            if (!val.isEmpty()) {
                tags.add(val);
            }
        }
        return new ArrayList<>(tags);
    }

    private String encodeKey(String relativePath) {
        return relativePath.replace('.', '|').replace('/', ':');
    }

    private void save() {
        try {
            yaml.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Failed to save schematics-meta.yml: " + e.getMessage());
        }
    }
}
