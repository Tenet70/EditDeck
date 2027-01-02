package com.editdeck.modules.history;

import com.editdeck.gui.GuiTheme;
import com.editdeck.gui.HubMenu;
import com.editdeck.gui.MenuHolder;
import com.editdeck.gui.MenuView;
import com.editdeck.plugin.EditDeckPlugin;
import com.editdeck.util.MessageUtil;
import com.editdeck.util.SchedulerUtil;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Module 3: Edit History / Undo Inspector GUI.
 */
public class HistoryMenu implements MenuView {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss")
            .withZone(ZoneId.systemDefault());

    private final EditDeckPlugin plugin;
    private final Player player;
    private final Inventory inventory;
    private List<EditRecord> records = new ArrayList<>();

    public HistoryMenu(EditDeckPlugin plugin, Player player) {
        this.plugin = plugin;
        this.player = player;
        this.inventory = Bukkit.createInventory(new MenuHolder(this), 36,
                GuiTheme.title("Edit History"));
        render();
    }

    public void render() {
        inventory.clear();
        records = plugin.getEditHistoryManager().getHistory(player.getUniqueId());

        int limit = Math.min(27, records.size());
        for (int i = 0; i < limit; i++) {
            EditRecord rec = records.get(i);
            String time = TIME_FMT.format(Instant.ofEpochMilli(rec.timestampMillis()));
            List<String> lore = new ArrayList<>();
            lore.add("&7Time: &f" + time);
            lore.add("&7World: &f" + rec.worldName());
            lore.add("&7Bounds: &f" + rec.boundsText());
            lore.add("&7Approx. Blocks: &b" + (rec.approximateBlocks() > 0
                    ? String.format("%,d", rec.approximateBlocks())
                    : "N/A"));
            lore.add("");
            lore.add("&aLeft-Click: &7Step Undo (WorldEdit)");
            lore.add("&eRight-Click: &7Teleport to edit location");

            inventory.setItem(i, MessageUtil.createItem(
                    Material.CLOCK,
                    "&d#" + (i + 1) + " &f" + rec.actionSummary(),
                    lore
            ));
        }

        ItemStack filler = GuiTheme.borderPane();
        for (int i = 27; i < 36; i++) {
            inventory.setItem(i, filler);
        }

        inventory.setItem(27, GuiTheme.backItem("Hub"));
        inventory.setItem(31, GuiTheme.closeItem());

        inventory.setItem(30, MessageUtil.createItem(Material.RED_CONCRETE, "&c&lStep Undo",
                List.of("&7Triggers WorldEdit &f//undo&7.")));

        inventory.setItem(32, MessageUtil.createItem(Material.LIME_CONCRETE, "&a&lStep Redo",
                List.of("&7Triggers WorldEdit &f//redo&7.")));

        inventory.setItem(35, MessageUtil.createItem(Material.BARRIER, "&c&lClear History List",
                List.of("&7Clears EditDeck's inspector list.")));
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

        if (slot == 27) {
            clicker.openInventory(new HubMenu(plugin, clicker).getInventory());
            return;
        }
        if (slot == 31) {
            clicker.closeInventory();
            return;
        }
        if (slot == 30) {
            boolean ok = plugin.getWorldEditHook().undo(clicker);
            MessageUtil.send(clicker, prefix, ok ? "&aUndid last WorldEdit operation." : "&cNothing left to undo.");
            return;
        }
        if (slot == 32) {
            boolean ok = plugin.getWorldEditHook().redo(clicker);
            MessageUtil.send(clicker, prefix, ok ? "&aRedid last WorldEdit operation." : "&cNothing left to redo.");
            return;
        }
        if (slot == 35) {
            plugin.getEditHistoryManager().clearHistory(clicker.getUniqueId());
            MessageUtil.send(clicker, prefix, "&eCleared edit history inspector list.");
            render();
            return;
        }

        if (slot >= 0 && slot < records.size()) {
            EditRecord rec = records.get(slot);
            if (event.isRightClick()) {
                World world = Bukkit.getWorld(rec.worldName());
                if (world == null) {
                    MessageUtil.send(clicker, prefix, "&cWorld &f" + rec.worldName() + " &cis not loaded.");
                    return;
                }
                Location target = new Location(world, rec.centerX(), rec.centerY(), rec.centerZ());
                if (SchedulerUtil.isFolia()) {
                    clicker.teleportAsync(target);
                } else {
                    clicker.teleport(target);
                }
                MessageUtil.send(clicker, prefix, "&aTeleported to edit &f" + rec.actionSummary() + "&a.");
                clicker.closeInventory();
            } else {
                boolean ok = plugin.getWorldEditHook().undo(clicker);
                MessageUtil.send(clicker, prefix, ok ? "&aUndid last WorldEdit operation." : "&cNothing left to undo.");
            }
        }
    }
}
