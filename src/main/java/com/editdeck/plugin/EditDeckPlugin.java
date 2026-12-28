package com.editdeck.plugin;

import com.editdeck.gui.GuiListener;
import com.editdeck.modules.history.EditHistoryManager;
import com.editdeck.modules.history.WorldEditHistoryListener;
import com.editdeck.modules.palette.ChatInputListener;
import com.editdeck.modules.palette.PaletteManager;
import com.editdeck.modules.schematic.SchematicService;
import com.editdeck.modules.selection.RegionManager;
import com.editdeck.util.SelectionViewerTask;
import com.editdeck.util.VaultHook;
import com.editdeck.util.WorldEditHook;
import com.sk89q.worldedit.WorldEdit;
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
    private SchematicService schematicService;
    private EditHistoryManager editHistoryManager;
    private SelectionViewerTask selectionViewerTask;
    private ChatInputListener chatInputListener;
    private WorldEditHistoryListener worldEditHistoryListener;

    @Override
    public void onEnable() {
        this.configManager = new ConfigManager(this);
        this.worldEditHook = new WorldEditHook();
        this.vaultHook = new VaultHook();
        this.paletteManager = new PaletteManager(this);
        this.regionManager = new RegionManager(this);
        this.schematicService = new SchematicService(this);
        this.editHistoryManager = new EditHistoryManager(this);
        this.selectionViewerTask = new SelectionViewerTask(this, worldEditHook);
        this.chatInputListener = new ChatInputListener(this);
        this.worldEditHistoryListener = new WorldEditHistoryListener(this);

        // Register Bukkit listeners
        getServer().getPluginManager().registerEvents(new GuiListener(this), this);
        getServer().getPluginManager().registerEvents(chatInputListener, this);
        getServer().getPluginManager().registerEvents(worldEditHistoryListener, this);

        // Register WorldEdit EventBus listener
        WorldEdit.getInstance().getEventBus().register(worldEditHistoryListener);

        // Register command
        PluginCommand cmd = getCommand("editdeck");
        if (cmd != null) {
            EditDeckCommand executor = new EditDeckCommand(this);
            cmd.setExecutor(executor);
            cmd.setTabCompleter(executor);
        }

        // Start particle preview / selection viewer task and warm schematic cache
        selectionViewerTask.start(configManager.getPreviewIntervalTicks());
        if (configManager.isSchematicEnabled()) {
            schematicService.refreshAsync(null);
        }

        getLogger().info("EditDeck enabled! Hooked into "
                + (worldEditHook.isFawePresent() ? "FastAsyncWorldEdit" : "WorldEdit")
                + (vaultHook.isAvailable() ? " + Vault Economy" : "") + ".");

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
        if (selectionViewerTask != null) {
            selectionViewerTask.stop();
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
        vaultHook.setup();
        selectionViewerTask.start(configManager.getPreviewIntervalTicks());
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

    public SchematicService getSchematicService() {
        return schematicService;
    }

    public EditHistoryManager getEditHistoryManager() {
        return editHistoryManager;
    }

    public SelectionViewerTask getSelectionViewerTask() {
        return selectionViewerTask;
    }

    public ChatInputListener getChatInputListener() {
        return chatInputListener;
    }
}
