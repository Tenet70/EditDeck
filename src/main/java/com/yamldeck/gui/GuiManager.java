package com.yamldeck.gui;

import com.yamldeck.session.EditSession;
import com.yamldeck.session.PendingInput;
import com.yamldeck.util.ItemBuilder;
import com.yamldeck.util.PathSecurity;
import com.yamldeck.webhook.DiscordWebhookNotifier;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Builds and manages all YamlDeck inventory views, edit sessions, and chat input prompts.
 */
public final class GuiManager {

    public static final int INVENTORY_SIZE = 54;
    public static final int PAGE_SIZE = 45;

    public static final int SLOT_BACK = 45;
    public static final int SLOT_PREV_PAGE = 46;
    public static final int SLOT_CENTER_ACTION = 49;
    public static final int SLOT_RELOAD_DISK = 50;
    public static final int SLOT_NEXT_PAGE = 52;
    public static final int SLOT_CLOSE_OR_SAVE = 53;

    private final Map<UUID, EditSession> sessions = new ConcurrentHashMap<>();
    private final Map<UUID, PendingInput> pendingInputs = new ConcurrentHashMap<>();
    private volatile DiscordWebhookNotifier notifier;

    public void setNotifier(DiscordWebhookNotifier notifier) {
        this.notifier = notifier;
    }

    public void clearPlayerState(UUID playerId) {
        sessions.remove(playerId);
        pendingInputs.remove(playerId);
    }

    public EditSession getSession(UUID playerId) {
        return sessions.get(playerId);
    }

    public PendingInput getPendingInput(UUID playerId) {
        return pendingInputs.get(playerId);
    }

    public void setPendingInput(UUID playerId, PendingInput input) {
        pendingInputs.put(playerId, input);
    }

    public PendingInput clearPendingInput(UUID playerId) {
        return pendingInputs.remove(playerId);
    }

    /**
     * Opens the 54-slot Plugin Selector GUI listing all loaded plugins with a {@code config.yml}.
     */
    public void openPluginSelector(Player player, int requestedPage) {
        List<PluginEntry> entries = collectEditablePlugins();
        int totalPages = Math.max(1, (int) Math.ceil(entries.size() / (double) PAGE_SIZE));
        int page = Math.max(0, Math.min(requestedPage, totalPages - 1));

        YamlDeckHolder holder = new YamlDeckHolder(YamlDeckHolder.ViewType.PLUGIN_SELECTOR, page, null, null);
        Inventory inv = Bukkit.createInventory(holder, INVENTORY_SIZE,
                ItemBuilder.color("&8YamlDeck &7- &fPlugins (" + (page + 1) + "/" + totalPages + ")"));
        holder.setInventory(inv);

        int start = page * PAGE_SIZE;
        int end = Math.min(start + PAGE_SIZE, entries.size());
        for (int i = start; i < end; i++) {
            int slot = i - start;
            PluginEntry entry = entries.get(i);
            ItemStack icon = ItemBuilder.of(Material.WRITABLE_BOOK)
                    .name("&e" + entry.plugin().getName())
                    .lore(
                            "&7Version: &f" + entry.plugin().getDescription().getVersion(),
                            "&7File Size: &f" + PathSecurity.formatFileSize(entry.sizeBytes()),
                            "",
                            "&aClick to edit config.yml"
                    )
                    .hideFlags()
                    .build();
            inv.setItem(slot, icon);
            holder.bindSlot(slot, entry.plugin().getName());
        }

        fillBottomBar(inv);
        if (page > 0) {
            inv.setItem(SLOT_BACK, ItemBuilder.of(Material.ARROW)
                    .name("&ePrevious Page")
                    .lore("&7Go to page " + page)
                    .build());
        }
        inv.setItem(SLOT_CENTER_ACTION, ItemBuilder.of(Material.BOOK)
                .name("&bPlugin Selector")
                .lore(
                        "&7Found &f" + entries.size() + " &7plugin(s) with config.yml",
                        "&7Page &f" + (page + 1) + " &7of &f" + totalPages
                )
                .build());
        if (page < totalPages - 1) {
            inv.setItem(SLOT_CLOSE_OR_SAVE, ItemBuilder.of(Material.ARROW)
                    .name("&eNext Page")
                    .lore("&7Go to page " + (page + 2))
                    .build());
        }

        player.openInventory(inv);
    }

