package com.yamldeck.listener;

import com.yamldeck.gui.YamlDeckHolder;
import com.yamldeck.gui.GuiManager;
import com.yamldeck.session.EditSession;
import com.yamldeck.session.PendingInput;
import com.yamldeck.util.ItemBuilder;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.List;

/**
 * Handles all inventory click/drag protections and GUI navigation interactions.
 */
public final class GuiListener implements Listener {

    private final GuiManager guiManager;

    public GuiListener(GuiManager guiManager) {
        this.guiManager = guiManager;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof YamlDeckHolder holder)) {
            return;
        }
        event.setCancelled(true);

        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        if (!player.hasPermission("yamldeck.admin")) {
            player.closeInventory();
            return;
        }
        if (event.getClickedInventory() == null
                || !event.getClickedInventory().equals(event.getView().getTopInventory())) {
            return;
        }

        int slot = event.getSlot();
        switch (holder.getViewType()) {
            case PLUGIN_SELECTOR -> handlePluginSelectorClick(player, holder, slot, event.getCurrentItem());
            case YAML_BROWSER -> handleYamlBrowserClick(player, holder, slot, event);
            case LIST_EDITOR -> handleListEditorClick(player, holder, slot, event.getCurrentItem());
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof YamlDeckHolder) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        guiManager.clearPlayerState(event.getPlayer().getUniqueId());
    }

    private void handlePluginSelectorClick(Player player, YamlDeckHolder holder, int slot, ItemStack clicked) {
        if (slot == GuiManager.SLOT_BACK && clicked != null && clicked.getType() == Material.ARROW) {
            guiManager.openPluginSelector(player, holder.getPage() - 1);
            return;
        }
        if (slot == GuiManager.SLOT_CLOSE_OR_SAVE && clicked != null && clicked.getType() == Material.ARROW) {
            guiManager.openPluginSelector(player, holder.getPage() + 1);
            return;
        }

        String pluginName = holder.getSlotTarget(slot);
        if (pluginName == null) {
            return;
        }
        Plugin target = Bukkit.getPluginManager().getPlugin(pluginName);
        if (target == null) {
            player.sendMessage(ItemBuilder.color("&c[YamlDeck] Plugin '" + pluginName + "' is no longer loaded."));
            guiManager.openPluginSelector(player, holder.getPage());
            return;
        }
        guiManager.openPluginConfig(player, target);
    }

    private void handleYamlBrowserClick(Player player, YamlDeckHolder holder, int slot, InventoryClickEvent event) {
        EditSession session = holder.getSession();
        if (session == null) {
            guiManager.openPluginSelector(player, 0);
            return;
        }

        ItemStack clicked = event.getCurrentItem();
        if (slot == GuiManager.SLOT_BACK) {
            if (session.navigateUp()) {
                guiManager.openYamlBrowser(player, session);
            } else {
                guiManager.openPluginSelector(player, 0);
            }
            return;
        }
        if (slot == GuiManager.SLOT_PREV_PAGE && clicked != null && clicked.getType() == Material.SPECTRAL_ARROW) {
            session.setPage(holder.getPage() - 1);
            guiManager.openYamlBrowser(player, session);
            return;
        }
        if (slot == GuiManager.SLOT_CENTER_ACTION) {
            guiManager.performSaveAndReload(player, session);
            guiManager.openYamlBrowser(player, session);
            return;
        }
        if (slot == GuiManager.SLOT_RELOAD_DISK) {
            guiManager.performReloadFromDisk(player, session);
            guiManager.openYamlBrowser(player, session);
            return;
        }
        if (slot == GuiManager.SLOT_NEXT_PAGE && clicked != null && clicked.getType() == Material.SPECTRAL_ARROW) {
            session.setPage(holder.getPage() + 1);
            guiManager.openYamlBrowser(player, session);
            return;
        }
        if (slot == GuiManager.SLOT_CLOSE_OR_SAVE) {
            player.closeInventory();
            return;
        }

        String fullPath = holder.getSlotTarget(slot);
        if (fullPath == null) {
            return;
        }

        YamlConfiguration config = session.getConfig();
        if (config.isConfigurationSection(fullPath)) {
            session.setCurrentSectionPath(fullPath);
            guiManager.openYamlBrowser(player, session);
            return;
        }

        if (config.isBoolean(fullPath)) {
            config.set(fullPath, !config.getBoolean(fullPath));
            session.markDirty();
            guiManager.openYamlBrowser(player, session);
            return;
        }

        Object raw = config.get(fullPath);
        if (raw instanceof Number num) {
            boolean isDecimal = (num instanceof Double || num instanceof Float);
            if (event.isShiftClick()) {
                player.closeInventory();
                guiManager.setPendingInput(player.getUniqueId(),
                        new PendingInput(PendingInput.InputType.NUMBER, session, fullPath, holder.getPage(), isDecimal));
                player.sendMessage(ItemBuilder.color("&e[YamlDeck] Enter exact "
                        + (isDecimal ? "decimal" : "integer")
                        + " for &f" + fullPath + " &e(or type &ccancel&e):"));
                return;
            }
            int delta = event.isRightClick() ? -1 : 1;
            if (isDecimal) {
                double updated = Math.round((num.doubleValue() + delta) * 1_000_000.0) / 1_000_000.0;
                config.set(fullPath, updated);
            } else if (num instanceof Long) {
                config.set(fullPath, num.longValue() + delta);
            } else {
                config.set(fullPath, num.intValue() + delta);
            }
            session.markDirty();
            guiManager.openYamlBrowser(player, session);
            return;
        }

        if (config.isString(fullPath)) {
            player.closeInventory();
            guiManager.setPendingInput(player.getUniqueId(),
                    new PendingInput(PendingInput.InputType.STRING, session, fullPath, holder.getPage(), false));
            player.sendMessage(ItemBuilder.color("&e[YamlDeck] Enter new string for &f"
                    + fullPath + " &e(or type &ccancel&e):"));
            return;
        }

        if (GuiManager.isStringList(raw)) {
            guiManager.openListEditor(player, session, fullPath, 0);
        }
    }

    private void handleListEditorClick(Player player, YamlDeckHolder holder, int slot, ItemStack clicked) {
        EditSession session = holder.getSession();
        String listKeyPath = holder.getListKeyPath();
        if (session == null || listKeyPath == null) {
            guiManager.openPluginSelector(player, 0);
            return;
        }

        if (slot == GuiManager.SLOT_BACK) {
            guiManager.openYamlBrowser(player, session);
            return;
        }
        if (slot == GuiManager.SLOT_PREV_PAGE && clicked != null && clicked.getType() == Material.SPECTRAL_ARROW) {
            guiManager.openListEditor(player, session, listKeyPath, holder.getPage() - 1);
            return;
        }
        if (slot == GuiManager.SLOT_CENTER_ACTION) {
            player.closeInventory();
            guiManager.setPendingInput(player.getUniqueId(),
                    new PendingInput(PendingInput.InputType.LIST_ADD, session, listKeyPath, holder.getPage(), false));
            player.sendMessage(ItemBuilder.color("&e[YamlDeck] Enter new list entry for &f"
                    + listKeyPath + " &e(or type &ccancel&e):"));
            return;
        }
        if (slot == GuiManager.SLOT_NEXT_PAGE && clicked != null && clicked.getType() == Material.SPECTRAL_ARROW) {
            guiManager.openListEditor(player, session, listKeyPath, holder.getPage() + 1);
            return;
        }
        if (slot == GuiManager.SLOT_CLOSE_OR_SAVE) {
            guiManager.performSaveAndReload(player, session);
            guiManager.openListEditor(player, session, listKeyPath, holder.getPage());
            return;
        }

        String indexStr = holder.getSlotTarget(slot);
        if (indexStr == null) {
            return;
        }
        try {
            int index = Integer.parseInt(indexStr);
            List<String> list = new ArrayList<>(session.getConfig().getStringList(listKeyPath));
            if (index >= 0 && index < list.size()) {
                list.remove(index);
                session.getConfig().set(listKeyPath, list);
                session.markDirty();
            }
            guiManager.openListEditor(player, session, listKeyPath, holder.getPage());
        } catch (NumberFormatException ignored) {
            // Non-index slot
        }
    }
}
