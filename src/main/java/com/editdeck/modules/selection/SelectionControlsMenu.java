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
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Selection Shape, Expand/Contract, Hollow/Outline/Center, Stack & Move, Viewer & Bookmarks GUI (/ed sel).
 */
public class SelectionControlsMenu implements MenuView {

    private static final Map<UUID, Integer> HOLLOW_THICKNESS = new ConcurrentHashMap<>();

    private final EditDeckPlugin plugin;
    private final Player player;
    private final Inventory inventory;

    public SelectionControlsMenu(EditDeckPlugin plugin, Player player) {
        this.plugin = plugin;
        this.player = player;
        this.inventory = Bukkit.createInventory(new MenuHolder(this), 45,
                MessageUtil.color("&8&lEditDeck &7— &6Selection Controls"));
        render();
    }

    public void render() {
        ItemStack filler = MessageUtil.createItem(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < 45; i++) {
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

        int thickness = HOLLOW_THICKNESS.getOrDefault(player.getUniqueId(), 1);
        String activePalette = plugin.getPaletteManager().buildPatternString(player.getUniqueId());
        String outlinePat = activePalette.isEmpty() ? "stone" : activePalette;
        String centerPat = plugin.getPaletteManager().getActivePalette(player.getUniqueId()).values().stream()
                .findFirst().map(e -> e.getMaterial().name().toLowerCase()).orElse("glowstone");

        // Row 4: Selection utilities (Hollow, Outline, Center, Stack & Move)
        inventory.setItem(29, MessageUtil.createItem(Material.GLASS, "&b&lHollow (//hollow) &7[" + thickness + "]",
                List.of(
                        "&7Hollows out your selection leaving",
                        "&7a shell of thickness &f" + thickness + "&7.",
                        "",
                        "&aLeft-Click: &7Execute //hollow " + thickness,
                        "&eRight-Click: &7Cycle thickness (1/2/3)"
                )));

        inventory.setItem(30, MessageUtil.createItem(Material.IRON_BARS, "&6&lOutline (//outline)",
                List.of(
                        "&7Outlines non-air blocks (or cuboid",
                        "&7faces) with your active palette.",
                        "&7Pattern: &b" + outlinePat,
                        "",
                        "&eClick to execute //outline"
                )));

        inventory.setItem(31, MessageUtil.createItem(Material.BEACON, "&e&lCenter (//center)",
                List.of(
                        "&7Places a block at the exact",
                        "&7midpoint of your selection.",
                        "&7Block: &b" + centerPat,
                        "",
                        "&eClick to execute //center"
                )));

        inventory.setItem(32, MessageUtil.createItem(Material.REPEATER, "&a&lStack & Move",
                List.of(
                        "&7Open the Stack & Move GUI",
                        "&7for &f//stack &7and &f//move&7.",
                        "",
                        "&eClick to open"
                )));

        if (plugin.getHookManager().getWorldGuardHook() != null) {
            inventory.setItem(38, MessageUtil.createItem(Material.SHIELD, "&c&lCreate / Redefine WG Region",
                    List.of("&7Creates or redefines a WorldGuard", "&7region from your selection.", "&eClick to enter region ID")));
        }
        if (plugin.getHookManager().getPlotSquaredHook() != null) {
            inventory.setItem(39, MessageUtil.createItem(Material.GRASS_BLOCK, "&a&lSelect Current Plot",
                    List.of("&7Sets your WorldEdit selection", "&7to the PlotSquared plot you're in.", "&eClick to select")));
        }

        inventory.setItem(36, MessageUtil.createItem(Material.ARROW, "&e&lBack to Hub"));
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
                case 29 -> {
                    int current = HOLLOW_THICKNESS.getOrDefault(clicker.getUniqueId(), 1);
                    if (event.isRightClick()) {
                        int next = (current % 3) + 1;
                        HOLLOW_THICKNESS.put(clicker.getUniqueId(), next);
                        render();
                        return;
                    }
                    Optional<Region> selOpt = plugin.getWorldEditHook().getSelection(clicker);
                    if (selOpt.isEmpty()) {
                        MessageUtil.send(clicker, prefix, "&cMake a WorldEdit selection first.");
                        return;
                    }
                    if (!plugin.getHookManager().checkRegionAccess(clicker, selOpt.get())) return;
                    var snaps = plugin.getHookManager().captureSnapshotsIfLogging(clicker, selOpt.get());
                    int affected = plugin.getWorldEditHook().hollowSelection(clicker, current);
                    plugin.getHookManager().logSnapshotDiffs(clicker, snaps);
                    plugin.getEditHistoryManager().recordManualEdit(clicker, "//hollow " + current, affected);
                    MessageUtil.send(clicker, prefix, "&aHollowed selection (thickness &f" + current + "&a, &f"
                            + String.format("%,d", affected) + " &ablocks).");
                    clicker.closeInventory();
                }
                case 30 -> {
                    Optional<Region> selOpt = plugin.getWorldEditHook().getSelection(clicker);
                    if (selOpt.isEmpty()) {
                        MessageUtil.send(clicker, prefix, "&cMake a WorldEdit selection first.");
                        return;
                    }
                    if (!plugin.getHookManager().checkRegionAccess(clicker, selOpt.get())) return;
                    String activePalette = plugin.getPaletteManager().buildPatternString(clicker.getUniqueId());
                    String outlinePat = activePalette.isEmpty() ? "stone" : activePalette;
                    if (plugin.getSurvivalBuildService().isActiveFor(clicker)) {
                        var req = plugin.getSurvivalBuildService().estimateShapeVolume(clicker, "faces", 1, 1, false);
                        var blocks = plugin.getSurvivalBuildService().estimatePatternBlocks(outlinePat, req);
                        if (!plugin.getSurvivalBuildService().checkAndCharge(clicker, blocks)) return;
                    }
                    var snaps = plugin.getHookManager().captureSnapshotsIfLogging(clicker, selOpt.get());
                    int affected = plugin.getWorldEditHook().outlineSelection(clicker, outlinePat);
                    plugin.getHookManager().logSnapshotDiffs(clicker, snaps);
                    plugin.getEditHistoryManager().recordManualEdit(clicker, "//outline " + outlinePat, affected);
                    MessageUtil.send(clicker, prefix, "&aOutlined selection with &f" + outlinePat + " &a(&f"
                            + String.format("%,d", affected) + " &ablocks).");
                    clicker.closeInventory();
                }
                case 31 -> {
                    Optional<Region> selOpt = plugin.getWorldEditHook().getSelection(clicker);
                    if (selOpt.isEmpty()) {
                        MessageUtil.send(clicker, prefix, "&cMake a WorldEdit selection first.");
                        return;
                    }
                    if (!plugin.getHookManager().checkRegionAccess(clicker, selOpt.get())) return;
                    String centerPat = plugin.getPaletteManager().getActivePalette(clicker.getUniqueId()).values().stream()
                            .findFirst().map(e -> e.getMaterial().name().toLowerCase()).orElse("glowstone");
                    if (plugin.getSurvivalBuildService().isActiveFor(clicker)) {
                        var blocks = plugin.getSurvivalBuildService().estimatePatternBlocks(centerPat, 1L);
                        if (!plugin.getSurvivalBuildService().checkAndCharge(clicker, blocks)) return;
                    }
                    var snaps = plugin.getHookManager().captureSnapshotsIfLogging(clicker, selOpt.get());
                    var pt = plugin.getWorldEditHook().centerSelection(clicker, centerPat);
                    plugin.getHookManager().logSnapshotDiffs(clicker, snaps);
                    plugin.getEditHistoryManager().recordManualEdit(clicker, "//center " + centerPat, 1);
                    MessageUtil.send(clicker, prefix, "&aPlaced &f" + centerPat + " &aat center (&f"
                            + pt.x() + ", " + pt.y() + ", " + pt.z() + "&a).");
                    clicker.closeInventory();
                }
                case 32 -> {
                    if (!clicker.hasPermission("editdeck.stack") && !clicker.hasPermission("editdeck.sel")) {
                        MessageUtil.send(clicker, prefix, "&cYou lack permission &feditdeck.stack&c.");
                        return;
                    }
                    clicker.openInventory(new StackMoveMenu(plugin, clicker).getInventory());
                }
                case 36 -> clicker.openInventory(new HubMenu(plugin, clicker).getInventory());
                case 38 -> {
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
                case 39 -> {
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
