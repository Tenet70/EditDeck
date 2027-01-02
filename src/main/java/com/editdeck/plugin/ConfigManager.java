package com.editdeck.plugin;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Manages EditDeck configuration values from config.yml.
 */
public class ConfigManager {

    private final EditDeckPlugin plugin;

    private String prefix;
    private boolean consoleOnLoad;
    private boolean notifyOnJoin;
    private int bannerDelayTicks;
    private String websiteUrl;
    private String joinMessage;
    private String joinWebsiteMessage;
    private boolean autoEnableSelectionViewer;

    private boolean paletteEnabled;
    private boolean schematicEnabled;
    private boolean historyEnabled;
    private boolean counterEnabled;

    private int previewIntervalTicks;
    private int previewDurationSeconds;
    private String customSchematicsDir;

    private boolean ghostPreviewEnabled;
    private int ghostMaxBlocks;
    private int ghostTeleportDuration;
    private int ghostFollowDistance;

    private int maxHistoryEntries;
    private long maxScanVolume;
    private int maxStackDistance;
    private List<String> defaultPinnedActions;

    private boolean vaultEnabled;
    private String currencySymbol;
    private double defaultPricePerBlock;
    private final Map<Material, Double> blockPrices = new EnumMap<>(Material.class);

    private boolean survivalModeEnabled;
    private String survivalModeType;
    private double survivalCostPerBlock;
    private String survivalBypassPermission;
    private boolean updateCheckerEnabled;

    private boolean hookWorldGuardEnabled;
    private boolean hookWorldGuardEnforce;
    private boolean hookPlotSquaredEnabled;
    private boolean hookPlotSquaredEnforce;
    private boolean hookCoreProtectEnabled;
    private boolean hookCoreProtectLogEdits;
    private boolean hookGriefPreventionEnabled;
    private boolean hookGriefPreventionEnforce;
    private boolean hookPlaceholderApiEnabled;

    private boolean proxyEnabled;
    private boolean proxySyncPalettes;

    public ConfigManager(EditDeckPlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        plugin.saveDefaultConfig();
        plugin.reloadConfig();
        FileConfiguration cfg = plugin.getConfig();

        this.prefix = cfg.getString("prefix", "&8[&bEditDeck&8] &r");
        this.consoleOnLoad = cfg.getBoolean("banner.console-on-load", true);
        this.notifyOnJoin = cfg.getBoolean("banner.notify-on-join", true);
        this.bannerDelayTicks = Math.max(0, cfg.getInt("banner.delay-ticks", 40));
        this.websiteUrl = cfg.getString("banner.website-url", "https://www.kmbk.ca");
        this.joinMessage = cfg.getString("banner.join-message", "&aYour &b&lEditDeck &ais ready! Use &f/ed &ato open.");
        this.joinWebsiteMessage = cfg.getString("banner.join-website-message", "&7More plugins & updates: &b&n{url}");
        this.autoEnableSelectionViewer = cfg.getBoolean("selection-viewer.auto-enable-on-join", true);

        this.paletteEnabled = cfg.getBoolean("modules.palette-builder", true);
        this.schematicEnabled = cfg.getBoolean("modules.schematic-browser", true);
        this.historyEnabled = cfg.getBoolean("modules.edit-history", true);
        this.counterEnabled = cfg.getBoolean("modules.block-counter", true);

        this.previewIntervalTicks = Math.max(5, cfg.getInt("schematics.preview-interval-ticks", 10));
        this.previewDurationSeconds = Math.max(5, cfg.getInt("schematics.preview-duration-seconds", 60));
        this.customSchematicsDir = cfg.getString("schematics.custom-directory", "");

        this.ghostPreviewEnabled = cfg.getBoolean("ghost-preview.enabled", true);
        this.ghostMaxBlocks = Math.max(100, cfg.getInt("ghost-preview.max-blocks", 1500));
        this.ghostTeleportDuration = Math.max(0, Math.min(10, cfg.getInt("ghost-preview.teleport-duration-ticks", 2)));
        this.ghostFollowDistance = Math.max(2, Math.min(32, cfg.getInt("ghost-preview.follow-distance", 6)));

        this.maxHistoryEntries = Math.max(1, cfg.getInt("history.max-entries-per-player", 20));
        this.maxScanVolume = Math.max(1000L, cfg.getLong("counter.max-scan-volume", 5_000_000L));
        this.maxStackDistance = Math.max(1, cfg.getInt("stack.max-distance", 50));
        List<String> pins = cfg.getStringList("pinned-actions.defaults");
        this.defaultPinnedActions = pins.isEmpty()
                ? List.of("undo", "expand_vert", "toggle_viewer", "palette_set", "paste")
                : List.copyOf(pins);

        this.vaultEnabled = cfg.getBoolean("counter.vault.enabled", true);
        this.currencySymbol = cfg.getString("counter.vault.currency-symbol", "$");
        this.defaultPricePerBlock = Math.max(0.0, cfg.getDouble("counter.vault.default-price-per-block", 0.50));

        blockPrices.clear();
        ConfigurationSection pricesSection = cfg.getConfigurationSection("counter.vault.block-prices");
        if (pricesSection != null) {
            for (String key : pricesSection.getKeys(false)) {
                Material mat = Material.matchMaterial(key);
                if (mat != null) {
                    blockPrices.put(mat, Math.max(0.0, pricesSection.getDouble(key)));
                }
            }
        }

        this.survivalModeEnabled = cfg.getBoolean("survival-mode.enabled", false);
        this.survivalModeType = cfg.getString("survival-mode.mode", "BOTH").toUpperCase();
        this.survivalCostPerBlock = Math.max(0.0, cfg.getDouble("survival-mode.cost-per-block", 1.0));
        this.survivalBypassPermission = cfg.getString("survival-mode.bypass-permission", "editdeck.bypass.survival");
        this.updateCheckerEnabled = cfg.getBoolean("update-checker.enabled", true);

        this.hookWorldGuardEnabled = cfg.getBoolean("hooks.worldguard.enabled", true);
        this.hookWorldGuardEnforce = cfg.getBoolean("hooks.worldguard.enforce-regions", true);
        this.hookPlotSquaredEnabled = cfg.getBoolean("hooks.plotsquared.enabled", true);
        this.hookPlotSquaredEnforce = cfg.getBoolean("hooks.plotsquared.enforce-plots", true);
        this.hookCoreProtectEnabled = cfg.getBoolean("hooks.coreprotect.enabled", true);
        this.hookCoreProtectLogEdits = cfg.getBoolean("hooks.coreprotect.log-edits", true);
        this.hookGriefPreventionEnabled = cfg.getBoolean("hooks.griefprevention.enabled", true);
        this.hookGriefPreventionEnforce = cfg.getBoolean("hooks.griefprevention.enforce-claims", true);
        this.hookPlaceholderApiEnabled = cfg.getBoolean("hooks.placeholderapi.enabled", true);

        this.proxyEnabled = cfg.getBoolean("proxy.enabled", true);
        this.proxySyncPalettes = cfg.getBoolean("proxy.sync-palettes", true);
    }

