package com.editdeck.plugin;

import com.editdeck.gui.GuiListener;
import com.editdeck.hooks.HookManager;
import com.editdeck.modules.history.EditHistoryManager;
import com.editdeck.modules.history.WorldEditHistoryListener;
import com.editdeck.modules.palette.ChatInputListener;
import com.editdeck.modules.palette.PaletteManager;
import com.editdeck.modules.preview.GhostPreviewManager;
import com.editdeck.modules.schematic.SchematicMetaManager;
import com.editdeck.modules.schematic.SchematicService;
import com.editdeck.modules.selection.RegionManager;
import com.editdeck.modules.survival.SurvivalBuildService;
import com.editdeck.util.MessageUtil;
import com.editdeck.util.SchedulerUtil;
import com.editdeck.util.SelectionViewerTask;
import com.editdeck.util.UpdateChecker;
import com.editdeck.util.VaultHook;
import com.editdeck.util.WorldEditHook;
import com.sk89q.worldedit.WorldEdit;
import org.bstats.bukkit.Metrics;
import org.bstats.charts.SimplePie;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Main entry point for EditDeck — all-in-one GUI companion for WorldEdit and FAWE.
 */
public class EditDeckPlugin extends JavaPlugin {

    private ConfigManager configManager;
    private WorldEditHook worldEditHook;
    private VaultHook vaultHook;
    private PaletteManager paletteManager;
    private RegionManager regionManager;
    private PlayerDataManager playerDataManager;
    private SchematicService schematicService;
    private SchematicMetaManager schematicMetaManager;
    private SurvivalBuildService survivalBuildService;
    private HookManager hookManager;
    private UpdateChecker updateChecker;
    private EditHistoryManager editHistoryManager;
    private SelectionViewerTask selectionViewerTask;
    private GhostPreviewManager ghostPreviewManager;
    private ChatInputListener chatInputListener;
    private WorldEditHistoryListener worldEditHistoryListener;
    private ProxyBridgeListener proxyBridgeListener;

    @Override
    public void onEnable() {
        this.configManager = new ConfigManager(this);
        this.worldEditHook = new WorldEditHook();
        this.vaultHook = new VaultHook();
        this.paletteManager = new PaletteManager(this);
        this.regionManager = new RegionManager(this);
        this.playerDataManager = new PlayerDataManager(this);
        this.schematicService = new SchematicService(this);
        this.schematicMetaManager = new SchematicMetaManager(this);
        this.survivalBuildService = new SurvivalBuildService(this);
        this.hookManager = new HookManager(this);
        this.hookManager.init();
        this.updateChecker = new UpdateChecker(this);
        this.editHistoryManager = new EditHistoryManager(this);
        this.selectionViewerTask = new SelectionViewerTask(this, worldEditHook);
        this.ghostPreviewManager = new GhostPreviewManager(this);
        this.chatInputListener = new ChatInputListener(this);
        this.worldEditHistoryListener = new WorldEditHistoryListener(this);
        this.proxyBridgeListener = new ProxyBridgeListener(this);
        this.proxyBridgeListener.register();

        // Register Bukkit listeners
        getServer().getPluginManager().registerEvents(new GuiListener(this), this);
        getServer().getPluginManager().registerEvents(chatInputListener, this);
        getServer().getPluginManager().registerEvents(worldEditHistoryListener, this);
        getServer().getPluginManager().registerEvents(updateChecker, this);

        // Register WorldEdit EventBus listener
        WorldEdit.getInstance().getEventBus().register(worldEditHistoryListener);

        // Register command
        PluginCommand cmd = getCommand("editdeck");
        if (cmd != null) {
            EditDeckCommand executor = new EditDeckCommand(this);
            cmd.setExecutor(executor);
            cmd.setTabCompleter(executor);
        }

        // Start particle preview / selection viewer task & ghost preview task, warm schematic cache
        selectionViewerTask.start(configManager.getPreviewIntervalTicks());
        ghostPreviewManager.startTask();
        if (configManager.isSchematicEnabled()) {
            schematicService.refreshAsync(null);
        }

        // bStats metrics
        int pluginId = 36341;
        Metrics metrics = new Metrics(this, pluginId);
        metrics.addCustomChart(new SimplePie("worldedit_provider", () ->
                worldEditHook.isFawePresent() ? "FAWE" : "WorldEdit"));
        metrics.addCustomChart(new SimplePie("vault_hooked", () ->
                vaultHook.isAvailable() ? "Yes" : "No"));
        metrics.addCustomChart(new SimplePie("schematics_enabled", () ->
                configManager.isSchematicEnabled() ? "Enabled" : "Disabled"));

        updateChecker.checkAsync();

        getLogger().info("EditDeck enabled on " + SchedulerUtil.getPlatformName() + "! Hooked into "
                + (worldEditHook.isFawePresent() ? "FastAsyncWorldEdit" : "WorldEdit")
                + (vaultHook.isAvailable() ? " + Vault Economy" : "")
                + (configManager.isProxyEnabled() ? " + Proxy Bridge" : "") + ".");

        if (configManager.isConsoleOnLoad()) {
            boolean yamlDeckLoaded = getServer().getPluginManager().getPlugin("YamlDeck") != null;
            getLogger().info("========================================");
            getLogger().info(" EditDeck v" + getPluginMeta().getVersion() + " is ready!");
            if (yamlDeckLoaded) {
                getLogger().info(" YamlDeck detected — Deck Suite active!");
            }
            if (!configManager.getWebsiteUrl().isBlank()) {
                getLogger().info(" Website: " + configManager.getWebsiteUrl());
            }
            getLogger().info("========================================");
        }
    }