    /**
     * Starts (or replaces) an edit session for the given plugin and opens its YAML browser.
     */
    public void openPluginConfig(Player player, Plugin targetPlugin) {
        Optional<Path> configOpt = PathSecurity.resolveSafePluginFile(targetPlugin, "config.yml");
        Optional<Path> backupOpt = PathSecurity.resolveSafePluginFile(targetPlugin, "config.yml.bak");
        if (configOpt.isEmpty() || backupOpt.isEmpty() || !Files.isRegularFile(configOpt.get())) {
            player.sendMessage(ItemBuilder.color("&c[YamlDeck] Could not safely access config.yml for " + targetPlugin.getName() + "."));
            return;
        }

        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(configOpt.get().toFile());
        EditSession session = new EditSession(targetPlugin, configOpt.get(), backupOpt.get(), yaml);
        sessions.put(player.getUniqueId(), session);
        openYamlBrowser(player, session);
    }

    /**
     * Opens the YAML Key Browser GUI for the session's current section and page.
     */
    public void openYamlBrowser(Player player, EditSession session) {
        String sectionPath = session.getCurrentSectionPath();
        ConfigurationSection section = sectionPath.isEmpty()
                ? session.getConfig()
                : session.getConfig().getConfigurationSection(sectionPath);

        if (section == null) {
            session.setCurrentSectionPath("");
            section = session.getConfig();
        }

        List<String> keys = new ArrayList<>(section.getKeys(false));
        int totalPages = Math.max(1, (int) Math.ceil(keys.size() / (double) PAGE_SIZE));
        int page = Math.max(0, Math.min(session.getPage(), totalPages - 1));
        session.setPage(page);

        String titleSuffix = sectionPath.isEmpty() ? "root" : sectionPath;
        String rawTitle = "&8Config: &f" + session.getTargetPlugin().getName() + " &7(" + titleSuffix + ")";
        if (rawTitle.length() > 32) {
            rawTitle = rawTitle.substring(0, 29) + "...";
        }

        YamlDeckHolder holder = new YamlDeckHolder(YamlDeckHolder.ViewType.YAML_BROWSER, page, session, null);
        Inventory inv = Bukkit.createInventory(holder, INVENTORY_SIZE, ItemBuilder.color(rawTitle));
        holder.setInventory(inv);

        int start = page * PAGE_SIZE;
        int end = Math.min(start + PAGE_SIZE, keys.size());
        for (int i = start; i < end; i++) {
            int slot = i - start;
            String key = keys.get(i);
            String fullPath = sectionPath.isEmpty() ? key : sectionPath + "." + key;
            inv.setItem(slot, createNodeIcon(section, key));
            holder.bindSlot(slot, fullPath);
        }

        fillBottomBar(inv);

        String backTarget = sectionPath.isEmpty() ? "Plugin Selector" : "Parent Section";
        inv.setItem(SLOT_BACK, ItemBuilder.of(Material.ARROW)
                .name("&eBack")
                .lore("&7Return to &f" + backTarget)
                .build());

        if (page > 0) {
            inv.setItem(SLOT_PREV_PAGE, ItemBuilder.of(Material.SPECTRAL_ARROW)
                    .name("&ePrevious Page")
                    .lore("&7Page " + page + " / " + totalPages)
                    .build());
        }

        inv.setItem(SLOT_CENTER_ACTION, ItemBuilder.of(Material.EMERALD)
                .name("&aSave & Reload")
                .lore(
                        session.isDirty() ? "&eStatus: Unsaved changes" : "&aStatus: Up to date",
                        "&7Writes config.yml & calls reloadConfig()",
                        session.isBackupCreated()
                                ? "&7Session backup: &aCreated (config.yml.bak)"
                                : "&7Backup: &fAuto-creates config.yml.bak on save",
                        "",
                        "&aClick to save & reload"
                )
                .build());

        inv.setItem(SLOT_RELOAD_DISK, ItemBuilder.of(Material.CLOCK)
                .name("&bReload from Disk")
                .lore(
                        "&7Discards unsaved GUI edits,",
                        "&7reloads config.yml from disk,",
                        "&7and calls reloadConfig().",
                        "",
                        "&eClick to reload from disk"
                )
                .build());

        if (page < totalPages - 1) {
            inv.setItem(SLOT_NEXT_PAGE, ItemBuilder.of(Material.SPECTRAL_ARROW)
                    .name("&eNext Page")
                    .lore("&7Page " + (page + 2) + " / " + totalPages)
                    .build());
        }

        inv.setItem(SLOT_CLOSE_OR_SAVE, ItemBuilder.of(Material.BARRIER)
                .name("&cClose")
                .lore("&7Close YamlDeck")
                .build());

        player.openInventory(inv);
    }

