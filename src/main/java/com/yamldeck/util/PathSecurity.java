package com.yamldeck.util;

import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

/**
 * Enforces strict path containment within {@link Bukkit#getPluginsFolder()}
 * so path traversal and symlink escapes are impossible.
 */
public final class PathSecurity {

    private PathSecurity() {
    }

    /**
     * Resolves a file inside a plugin's data folder, guaranteeing it stays strictly
     * inside {@link Bukkit#getPluginsFolder()}.
     *
     * @param plugin   the target plugin
     * @param fileName a single-segment file name (e.g. "config.yml" or "config.yml.bak")
     * @return the validated path, or empty if the path escapes the plugins root
     */
    public static Optional<Path> resolveSafePluginFile(Plugin plugin, String fileName) {
        if (plugin == null || fileName == null || fileName.isBlank()) {
            return Optional.empty();
        }
        if (fileName.contains("/") || fileName.contains("\\") || fileName.contains("..")) {
            return Optional.empty();
        }

        try {
            Path pluginsDir = Bukkit.getPluginsFolder().toPath().toAbsolutePath().normalize();
            Path pluginsRoot = Files.exists(pluginsDir) ? pluginsDir.toRealPath() : pluginsDir;

            Path dataDir = plugin.getDataFolder().toPath().toAbsolutePath().normalize();
            if (!dataDir.startsWith(pluginsDir)) {
                return Optional.empty();
            }
            if (Files.exists(dataDir)) {
                Path realDataDir = dataDir.toRealPath();
                if (!realDataDir.startsWith(pluginsRoot)) {
                    return Optional.empty();
                }
            }

            Path target = dataDir.resolve(fileName).normalize();
            if (!target.startsWith(pluginsDir)) {
                return Optional.empty();
            }
            if (Files.exists(target)) {
                Path realTarget = target.toRealPath();
                if (!realTarget.startsWith(pluginsRoot)) {
                    return Optional.empty();
                }
            }

            return Optional.of(target);
        } catch (IOException | SecurityException e) {
            return Optional.empty();
        }
    }

    /**
     * Formats a byte count into a human-readable string (B, KB, MB).
     */
    public static String formatFileSize(long bytes) {
        if (bytes < 1024) {
            return bytes + " B";
        }
        double kb = bytes / 1024.0;
        if (kb < 1024.0) {
            return String.format("%.1f KB", kb);
        }
        double mb = kb / 1024.0;
        return String.format("%.2f MB", mb);
    }
}
