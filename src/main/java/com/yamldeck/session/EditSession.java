package com.yamldeck.session;

import com.yamldeck.util.PathSecurity;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Holds the in-memory editing state for an admin's active {@code config.yml} session.
 */
public final class EditSession {

    private final Plugin targetPlugin;
    private final Path configPath;
    private final Path backupPath;
    private final YamlConfiguration config;

    private String currentSectionPath = "";
    private int page = 0;
    private boolean dirty = false;
    private boolean backupCreated = false;

    public EditSession(Plugin targetPlugin, Path configPath, Path backupPath, YamlConfiguration config) {
        this.targetPlugin = targetPlugin;
        this.configPath = configPath;
        this.backupPath = backupPath;
        this.config = config;
    }

    public Plugin getTargetPlugin() {
        return targetPlugin;
    }

    public Path getConfigPath() {
        return configPath;
    }

    public YamlConfiguration getConfig() {
        return config;
    }

    public String getCurrentSectionPath() {
        return currentSectionPath;
    }

    public void setCurrentSectionPath(String currentSectionPath) {
        this.currentSectionPath = currentSectionPath == null ? "" : currentSectionPath;
        this.page = 0;
    }

    public int getPage() {
        return page;
    }

    public void setPage(int page) {
        this.page = Math.max(0, page);
    }

    public boolean isDirty() {
        return dirty;
    }

    public void markDirty() {
        this.dirty = true;
    }

    public boolean isBackupCreated() {
        return backupCreated;
    }

    /**
     * Navigates up one YAML section.
     *
     * @return {@code true} if moved up to a parent section (including root),
     * {@code false} if already at root and should return to the Plugin Selector.
     */
    public boolean navigateUp() {
        if (currentSectionPath.isEmpty()) {
            return false;
        }
        int lastDot = currentSectionPath.lastIndexOf('.');
        currentSectionPath = lastDot >= 0 ? currentSectionPath.substring(0, lastDot) : "";
        page = 0;
        return true;
    }

    /**
     * Creates a {@code config.yml.bak} backup (once per session if modified),
     * writes the updated YAML to disk, and invokes {@link Plugin#reloadConfig()}.
     */
    public void saveAndReload() throws IOException {
        Path safeConfig = PathSecurity.resolveSafePluginFile(targetPlugin, "config.yml")
                .orElseThrow(() -> new SecurityException("Blocked unsafe config.yml path for " + targetPlugin.getName()));
        Path safeBackup = PathSecurity.resolveSafePluginFile(targetPlugin, "config.yml.bak")
                .orElseThrow(() -> new SecurityException("Blocked unsafe config.yml.bak path for " + targetPlugin.getName()));

        if (dirty && !backupCreated && Files.exists(safeConfig)) {
            Files.copy(safeConfig, safeBackup, StandardCopyOption.REPLACE_EXISTING);
            backupCreated = true;
        }

        config.save(safeConfig.toFile());
        targetPlugin.reloadConfig();
        dirty = false;
    }

    /**
     * Discards unsaved in-memory edits, reloads {@code config.yml} from disk,
     * and invokes {@link Plugin#reloadConfig()}.
     */
    public void reloadFromDisk() throws IOException {
        Path safeConfig = PathSecurity.resolveSafePluginFile(targetPlugin, "config.yml")
                .orElseThrow(() -> new SecurityException("Blocked unsafe config.yml path for " + targetPlugin.getName()));
        try {
            config.load(safeConfig.toFile());
        } catch (org.bukkit.configuration.InvalidConfigurationException e) {
            throw new IOException("Invalid YAML in config.yml: " + e.getMessage(), e);
        }
        targetPlugin.reloadConfig();
        dirty = false;
    }
}