    public String getPrefix() {
        return prefix;
    }

    public boolean isConsoleOnLoad() {
        return consoleOnLoad;
    }

    public boolean isNotifyOnJoin() {
        return notifyOnJoin;
    }

    public int getBannerDelayTicks() {
        return bannerDelayTicks;
    }

    public String getWebsiteUrl() {
        return websiteUrl;
    }

    public String getJoinMessage() {
        return joinMessage;
    }

    public String getJoinWebsiteMessage() {
        return joinWebsiteMessage;
    }

    public boolean isAutoEnableSelectionViewer() {
        return autoEnableSelectionViewer;
    }

    public boolean isPaletteEnabled() {
        return paletteEnabled;
    }

    public boolean isSchematicEnabled() {
        return schematicEnabled;
    }

    public boolean isHistoryEnabled() {
        return historyEnabled;
    }

    public boolean isCounterEnabled() {
        return counterEnabled;
    }

    public int getPreviewIntervalTicks() {
        return previewIntervalTicks;
    }

    public int getPreviewDurationSeconds() {
        return previewDurationSeconds;
    }

    public String getCustomSchematicsDir() {
        return customSchematicsDir;
    }

    public boolean isGhostPreviewEnabled() {
        return ghostPreviewEnabled;
    }

    public int getGhostMaxBlocks() {
        return ghostMaxBlocks;
    }

    public int getGhostTeleportDuration() {
        return ghostTeleportDuration;
    }

    public int getGhostFollowDistance() {
        return ghostFollowDistance;
    }

    public int getMaxHistoryEntries() {
        return maxHistoryEntries;
    }

    public long getMaxScanVolume() {
        return maxScanVolume;
    }

    public int getMaxStackDistance() {
        return maxStackDistance;
    }

    public List<String> getDefaultPinnedActions() {
        return defaultPinnedActions;
    }

    public boolean isVaultEnabled() {
        return vaultEnabled;
    }

    public String getCurrencySymbol() {
        return currencySymbol;
    }

    public double getDefaultPricePerBlock() {
        return defaultPricePerBlock;
    }

    public double getPriceForMaterial(Material material) {
        return blockPrices.getOrDefault(material, defaultPricePerBlock);
    }

    public boolean isSurvivalModeEnabled() {
        return survivalModeEnabled;
    }

    public String getSurvivalModeType() {
        return survivalModeType;
    }

    public double getSurvivalCostPerBlock() {
        return survivalCostPerBlock;
    }

    public String getSurvivalBypassPermission() {
        return survivalBypassPermission;
    }

    public boolean isUpdateCheckerEnabled() {
        return updateCheckerEnabled;
    }

    public boolean isHookWorldGuardEnabled() {
        return hookWorldGuardEnabled;
    }

    public boolean isHookWorldGuardEnforce() {
        return hookWorldGuardEnforce;
    }

    public boolean isHookPlotSquaredEnabled() {
        return hookPlotSquaredEnabled;
    }

    public boolean isHookPlotSquaredEnforce() {
        return hookPlotSquaredEnforce;
    }

    public boolean isHookCoreProtectEnabled() {
        return hookCoreProtectEnabled;
    }

    public boolean isHookCoreProtectLogEdits() {
        return hookCoreProtectLogEdits;
    }

    public boolean isHookGriefPreventionEnabled() {
        return hookGriefPreventionEnabled;
    }

    public boolean isHookGriefPreventionEnforce() {
        return hookGriefPreventionEnforce;
    }

    public boolean isHookPlaceholderApiEnabled() {
        return hookPlaceholderApiEnabled;
    }

    public boolean isProxyEnabled() {
        return proxyEnabled;
    }

    public boolean isProxySyncPalettes() {
        return proxySyncPalettes;
    }
}