    @Override
    public void onDisable() {
        if (proxyBridgeListener != null) {
            proxyBridgeListener.unregister();
        }
        if (hookManager != null) {
            hookManager.shutdown();
        }
        if (selectionViewerTask != null) {
            selectionViewerTask.stop();
        }
        if (ghostPreviewManager != null) {
            ghostPreviewManager.stopTask();
            ghostPreviewManager.clearAll();
        }
        if (worldEditHistoryListener != null) {
            try {
                WorldEdit.getInstance().getEventBus().unregister(worldEditHistoryListener);
            } catch (Exception ignored) {
            }
        }
    }

    public void reload() {
        configManager.reload();
        paletteManager.loadFile();
        regionManager.loadFile();
        playerDataManager.loadFile();
        schematicMetaManager.reload();
        hookManager.init();
        vaultHook.setup();
        selectionViewerTask.start(configManager.getPreviewIntervalTicks());
        if (ghostPreviewManager != null) {
            ghostPreviewManager.clearAll();
            ghostPreviewManager.startTask();
        }
        if (proxyBridgeListener != null) {
            proxyBridgeListener.unregister();
            proxyBridgeListener.register();
        }
        if (configManager.isSchematicEnabled()) {
            schematicService.refreshAsync(null);
        }
    }

    public ConfigManager getConfigManager() {
        return configManager;
    }

    public WorldEditHook getWorldEditHook() {
        return worldEditHook;
    }

    public VaultHook getVaultHook() {
        return vaultHook;
    }

    public PaletteManager getPaletteManager() {
        return paletteManager;
    }

    public RegionManager getRegionManager() {
        return regionManager;
    }

    public PlayerDataManager getPlayerDataManager() {
        return playerDataManager;
    }

    public SchematicService getSchematicService() {
        return schematicService;
    }

    public SchematicMetaManager getSchematicMetaManager() {
        return schematicMetaManager;
    }

    public SurvivalBuildService getSurvivalBuildService() {
        return survivalBuildService;
    }

    public HookManager getHookManager() {
        return hookManager;
    }

    public EditHistoryManager getEditHistoryManager() {
        return editHistoryManager;
    }

    public SelectionViewerTask getSelectionViewerTask() {
        return selectionViewerTask;
    }

    public GhostPreviewManager getGhostPreviewManager() {
        return ghostPreviewManager;
    }

    public ChatInputListener getChatInputListener() {
        return chatInputListener;
    }

    public ProxyBridgeListener getProxyBridgeListener() {
        return proxyBridgeListener;
    }
}
