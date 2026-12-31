package com.editdeck.gui;

import com.editdeck.util.MessageUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Shared visual styling helpers for all EditDeck GUIs.
 * Provides consistent high-contrast titles, two-tone borders, clean spacing,
 * and standardized tooltip lore with zero vanilla clutter.
 */
public final class GuiTheme {

    private GuiTheme() {
    }

    /**
     * High-contrast menu title: {@code &8&lEditDeck &7» &3<Menu Name>}.
     */
    public static Component title(String menuName) {
        return MessageUtil.color("&8&lEditDeck &7» &3" + menuName);
    }

    /**
     * Black stained glass pane used for top/bottom borders and divider bars.
     */
    public static ItemStack borderPane() {
        return MessageUtil.createItem(Material.BLACK_STAINED_GLASS_PANE, " ");
    }

    /**
     * Subtle light gray stained glass pane used only for empty interactive slots.
     */
    public static ItemStack emptySlotPane(String name, String category, List<String> description, String... actions) {
        return item(Material.LIGHT_GRAY_STAINED_GLASS_PANE, name, category, description, actions);
    }

    /**
     * Frames the top row (0..8) and bottom row (size-9..size-1) with black glass panes,
     * leaving inner slots completely empty (Air) so buttons stand out cleanly.
     */
    public static void frameInventory(Inventory inv) {
        inv.clear();
        int size = inv.getSize();
        ItemStack pane = borderPane();
        for (int i = 0; i < 9 && i < size; i++) {
            inv.setItem(i, pane);
        }
        int bottomStart = Math.max(0, size - 9);
        for (int i = bottomStart; i < size; i++) {
            inv.setItem(i, pane);
        }
    }

    /**
     * Fills an entire 9-slot row with black glass panes (0-indexed row).
     */
    public static void fillRow(Inventory inv, int row) {
        ItemStack pane = borderPane();
        int start = row * 9;
        for (int i = start; i < start + 9 && i < inv.getSize(); i++) {
            inv.setItem(i, pane);
        }
    }

    /**
     * Builds a standardized lore block:
     * category tag, blank line, description lines, blank line, action prompts.
     */
    public static List<String> lore(String category, List<String> description, String... actions) {
        List<String> lines = new ArrayList<>();
        if (category != null && !category.isBlank()) {
            lines.add("&8" + category.toUpperCase());
        }
        if (description != null && !description.isEmpty()) {
            if (!lines.isEmpty()) {
                lines.add("");
            }
            for (String line : description) {
                lines.add(line);
            }
        }
        if (actions != null && actions.length > 0) {
            if (!lines.isEmpty()) {
                lines.add("");
            }
            for (String action : actions) {
                if (action != null && !action.isBlank()) {
                    lines.add(action);
                }
            }
        }
        return lines;
    }

    public static ItemStack item(Material mat, String name, String category,
                                 List<String> description, String... actions) {
        return MessageUtil.createItem(mat, name, lore(category, description, actions));
    }

    public static ItemStack toggleItem(boolean enabled, Material onMat, Material offMat,
                                       String label, String category, List<String> description,
                                       String actionPrompt) {
        List<String> desc = new ArrayList<>(description);
        desc.add("&7Status: " + (enabled ? "&aENABLED" : "&cDISABLED"));
        return item(
                enabled ? onMat : offMat,
                label + " " + (enabled ? "&aENABLED" : "&cDISABLED"),
                category,
                desc,
                actionPrompt
        );
    }

    public static ItemStack backItem(String targetName) {
        return item(Material.ARROW, "&e&lBack to " + targetName,
                "NAVIGATION",
                List.of("&7Return to the previous menu."),
                "&e▸ Left-Click &7to go back");
    }

    public static ItemStack closeItem() {
        return item(Material.BARRIER, "&c&lClose Menu",
                "NAVIGATION",
                List.of("&7Close this EditDeck interface."),
                "&e▸ Left-Click &7to close");
    }
}