    /**
     * Opens the String List sub-GUI for editing individual list entries.
     */
    public void openListEditor(Player player, EditSession session, String listKeyPath, int requestedPage) {
        List<String> entries = session.getConfig().getStringList(listKeyPath);
        int totalPages = Math.max(1, (int) Math.ceil(entries.size() / (double) PAGE_SIZE));
        int page = Math.max(0, Math.min(requestedPage, totalPages - 1));

        String rawTitle = "&8List: &f" + listKeyPath;
        if (rawTitle.length() > 32) {
            rawTitle = rawTitle.substring(0, 29) + "...";
        }

        YamlDeckHolder holder = new YamlDeckHolder(YamlDeckHolder.ViewType.LIST_EDITOR, page, session, listKeyPath);
        Inventory inv = Bukkit.createInventory(holder, INVENTORY_SIZE, ItemBuilder.color(rawTitle));
        holder.setInventory(inv);

        int start = page * PAGE_SIZE;
        int end = Math.min(start + PAGE_SIZE, entries.size());
        for (int i = start; i < end; i++) {
            int slot = i - start;
            String value = entries.get(i);
            inv.setItem(slot, ItemBuilder.of(Material.PAPER)
                    .name("&fEntry #" + (i + 1))
                    .lore(
                            "&7Value: &f\"" + truncate(value, 48) + "\"",
                            "",
                            "&cClick to remove entry"
                    )
                    .build());
            holder.bindSlot(slot, String.valueOf(i));
        }

        fillBottomBar(inv);

        inv.setItem(SLOT_BACK, ItemBuilder.of(Material.ARROW)
                .name("&eBack")
                .lore("&7Return to YAML browser")
                .build());

        if (page > 0) {
            inv.setItem(SLOT_PREV_PAGE, ItemBuilder.of(Material.SPECTRAL_ARROW)
                    .name("&ePrevious Page")
                    .lore("&7Page " + page + " / " + totalPages)
                    .build());
        }

        inv.setItem(SLOT_CENTER_ACTION, ItemBuilder.of(Material.WRITABLE_BOOK)
                .name("&aAdd Entry")
                .lore(
                        "&7Total entries: &f" + entries.size(),
                        "&eClick to add a new entry in chat"
                )
                .build());

        if (page < totalPages - 1) {
            inv.setItem(SLOT_NEXT_PAGE, ItemBuilder.of(Material.SPECTRAL_ARROW)
                    .name("&eNext Page")
                    .lore("&7Page " + (page + 2) + " / " + totalPages)
                    .build());
        }

        inv.setItem(SLOT_CLOSE_OR_SAVE, ItemBuilder.of(Material.EMERALD)
                .name("&aSave & Reload")
                .lore(
                        session.isDirty() ? "&eStatus: Unsaved changes" : "&aStatus: Up to date",
                        "&aClick to save & reload"
                )
                .build());

        player.openInventory(inv);
    }

    public void performSaveAndReload(Player player, EditSession session) {
        try {
            session.saveAndReload();
            player.sendMessage(ItemBuilder.color("&a[YamlDeck] Saved & reloaded &f"
                    + session.getTargetPlugin().getName() + "&a."));
            if (notifier != null) {
                notifier.notifyConfigAction(player.getName(), session.getTargetPlugin().getName(),
                        "In-Game Save & Reload", "Saved config.yml and called reloadConfig()", 0x57F287);
            }
        } catch (IOException | SecurityException e) {
            player.sendMessage(ItemBuilder.color("&c[YamlDeck] Failed to save config.yml: " + e.getMessage()));
        }
    }

    public void performReloadFromDisk(Player player, EditSession session) {
        try {
            session.reloadFromDisk();
            player.sendMessage(ItemBuilder.color("&b[YamlDeck] Reloaded &f"
                    + session.getTargetPlugin().getName() + " &bfrom disk."));
            if (notifier != null) {
                notifier.notifyConfigAction(player.getName(), session.getTargetPlugin().getName(),
                        "In-Game Reload from Disk", "Reloaded config.yml from disk", 0x5865F2);
            }
        } catch (IOException | SecurityException e) {
            player.sendMessage(ItemBuilder.color("&c[YamlDeck] Failed to reload config.yml: " + e.getMessage()));
        }
    }

    /**
     * Refreshes any active in-memory edit sessions for the given plugin after an external reload or edit.
     */
    public void reloadActiveSessionsFor(Plugin targetPlugin) {
        String name = targetPlugin.getName();
        for (Map.Entry<UUID, EditSession> entry : sessions.entrySet()) {
            EditSession session = entry.getValue();
            if (session.getTargetPlugin().getName().equalsIgnoreCase(name)) {
                try {
                    session.reloadFromDisk();
                    Player viewer = Bukkit.getPlayer(entry.getKey());
                    if (viewer != null && viewer.getOpenInventory().getTopInventory().getHolder() instanceof YamlDeckHolder holder
                            && holder.getViewType() == YamlDeckHolder.ViewType.YAML_BROWSER) {
                        openYamlBrowser(viewer, session);
                    }
                } catch (IOException | SecurityException ignored) {
                    // Best-effort session refresh
                }
            }
        }
    }

