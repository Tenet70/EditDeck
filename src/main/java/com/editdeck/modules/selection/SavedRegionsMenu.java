package com.editdeck.modules.selection;

import com.editdeck.gui.MenuHolder;
import com.editdeck.gui.MenuView;
import com.editdeck.plugin.EditDeckPlugin;
import com.editdeck.util.MessageUtil;
import com.editdeck.util.SchedulerUtil;
import com.sk89q.worldedit.regions.Region;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Saved Regions / Bookmarks GUI (/ed regions).
 */
public class SavedRegionsMenu implements MenuView {

    private final EditDeckPlugin plugin;
    private final Player player;
    private final Inventory inventory;
    private final List<RegionManager.SavedRegion> displayed = new ArrayList<>();

    public SavedRegionsMenu(EditDeckPlugin plugin, Player player) {
        this.plugin = plugin;
        this.player = player;
        this.inventory = Bukkit.createInventory(new MenuHolder(this), 54,
                MessageUtil.color("&8&lEditDeck &7— &6Saved Regions"));
        render();
    }

    public void render() {
        inventory.clear();
        displayed.clear();

        Map<String, RegionManager.SavedRegion> saved = plugin.getRegionManager().getSavedRegions(player.getUniqueId());
        int slot = 0;
        for (RegionManager.SavedRegion r : saved.values()) {
            if (slot >= 45) break;
            inventory.setItem(slot, MessageUtil.createItem(Material.FILLED_MAP, "&6&l" + r.name(), List.of(
                    "&7World: &f" + r.worldName(),
                    "&7Min: &f" + r.min().x() + ", " + r.min().y() + ", " + r.min().z(),
                    "&7Max: &f" + r.max().x() + ", " + r.max().y() + ", " + r.max().z(),
                    "&7Volume: &b" + String.format("%,d", r.volume()) + " blocks",
                    "",
                    "&aLeft-Click: &7Re-select & highlight",
                    "&eRight-Click: &7Teleport to region",
                    "&cShift-Click: &7Delete bookmark"
            )));
            displayed.add(r);
            slot++;
        }

        ItemStack filler = MessageUtil.createItem(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int i = 45; i < 54; i++) {
            inventory.setItem(i, filler);
        }

        inventory.setItem(45, MessageUtil.createItem(Material.ARROW, "&e&lBack to Selection Controls"));
        inventory.setItem(49, MessageUtil.createItem(Material.WRITABLE_BOOK, "&a&lSave Current Selection",
                List.of("&7Saves your active WorldEdit", "&7selection as a named bookmark.")));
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
        String prefix = plugin.getConfigManager().getPrefix();
        if (slot == 45) {
            clicker.openInventory(new SelectionControlsMenu(plugin, clicker).getInventory());
            return;
        }
        if (slot == 49) {
            Optional<Region> regionOpt = plugin.getWorldEditHook().getSelection(clicker);
            if (regionOpt.isEmpty()) {
                MessageUtil.send(clicker, prefix, "&cNo active WorldEdit selection to save.");
                return;
            }
            Region region = regionOpt.get().clone();
            String worldName = clicker.getWorld().getName();
            plugin.getChatInputListener().awaitInput(clicker,
                    "&bEnter a name for this region bookmark:",
                    name -> {
                        plugin.getRegionManager().saveRegion(clicker.getUniqueId(), name, worldName, region);
                        MessageUtil.send(clicker, prefix, "&aSaved region bookmark &f" + name + "&a!");
                        clicker.openInventory(new SavedRegionsMenu(plugin, clicker).getInventory());
                    });
            return;
        }

        if (slot >= 0 && slot < displayed.size()) {
            RegionManager.SavedRegion chosen = displayed.get(slot);
            if (event.isShiftClick()) {
                plugin.getRegionManager().deleteRegion(clicker.getUniqueId(), chosen.name());
                MessageUtil.send(clicker, prefix, "&eDeleted region bookmark &f" + chosen.name() + "&e.");
                render();
                return;
            }

            World world = Bukkit.getWorld(chosen.worldName());
            if (world == null) {
                MessageUtil.send(clicker, prefix, "&cWorld &f" + chosen.worldName() + " &cis not loaded.");
                return;
            }
            if (event.isRightClick()) {
                double cx = (chosen.min().x() + chosen.max().x()) / 2.0 + 0.5;
                double cy = chosen.max().y() + 1.0;
                double cz = (chosen.min().z() + chosen.max().z()) / 2.0 + 0.5;
                Location target = new Location(world, cx, cy, cz);
                if (SchedulerUtil.isFolia()) {
                    clicker.teleportAsync(target);
                } else {
                    clicker.teleport(target);
                }
                MessageUtil.send(clicker, prefix, "&aTeleported to &f" + chosen.name() + "&a.");
                clicker.closeInventory();
            } else {
                plugin.getWorldEditHook().selectCuboid(clicker, world, chosen.min(), chosen.max());
                plugin.getSelectionViewerTask().enableSelectionViewer(clicker);
                MessageUtil.send(clicker, prefix, "&aSelected &f" + chosen.name() + " &aand enabled Selection Viewer.");
                clicker.closeInventory();
            }
        }
    }
}
