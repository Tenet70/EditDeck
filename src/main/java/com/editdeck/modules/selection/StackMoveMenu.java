package com.editdeck.modules.selection;

import com.editdeck.gui.HubMenu;
import com.editdeck.gui.MenuHolder;
import com.editdeck.gui.MenuView;
import com.editdeck.plugin.EditDeckPlugin;
import com.editdeck.util.MessageUtil;
import com.sk89q.worldedit.regions.Region;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Stack & Move sub-GUI (//stack & //move).
 */
public class StackMoveMenu implements MenuView {

    private static final String[] DIRECTIONS = {"Facing", "North", "South", "East", "West", "Up", "Down"};
    private static final Map<UUID, State> STATES = new ConcurrentHashMap<>();

    private final EditDeckPlugin plugin;
    private final Player player;
    private final Inventory inventory;

    public StackMoveMenu(EditDeckPlugin plugin, Player player) {
        this.plugin = plugin;
        this.player = player;
        this.inventory = Bukkit.createInventory(new MenuHolder(this), 36,
                MessageUtil.color("&8&lEditDeck &7— &6Stack & Move"));
        render();
    }

    private State state() {
        return STATES.computeIfAbsent(player.getUniqueId(), k -> new State());
    }

    public void render() {
        ItemStack filler = MessageUtil.createItem(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < 36; i++) {
            inventory.setItem(i, filler);
        }

        State st = state();
        int max = plugin.getConfigManager().getMaxStackDistance();
        st.count = Math.max(1, Math.min(max, st.count));
        String dir = DIRECTIONS[st.dirIndex % DIRECTIONS.length];

        // Repeat / distance controls
        inventory.setItem(10, MessageUtil.createItem(Material.RED_TERRACOTTA, "&c&l-5",
                List.of("&7Decrease count/distance by 5.", "&7Current: &f" + st.count + " &7(max &f" + max + "&7)")));
        inventory.setItem(11, MessageUtil.createItem(Material.ORANGE_TERRACOTTA, "&e&l-1",
                List.of("&7Decrease count/distance by 1.", "&7Current: &f" + st.count + " &7(max &f" + max + "&7)")));
        inventory.setItem(13, MessageUtil.createItem(Material.REPEATER, "&b&lCount / Distance: &f" + st.count,
                List.of("&7Repeat count for &f//stack", "&7or distance for &f//move&7.", "&7Max limit: &f" + max)));
        inventory.setItem(15, MessageUtil.createItem(Material.LIME_TERRACOTTA, "&a&l+1",
                List.of("&7Increase count/distance by 1.", "&7Current: &f" + st.count + " &7(max &f" + max + "&7)")));
        inventory.setItem(16, MessageUtil.createItem(Material.GREEN_TERRACOTTA, "&2&l+5",
                List.of("&7Increase count/distance by 5.", "&7Current: &f" + st.count + " &7(max &f" + max + "&7)")));

        // Direction selector
        inventory.setItem(20, MessageUtil.createItem(Material.COMPASS, "&e&lDirection: &f" + dir,
                List.of(
                        "&7Cycles through: Facing, North,",
                        "&7South, East, West, Up, Down.",
                        "",
                        "&eLeft-Click: &7Next direction",
                        "&eRight-Click: &7Previous direction"
                )));

        // Ignore air (-a) toggle
        inventory.setItem(22, MessageUtil.createItem(
                st.ignoreAir ? Material.LIME_DYE : Material.GRAY_DYE,
                "&b&lIgnore Air (-a): " + (st.ignoreAir ? "&aON" : "&cOFF"),
                List.of(
                        "&7When ON, air blocks are skipped",
                        "&7when stacking or moving.",
                        "",
                        "&eClick to toggle"
                )));

        // Execute buttons
        inventory.setItem(24, MessageUtil.createItem(Material.PISTON, "&a&lExecute Stack (//stack)",
                List.of(
                        "&7Stacks your selection &f" + st.count + "x &7" + dir + ".",
                        "&7Flags: &f" + (st.ignoreAir ? "-a" : "none"),
                        "",
                        "&eClick to run //stack"
                )));

        inventory.setItem(25, MessageUtil.createItem(Material.STICKY_PISTON, "&6&lExecute Move (//move)",
                List.of(
                        "&7Moves your selection &f" + st.count + " &7blocks " + dir + ".",
                        "&7Flags: &f" + (st.ignoreAir ? "-a" : "none"),
                        "",
                        "&eClick to run //move"
                )));

        // Back buttons
        inventory.setItem(27, MessageUtil.createItem(Material.ARROW, "&e&lBack to Selection Controls"));
        inventory.setItem(31, MessageUtil.createItem(Material.NETHER_STAR, "&b&lBack to Hub"));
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

        State st = state();
        int max = plugin.getConfigManager().getMaxStackDistance();
        String dir = DIRECTIONS[st.dirIndex % DIRECTIONS.length];

        switch (event.getSlot()) {
            case 10 -> { st.count = Math.max(1, st.count - 5); render(); }
            case 11 -> { st.count = Math.max(1, st.count - 1); render(); }
            case 15 -> { st.count = Math.min(max, st.count + 1); render(); }
            case 16 -> { st.count = Math.min(max, st.count + 5); render(); }
            case 20 -> {
                if (event.isRightClick()) {
                    st.dirIndex = (st.dirIndex - 1 + DIRECTIONS.length) % DIRECTIONS.length;
                } else {
                    st.dirIndex = (st.dirIndex + 1) % DIRECTIONS.length;
                }
                render();
            }
            case 22 -> { st.ignoreAir = !st.ignoreAir; render(); }
            case 24 -> executeStack(clicker, st, dir);
            case 25 -> executeMove(clicker, st, dir);
            case 27 -> clicker.openInventory(new SelectionControlsMenu(plugin, clicker).getInventory());
            case 31 -> clicker.openInventory(new HubMenu(plugin, clicker).getInventory());
            default -> {
            }
        }
    }

    private void executeStack(Player clicker, State st, String dir) {
        String prefix = plugin.getConfigManager().getPrefix();
        Optional<Region> regionOpt = plugin.getWorldEditHook().getSelection(clicker);
        if (regionOpt.isEmpty()) {
            MessageUtil.send(clicker, prefix, "&cMake a WorldEdit selection first.");
            return;
        }
        Region region = regionOpt.get();
        if (!plugin.getHookManager().checkRegionAccess(clicker, region)) {
            return;
        }
        if (plugin.getSurvivalBuildService().isActiveFor(clicker)) {
            // Require vault economy cost equivalent to stacked volume if enabled
            var req = plugin.getSurvivalBuildService().estimatePatternBlocks("stone", region.getVolume() * st.count);
            if (!plugin.getSurvivalBuildService().checkAndCharge(clicker, req)) {
                return;
            }
        }
        try {
            var snaps = plugin.getHookManager().captureSnapshotsIfLogging(clicker, region);
            int affected = plugin.getWorldEditHook().stackRegion(clicker, st.count, dir, st.ignoreAir);
            plugin.getHookManager().logSnapshotDiffs(clicker, snaps);
            String label = "//stack " + st.count + " " + dir.toLowerCase() + (st.ignoreAir ? " -a" : "");
            plugin.getEditHistoryManager().recordManualEdit(clicker, label, affected);
            MessageUtil.send(clicker, prefix, "&aExecuted &f" + label + " &a(&f" + String.format("%,d", affected) + " &ablocks).");
            clicker.closeInventory();
        } catch (Exception e) {
            MessageUtil.send(clicker, prefix, "&cStack failed: &f" + e.getMessage());
        }
    }

    private void executeMove(Player clicker, State st, String dir) {
        String prefix = plugin.getConfigManager().getPrefix();
        Optional<Region> regionOpt = plugin.getWorldEditHook().getSelection(clicker);
        if (regionOpt.isEmpty()) {
            MessageUtil.send(clicker, prefix, "&cMake a WorldEdit selection first.");
            return;
        }
        Region region = regionOpt.get();
        if (!plugin.getHookManager().checkRegionAccess(clicker, region)) {
            return;
        }
        try {
            var snaps = plugin.getHookManager().captureSnapshotsIfLogging(clicker, region);
            int affected = plugin.getWorldEditHook().moveRegion(clicker, st.count, dir, st.ignoreAir);
            plugin.getHookManager().logSnapshotDiffs(clicker, snaps);
            String label = "//move " + st.count + " " + dir.toLowerCase() + (st.ignoreAir ? " -a" : "");
            plugin.getEditHistoryManager().recordManualEdit(clicker, label, affected);
            MessageUtil.send(clicker, prefix, "&aExecuted &f" + label + " &a(&f" + String.format("%,d", affected) + " &ablocks).");
            clicker.closeInventory();
        } catch (Exception e) {
            MessageUtil.send(clicker, prefix, "&cMove failed: &f" + e.getMessage());
        }
    }

    private static class State {
        int count = 1;
        int dirIndex = 0;
        boolean ignoreAir = false;
    }
}