    private ItemStack createNodeIcon(ConfigurationSection section, String key) {
        if (section.isConfigurationSection(key)) {
            ConfigurationSection sub = section.getConfigurationSection(key);
            int childCount = sub == null ? 0 : sub.getKeys(false).size();
            return ItemBuilder.of(Material.CHEST)
                    .name("&6" + key)
                    .lore(
                            "&7Type: &fSection (" + childCount + " keys)",
                            "",
                            "&eClick to open section"
                    )
                    .build();
        }

        if (section.isBoolean(key)) {
            boolean value = section.getBoolean(key);
            return ItemBuilder.of(value ? Material.LIME_DYE : Material.RED_DYE)
                    .name((value ? "&a" : "&c") + key)
                    .lore(
                            "&7Type: &fBoolean",
                            "&7Value: " + (value ? "&atrue" : "&cfalse"),
                            "",
                            "&eClick to toggle"
                    )
                    .build();
        }

        Object raw = section.get(key);
        if (raw instanceof Number num) {
            boolean isDecimal = (num instanceof Double || num instanceof Float);
            return ItemBuilder.of(Material.REPEATER)
                    .name("&b" + key)
                    .lore(
                            "&7Type: &f" + (isDecimal ? "Double" : "Integer"),
                            "&7Value: &f" + num,
                            "",
                            "&eLeft-Click: &a+1",
                            "&eRight-Click: &c-1",
                            "&eShift-Click: &bEnter exact value"
                    )
                    .build();
        }

        if (section.isString(key)) {
            String value = section.getString(key, "");
            return ItemBuilder.of(Material.NAME_TAG)
                    .name("&d" + key)
                    .lore(
                            "&7Type: &fString",
                            "&7Value: &f\"" + truncate(value, 48) + "\"",
                            "",
                            "&eClick to edit in chat"
                    )
                    .build();
        }

        if (isStringList(raw)) {
            List<String> list = section.getStringList(key);
            List<String> lore = new ArrayList<>();
            lore.add("&7Type: &fString List (" + list.size() + " entries)");
            int previewLimit = Math.min(3, list.size());
            for (int i = 0; i < previewLimit; i++) {
                lore.add("&8- &f" + truncate(list.get(i), 40));
            }
            if (list.size() > previewLimit) {
                lore.add("&8... and " + (list.size() - previewLimit) + " more");
            }
            lore.add("");
            lore.add("&eClick to manage entries");
            return ItemBuilder.of(Material.BOOK)
                    .name("&e" + key)
                    .lore(lore)
                    .build();
        }

        String typeName = raw == null ? "null" : raw.getClass().getSimpleName();
        return ItemBuilder.of(Material.BARRIER)
                .name("&7" + key)
                .lore(
                        "&7Type: &cUnsupported (" + typeName + ")",
                        "&7Value: &8" + truncate(String.valueOf(raw), 40)
                )
                .build();
    }

    public static boolean isStringList(Object raw) {
        if (!(raw instanceof List<?> list)) {
            return false;
        }
        for (Object item : list) {
            if (!(item instanceof String)) {
                return false;
            }
        }
        return true;
    }

    private void fillBottomBar(Inventory inv) {
        ItemStack pane = ItemBuilder.fillerPane();
        for (int slot = PAGE_SIZE; slot < INVENTORY_SIZE; slot++) {
            inv.setItem(slot, pane);
        }
    }

    private List<PluginEntry> collectEditablePlugins() {
        List<PluginEntry> result = new ArrayList<>();
        for (Plugin plugin : Bukkit.getPluginManager().getPlugins()) {
            Optional<Path> configPath = PathSecurity.resolveSafePluginFile(plugin, "config.yml");
            if (configPath.isPresent() && Files.isRegularFile(configPath.get())) {
                try {
                    long size = Files.size(configPath.get());
                    result.add(new PluginEntry(plugin, size));
                } catch (IOException ignored) {
                    // Skip unreadable config files
                }
            }
        }
        result.sort(Comparator.comparing(e -> e.plugin().getName(), String.CASE_INSENSITIVE_ORDER));
        return result;
    }

    private static String truncate(String text, int maxLen) {
        if (text == null) {
            return "";
        }
        if (text.length() <= maxLen) {
            return text;
        }
        return text.substring(0, maxLen - 3) + "...";
    }

    private record PluginEntry(Plugin plugin, long sizeBytes) {
    }
}
