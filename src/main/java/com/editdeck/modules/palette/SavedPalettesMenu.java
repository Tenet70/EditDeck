package com.editdeck.modules.palette;

import com.editdeck.gui.GuiTheme;
import com.editdeck.gui.MenuHolder;
import com.editdeck.gui.MenuView;
import com.editdeck.plugin.EditDeckPlugin;
import com.editdeck.util.MessageUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Sub-GUI displaying a player's saved palettes from palettes.yml.
 */
public class SavedPalettesMenu implements MenuView {

    private final EditDeckPlugin plugin;
    private final Player player;
    private final Inventory inventory;
    private final List<DisplayedEntry> displayed = new ArrayList<>();

    private record DisplayedEntry(PaletteManager.SavedPalette palette, boolean preset) {}

    public SavedPalettesMenu(EditDeckPlugin plugin, Player player) {
        this.plugin = plugin;
        this.player = player;
        this.inventory = Bukkit.createInventory(new MenuHolder(this), 54,
                GuiTheme.title("Saved Palettes"));
        render();
    }

    public void render() {
        inventory.clear();
        displayed.clear();

        int slot = 0;

        // Starter Presets first
        Map<String, PaletteManager.SavedPalette> presets = plugin.getPaletteManager().getStarterPresets();
        for (PaletteManager.SavedPalette preset : presets.values()) {
            if (slot >= 45) break;
            Material icon = preset.entries().values().stream()
                    .findFirst()
                    .map(PaletteEntry::getMaterial)
                    .orElse(Material.PAINTING);

            List<String> lore = new ArrayList<>();
            lore.add("&bBuilt-in Starter Preset");
            lore.add("&7Blocks: &f" + preset.entries().size());
            lore.add("&7Pattern: &b" + (preset.pattern().isEmpty() ? "(empty)" : preset.pattern()));
            lore.add("");
            lore.add("&aLeft-Click: &7Load into Palette Builder");

            inventory.setItem(slot, MessageUtil.createItem(icon, "&b&l[Preset] &f" + preset.name(), lore));
            displayed.add(new DisplayedEntry(preset, true));
            slot++;
        }

        // Player's saved palettes
        Map<String, PaletteManager.SavedPalette> saved = plugin.getPaletteManager().getSavedPalettes(player.getUniqueId());
        for (PaletteManager.SavedPalette palette : saved.values()) {
            if (slot >= 45) break;
            Material icon = palette.entries().values().stream()
                    .findFirst()
                    .map(PaletteEntry::getMaterial)
                    .orElse(Material.PAINTING);

            List<String> lore = new ArrayList<>();
            lore.add("&7Blocks: &f" + palette.entries().size());
            lore.add("&7Pattern: &b" + (palette.pattern().isEmpty() ? "(empty)" : palette.pattern()));
            lore.add("");
            lore.add("&aLeft-Click: &7Load into Palette Builder");
            lore.add("&cRight-Click: &7Delete saved palette");

            inventory.setItem(slot, MessageUtil.createItem(icon, "&e&l" + palette.name(), lore));
            displayed.add(new DisplayedEntry(palette, false));
            slot++;
        }

        ItemStack filler = GuiTheme.borderPane();
        for (int i = 45; i < 54; i++) {
            inventory.setItem(i, filler);
        }

        inventory.setItem(45, GuiTheme.backItem("Palette Builder"));
        inventory.setItem(49, GuiTheme.closeItem());
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    @Override
    public void handleClick(InventoryClickEvent event) {
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player clicker)) {
            return;
        }
        if (!event.getInventory().equals(event.getClickedInventory())) {
            return;
        }

        int slot = event.getSlot();
        if (slot == 45) {
            clicker.openInventory(new PaletteBuilderMenu(plugin, clicker).getInventory());
            return;
        }
        if (slot == 49) {
            clicker.closeInventory();
            return;
        }

        if (slot >= 0 && slot < displayed.size()) {
            DisplayedEntry entry = displayed.get(slot);
            PaletteManager.SavedPalette chosen = entry.palette();
            String prefix = plugin.getConfigManager().getPrefix();
            if (event.isRightClick()) {
                if (entry.preset()) {
                    MessageUtil.send(clicker, prefix, "&eBuilt-in starter presets cannot be deleted.");
                    return;
                }
                plugin.getPaletteManager().deleteSavedPalette(clicker.getUniqueId(), chosen.name());
                MessageUtil.send(clicker, prefix, "&eDeleted palette &f" + chosen.name() + "&e.");
                render();
            } else {
                plugin.getPaletteManager().loadPaletteIntoActive(clicker.getUniqueId(), chosen);
                MessageUtil.send(clicker, prefix, "&aLoaded palette &f" + chosen.name() + "&a.");
                clicker.openInventory(new PaletteBuilderMenu(plugin, clicker).getInventory());
            }
        }
    }
}
