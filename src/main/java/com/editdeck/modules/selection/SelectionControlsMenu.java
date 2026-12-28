package com.editdeck.modules.selection;

import com.editdeck.gui.HubMenu;
import com.editdeck.gui.MenuHolder;
import com.editdeck.gui.MenuView;
import com.editdeck.plugin.EditDeckPlugin;
import com.editdeck.util.MessageUtil;
import com.editdeck.util.WorldEditHook;
import com.sk89q.worldedit.regions.Region;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.Optional;

/**
 * Selection Shape, Expand/Contract, Viewer & Bookmarks GUI (/ed sel).
 */
public class SelectionControlsMenu implements MenuView {

    private final EditDeckPlugin plugin;
    private final Player player;
    private final Inventory inventory;

    public SelectionControlsMenu(EditDeckPlugin plugin, Player player) {
        this.plugin = plugin;
        this.player = player;
        this.inventory = Bukkit.createInventory(new MenuHolder(this), 36,
                MessageUtil.color("&8&lEditDeck &7— &6Selection Controls"));
        render();
    }

    public void render() {
        ItemStack filler = MessageUtil.createItem(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < 36; i++) {
            inventory.setItem(i, filler);
        }

        Optional<Region> regionOpt = plugin.getWorldEditHook().getSelection(player);
        String bounds = regionOpt.map(WorldEditHook::formatBounds).orElse("No active selection");
        boolean viewerOn = plugin.getSelectionViewerTask().isSelectionViewerEnabled(player.getUniqueId());

        inventory.setItem(10, MessageUtil.createItem(Material.BEDROCK, "&a&lExpand Vert (//expand vert)",
                List.of("&7Expands selection from minY to maxY.", "&7Bounds: &f" + bounds)));
        inventory.setItem(11, MessageUtil.createItem(Material.PISTON, "&a&lExpand Facing +5",
                List.of("&7Expands selection 5 blocks", "&7in the direction you are looking.")));
        inventory.setItem(12, MessageUtil.createItem(Material.STICKY_PISTON, "&e&lContract Facing 5",
                List.of("&7Contracts selection 5 blocks", "&7in the direction you are looking.")));
        inventory.setItem(13, MessageUtil.createItem(Material.MINECART, "&b&lShift Facing 5",
                List.of("&7Shifts selection 5 blocks", "&7in the direction you are looking.")));

        inventory.setItem(15, MessageUtil.createItem(Material.GRASS_BLOCK, "&6&lMode: Cuboid",
                List.of("&7Switch selection mode to &f//sel cuboid")));
        inventory.setItem(16, MessageUtil.createItem(Material.SLIME_BALL, "&6&lMode: Sphere",
                List.of("&7Switch selection mode to &f//sel sphere")));
        inventory.setItem(24, MessageUtil.createItem(Material.BUCKET, "&6&lMode: Cylinder",
                List.of("&7Switch selection mode to &f//sel cyl")));
        inventory.setItem(25, MessageUtil.createItem(Material.MAP, "&6&lMode: Poly2D",
                List.of("&7Switch selection mode to &f//sel poly")));

        inventory.setItem(20, MessageUtil.createItem(
                viewerOn ? Material.ENDER_EYE : Material.ENDER_PEARL,
                "&b&lSelection Viewer: " + (viewerOn ? "&aON" : "&cOFF"),
                List.of("&7Highlights your selection with particles.", "&eClick to toggle")));

        inventory.setItem(22, MessageUtil.createItem(Material.FILLED_MAP, "&6&lSaved Regions / Bookmarks",
                List.of("&7Save & reload named selections", "&7in &fregions.yml&7.")));

        if (plugin.getHookManager().getWorldGuardHook() != null) {
            inventory.setItem(29, MessageUtil.createItem(Material.SHIELD, "&c&lCreate / Redefine WG Region",
                    List.of("&7Creates or redefines a WorldGuard", "&7region from your selection.", "&eClick to enter region ID")));
        }
        if (plugin.getHookManager().getPlotSquaredHook() != null) {
            inventory.setItem(30, MessageUtil.createItem(Material.GRASS_BLOCK, "&a&lSelect Current Plot",
                    List.of("&7Sets your WorldEdit selection", "&7to the PlotSquared plot you're in.", "&eClick to select")));
        }

        inventory.setItem(27, MessageUtil.createItem(Material.ARROW, "&e&lBack to Hub"));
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

        String prefix = plugin.getConfigManager().getPrefix();
        try {
            switch (event.getSlot()) {
                case 10 -> {
                    plugin.getWorldEditHook().expandSelectionVert(clicker);
                    MessageUtil.send(clicker, prefix, "&aExpanded selection vertically.");
                    render();
                }
                case 11 -> {
                    plugin.getWorldEditHook().expandSelection(clicker, 5, "facing");
                    MessageUtil.send(clicker, prefix, "&aExpanded selection +5 blocks.");
                    render();
                }
                case 12 -> {
                    plugin.getWorldEditHook().contractSelection(clicker, 5, "facing");
                    MessageUtil.send(clicker, prefix, "&eContracted selection 5 blocks.");
                    render();
                }
                case 13 -> {
                    plugin.getWorldEditHook().shiftSelection(clicker, 5, "facing");
                    MessageUtil.send(clicker, prefix, "&bShifted selection 5 blocks.");
                    render();
                }
                case 15 -> {
                    plugin.getWorldEditHook().setSelectionMode(clicker, "cuboid");
                    MessageUtil.send(clicker, prefix, "&aSelection mode set to &fCuboid&a.");
                }
                case 16 -> {
                    plugin.getWorldEditHook().setSelectionMode(clicker, "sphere");
                    MessageUtil.send(clicker, prefix, "&aSelection mode set to &fSphere&a.");
                }
                case 24 -> {
                    plugin.getWorldEditHook().setSelectionMode(clicker, "cyl");
                    MessageUtil.send(clicker, prefix, "&aSelection mode set to &fCylinder&a.");
                }
                case 25 -> {
                    plugin.getWorldEditHook().setSelectionMode(clicker, "poly");
                    MessageUtil.send(clicker, prefix, "&aSelection mode set to &fPoly2D&a.");
                }
                case 20 -> {
                    boolean on = plugin.getSelectionViewerTask().toggleSelectionViewer(clicker);
                    MessageUtil.send(clicker, prefix, on ? "&aSelection Viewer enabled." : "&eSelection Viewer disabled.");
                    render();
                }
                case 22 -> clicker.openInventory(new SavedRegionsMenu(plugin, clicker).getInventory());
                case 27 -> clicker.openInventory(new HubMenu(plugin, clicker).getInventory());
                case 29 -> {
                    var wg = plugin.getHookManager().getWorldGuardHook();
                    if (wg == null) return;
                    if (!clicker.hasPermission("worldguard.region.define") && !clicker.hasPermission("editdeck.admin")) {
                        MessageUtil.send(clicker, prefix, "&cYou lack permission &fworldguard.region.define &cor &feditdeck.admin&c.");
                        return;
                    }
                    Optional<Region> selOpt = plugin.getWorldEditHook().getSelection(clicker);
                    if (selOpt.isEmpty()) {
                        MessageUtil.send(clicker, prefix, "&cMake a WorldEdit selection first.");
                        return;
                    }
                    plugin.getChatInputListener().awaitInput(clicker,
                            "&bEnter the WorldGuard region ID to create/redefine:",
                            id -> {
                                String cleanId = id.trim().replaceAll("[^a-zA-Z0-9_-]", "");
                                if (cleanId.isEmpty()) {
                                    MessageUtil.send(clicker, prefix, "&cInvalid region ID.");
                                    return;
                                }
                                Optional<Region> latest = plugin.getWorldEditHook().getSelection(clicker);
                                if (latest.isEmpty()) {
                                    MessageUtil.send(clicker, prefix, "&cSelection lost.");
                                    return;
                                }
                                boolean ok = wg.defineOrRedefineRegion(clicker, cleanId, latest.get());
                                MessageUtil.send(clicker, prefix, ok
                                        ? "&aDefined/redefined WorldGuard region &f" + cleanId + "&a!"
                                        : "&cCould not access WorldGuard region manager for this world.");
                                clicker.openInventory(new SelectionControlsMenu(plugin, clicker).getInventory());
                            });
                }
                case 30 -> {
                    var ps = plugin.getHookManager().getPlotSquaredHook();
                    if (ps == null) return;
                    var boundsOpt = ps.getCurrentPlotBounds(clicker);
                    if (boundsOpt.isEmpty()) {
                        MessageUtil.send(clicker, prefix, "&cYou are not standing in a plot you own or are trusted on.");
                        return;
                    }
                    var b = boundsOpt.get();
                    plugin.getWorldEditHook().selectCuboid(clicker, clicker.getWorld(), b.min(), b.max());
                    MessageUtil.send(clicker, prefix, "&aSelected plot &f" + b.plotId() + "&a!");
                    render();
                }
                default -> {
                }
            }
        } catch (Exception e) {
            MessageUtil.send(clicker, prefix, "&cSelection action failed: &f" + e.getMessage());
        }
    }
}
