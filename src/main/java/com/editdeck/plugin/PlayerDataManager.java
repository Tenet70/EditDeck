package com.editdeck.plugin;

import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manages persistent per-player preferences (pinned quick-actions) in players.yml.
 */
public class PlayerDataManager {

    public static final int MAX_PINS = 7;

    public static final List<String> ALL_SUPPORTED_ACTIONS = List.of(
            "undo",
            "redo",
            "expand_vert",
            "toggle_viewer",
            "palette_set",
            "paste",
            "stack_move",
            "terrain",
            "hollow",
            "center"
    );

    private final EditDeckPlugin plugin;
    private final File file;
    private YamlConfiguration config;
    private final Map<UUID, List<String>> pinCache = new ConcurrentHashMap<>();

    public PlayerDataManager(EditDeckPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "players.yml");
        loadFile();
    }

    public void loadFile() {
        if (!file.exists()) {
            try {
                plugin.getDataFolder().mkdirs();
                file.createNewFile();
            } catch (IOException e) {
                plugin.getLogger().warning("Could not create players.yml: " + e.getMessage());
            }
        }
        config = YamlConfiguration.loadConfiguration(file);
        pinCache.clear();
    }

    private void saveFile() {
        try {
            config.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save players.yml: " + e.getMessage());
        }
    }

    public List<String> getPinnedActions(UUID playerId) {
        return pinCache.computeIfAbsent(playerId, id -> {
            String path = "players." + id + ".pins";
            if (config.isList(path)) {
                List<String> loaded = new ArrayList<>();
                for (String key : config.getStringList(path)) {
                    if (ALL_SUPPORTED_ACTIONS.contains(key) && !loaded.contains(key) && loaded.size() < MAX_PINS) {
                        loaded.add(key);
                    }
                }
                return loaded;
            }
            List<String> defaults = new ArrayList<>();
            for (String key : plugin.getConfigManager().getDefaultPinnedActions()) {
                if (ALL_SUPPORTED_ACTIONS.contains(key) && !defaults.contains(key) && defaults.size() < MAX_PINS) {
                    defaults.add(key);
                }
            }
            return defaults;
        });
    }

    public boolean isPinned(UUID playerId, String actionId) {
        return getPinnedActions(playerId).contains(actionId);
    }

    public boolean togglePin(UUID playerId, String actionId) {
        if (!ALL_SUPPORTED_ACTIONS.contains(actionId)) {
            return false;
        }
        List<String> pins = new ArrayList<>(getPinnedActions(playerId));
        boolean pinned;
        if (pins.contains(actionId)) {
            pins.remove(actionId);
            pinned = false;
        } else {
            if (pins.size() >= MAX_PINS) {
                return false;
            }
            pins.add(actionId);
            pinned = true;
        }
        pinCache.put(playerId, pins);
        config.set("players." + playerId + ".pins", pins);
        saveFile();
        return pinned;
    }

    public void unpin(UUID playerId, String actionId) {
        List<String> pins = new ArrayList<>(getPinnedActions(playerId));
        if (pins.remove(actionId)) {
            pinCache.put(playerId, pins);
            config.set("players." + playerId + ".pins", pins);
            saveFile();
        }
    }

    public void resetPins(UUID playerId) {
        pinCache.remove(playerId);
        config.set("players." + playerId + ".pins", null);
        saveFile();
    }
}
