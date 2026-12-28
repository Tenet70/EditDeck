package com.yamldeck.gui;

import com.yamldeck.session.EditSession;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.util.HashMap;
import java.util.Map;

/**
 * Custom {@link InventoryHolder} used to identify YamlDeck inventories
 * and map clicked slots to their underlying targets without parsing item names.
 */
public final class YamlDeckHolder implements InventoryHolder {

    public enum ViewType {
        PLUGIN_SELECTOR,
        YAML_BROWSER,
        LIST_EDITOR
    }

    private final ViewType viewType;
    private final int page;
    private final EditSession session;
    private final String listKeyPath;
    private final Map<Integer, String> slotTargets = new HashMap<>();
    private Inventory inventory;

    public YamlDeckHolder(ViewType viewType, int page, EditSession session, String listKeyPath) {
        this.viewType = viewType;
        this.page = page;
        this.session = session;
        this.listKeyPath = listKeyPath;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    public void setInventory(Inventory inventory) {
        this.inventory = inventory;
    }

    public ViewType getViewType() {
        return viewType;
    }

    public int getPage() {
        return page;
    }

    public EditSession getSession() {
        return session;
    }

    public String getListKeyPath() {
        return listKeyPath;
    }

    public void bindSlot(int slot, String target) {
        slotTargets.put(slot, target);
    }

    public String getSlotTarget(int slot) {
        return slotTargets.get(slot);
    }
}
