package com.editdeck.modules.schematic;

import com.editdeck.plugin.EditDeckPlugin;
import com.editdeck.util.MessageUtil;
import com.editdeck.util.SchedulerUtil;
import com.sk89q.worldedit.extent.clipboard.Clipboard;
import com.sk89q.worldedit.extent.clipboard.io.ClipboardFormats;
import com.sk89q.worldedit.math.BlockVector3;
import org.bukkit.entity.Player;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;

/**
 * Asynchronously scans and caches WorldEdit schematics metadata.
 */
public class SchematicService {

    private final EditDeckPlugin plugin;
    private final Map<String, SchematicInfo> cache = new ConcurrentHashMap<>();
    private final AtomicBoolean scanning = new AtomicBoolean(false);

    public SchematicService(EditDeckPlugin plugin) {
        this.plugin = plugin;
    }

    public int getCachedCount() {
        return cache.size();
    }

    public boolean isScanning() {
        return scanning.get();
    }

    public List<SchematicInfo> getCachedSchematics() {
        List<SchematicInfo> list = new ArrayList<>(cache.values());
        list.sort(Comparator.comparing(SchematicInfo::relativePath, String.CASE_INSENSITIVE_ORDER));
        return list;
    }

    public void refreshAsync(Runnable onComplete) {
        refreshAsync(null, onComplete);
    }

    public void refreshAsync(Player target, Runnable onComplete) {
        if (!scanning.compareAndSet(false, true)) {
            if (onComplete != null) {
                if (target != null) {
                    SchedulerUtil.runEntity(plugin, target, onComplete);
                } else {
                    SchedulerUtil.runGlobal(plugin, onComplete);
                }
            }
            return;
        }

        File rootDir = plugin.getWorldEditHook().getSchematicsDirectory(
                plugin.getConfigManager().getCustomSchematicsDir()
        );

        SchedulerUtil.runAsync(plugin, () -> {
            try {
                if (!rootDir.exists() || !rootDir.isDirectory()) {
                    cache.clear();
                    return;
                }

                Path rootPath = rootDir.toPath();
                Map<String, SchematicInfo> updated = new ConcurrentHashMap<>();

                try (Stream<Path> walk = Files.walk(rootPath)) {
                    walk.filter(Files::isRegularFile).forEach(path -> {
                        File file = path.toFile();
                        if (ClipboardFormats.findByFile(file) == null) {
                            return;
                        }
                        String rel = rootPath.relativize(path).toString().replace('\\', '/');
                        long lastMod = file.lastModified();
                        long size = file.length();

                        SchematicInfo existing = cache.get(rel);
                        if (existing != null && existing.lastModified() == lastMod && existing.fileSize() == size) {
                            updated.put(rel, existing);
                            return;
                        }

                        try {
                            Clipboard clipboard = plugin.getWorldEditHook().readClipboard(file);
                            BlockVector3 dims = clipboard.getDimensions();
                            long volume = (long) dims.x() * dims.y() * dims.z();
                            updated.put(rel, new SchematicInfo(
                                    rel, file, size, dims.x(), dims.y(), dims.z(), volume, lastMod
                            ));
                        } catch (Exception e) {
                            updated.put(rel, new SchematicInfo(
                                    rel, file, size, 0, 0, 0, 0, lastMod
                            ));
                        }
                    });
                }

                cache.clear();
                cache.putAll(updated);
            } catch (Exception e) {
                plugin.getLogger().warning("Failed to scan schematics: " + e.getMessage());
            } finally {
                scanning.set(false);
                if (onComplete != null) {
                    if (target != null) {
                        SchedulerUtil.runEntity(plugin, target, onComplete);
                    } else {
                        SchedulerUtil.runGlobal(plugin, onComplete);
                    }
                }
            }
        });
    }

    public void loadIntoClipboardAsync(Player player, SchematicInfo info) {
        String prefix = plugin.getConfigManager().getPrefix();
        MessageUtil.send(player, prefix, "&7Loading schematic &f" + info.relativePath() + "&7...");
        SchedulerUtil.runAsync(plugin, () -> {
            try {
                Clipboard clipboard = plugin.getWorldEditHook().readClipboard(info.file());
                SchedulerUtil.runEntity(plugin, player, () -> {
                    if (!player.isOnline()) {
                        return;
                    }
                    plugin.getWorldEditHook().setPlayerClipboard(player, clipboard);
                    MessageUtil.send(player, prefix, "&aLoaded &f" + info.relativePath()
                            + " &ainto your WorldEdit clipboard! Use &f//paste &ato place it.");
                });
            } catch (Exception e) {
                SchedulerUtil.runEntity(plugin, player, () -> {
                    if (player.isOnline()) {
                        MessageUtil.send(player, prefix, "&cFailed to load schematic: &f" + e.getMessage());
                    }
                });
            }
        });
    }

    public void startGhostPreviewAsync(Player player, SchematicInfo info) {
        String prefix = plugin.getConfigManager().getPrefix();
        MessageUtil.send(player, prefix, "&7Loading ghost preview for &f" + info.relativePath() + "&7...");
        SchedulerUtil.runAsync(plugin, () -> {
            try {
                Clipboard clipboard = plugin.getWorldEditHook().readClipboard(info.file());
                SchedulerUtil.runEntity(plugin, player, () -> {
                    if (!player.isOnline()) {
                        return;
                    }
                    plugin.getGhostPreviewManager().startPreview(player, info.file().getName(), clipboard);
                });
            } catch (Exception e) {
                SchedulerUtil.runEntity(plugin, player, () -> {
                    if (player.isOnline()) {
                        MessageUtil.send(player, prefix, "&cFailed to load ghost preview: &f" + e.getMessage());
                    }
                });
            }
        });
    }
}
