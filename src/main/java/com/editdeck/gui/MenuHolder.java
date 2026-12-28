package com.editdeck.gui;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.jetbrains.annotations.NotNull;

/**
 * InventoryHolder that binds a Bukkit Inventory to an EditDeck MenuView.
 */
public class MenuHolder implements InventoryHolder {

    private final MenuView menu;

    public MenuHolder(MenuView menu) {
        this.menu = menu;
    }

    public MenuView getMenu() {
        return menu;
    }

    @Override
    public @NotNull Inventory getInventory() {
        return menu.getInventory();
    }
}
