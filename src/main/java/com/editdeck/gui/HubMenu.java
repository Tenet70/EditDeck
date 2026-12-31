package com.editdeck.gui;

import com.editdeck.modules.biome.BiomePainterMenu;
import com.editdeck.modules.counter.BlockCounterMenu;
import com.editdeck.modules.clipboard.ClipboardMenu;
import com.editdeck.modules.generator.GeneratorMenu;
import com.editdeck.modules.generator.TerrainMenu;
import com.editdeck.modules.gradient.GradientMenu;
import com.editdeck.modules.history.HistoryMenu;
import com.editdeck.modules.palette.PaletteBuilderMenu;
import com.editdeck.modules.schematic.SchematicBrowserMenu;
import com.editdeck.modules.selection.SelectionControlsMenu;
import com.editdeck.modules.selection.StackMoveMenu;
import com.editdeck.plugin.ConfigManager;
import com.editdeck.plugin.EditDeckPlugin;
import com.editdeck.util.MessageUtil;
import com.editdeck.util.WorldEditHook;
import com.sk89q.worldedit.regions.Region;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Symmetrical 6-row (54-slot) EditDeck Hub GUI (/ed).
 */
public class HubMenu implements MenuView {

    private static final int[] PIN_SLOTS = {37, 38, 39, 40, 41, 42, 43};

    public record QuickActionMeta(Material material, String label, String description) {}

    public static QuickActionMeta metaFor(String actionId) {
        return switch (actionId) {
            case "undo" -> new QuickActionMeta(Material.ORANGE_DYE, "&e//undo", "Undo your last WorldEdit edit.");
            case "redo" -> new QuickActionMeta(Material.LIME_DYE, "&a//redo", "Redo your last undone edit.");
            case "expand_vert" -> new QuickActionMeta(Material.BEDROCK, "&a//expand vert", "Expand selection minY to maxY.");
            case "toggle_viewer" -> new QuickActionMeta(Material.ENDER_EYE, "&bToggle Viewer", "Toggle Selection Viewer particles.");
            case "palette_set" -> new QuickActionMeta(Material.PAINTING, "&bPalette //set", "Apply active palette via //set.");
            case "paste" -> new QuickActionMeta(Material.LIME_CONCRETE, "&a//paste", "Paste your clipboard at your location.");
            case "stack_move" -> new QuickActionMeta(Material.REPEATER, "&6Stack & Move", "Open the Stack & Move GUI.");
            case "terrain" -> new QuickActionMeta(Material.MOSS_BLOCK, "&2Terrain & Nature", "Open Smooth, Overlay, Naturalize & Flora.");
            case "hollow" -> new QuickActionMeta(Material.GLASS, "&b//hollow 1", "Hollow out active selection (thickness 1).");
            case "center" -> new QuickActionMeta(Material.BEACON, "&e//center", "Place center marker in selection.");
            default -> new QuickActionMeta(Material.STONE, actionId, "Quick action");
        };
    }

    private final EditDeckPlugin plugin;
    private final Player player;
    private final Inventory inventory;

    public HubMenu(EditDeckPlugin plugin, Player player) {
        this.plugin = plugin;
        this.player = player;
        this.inventory = Bukkit.createInventory(new MenuHolder(this), 54, GuiTheme.title("Hub"));
        render();
    }

    public void render() {
        GuiTheme.frameInventory(inventory);
        GuiTheme.fillRow(inventory, 3); // Divider bar (slots 27..35)

        ConfigManager cfg = plugin.getConfigManager();

        // Row 1 (slot 4): Status & Session Info
        renderStatusItem();

        // Row 2 (slots 11..15): Core Building (5 centered icons, zero duplicates)
        inventory.setItem(11, GuiTheme.item(Material.WOODEN_AXE, "&6&lSelection Controls",
                "BUILDER TOOL",
                List.of("&7Expand, contract, hollow, outline,", "&7center & saved region bookmarks."),
                "&e▸ Left-Click &7to open"));

        inventory.setItem(12, GuiTheme.item(
                cfg.isPaletteEnabled() ? Material.PAINTING : Material.BARRIER,
                "&b&lPalette & Gradient Builder",
                "BUILDER TOOL",
                List.of("&7Build weighted block mixes or", "&7directional & radial gradients.",
                        "&7Status: " + (cfg.isPaletteEnabled() ? "&aENABLED" : "&cDISABLED")),
                "&e▸ Left-Click &7for Palette Builder",
                "&e▸ Right-Click &7for Gradient Generator"));

        inventory.setItem(13, GuiTheme.item(Material.BRICKS, "&e&lQuick Generators",
                "BUILDER TOOL",
                List.of("&7Generate spheres, cylinders,", "&7pyramids, walls & cuboid faces."),
                "&e▸ Left-Click &7to open"));

        inventory.setItem(14, GuiTheme.item(Material.MOSS_BLOCK, "&2&lTerrain & Nature",
                "BUILDER TOOL",
                List.of("&7Smooth, Overlay, Naturalize,", "&7and Flora scattering tools."),
                "&e▸ Left-Click &7to open"));

        inventory.setItem(15, GuiTheme.item(Material.STICKY_PISTON, "&6&lStack & Move",
                "BUILDER TOOL",
                List.of("&7Repeat or shift selections with", "&7direction & ignore-air controls."),
                "&e▸ Left-Click &7to open"));

        // Row 3 (slots 20..24): Utilities & World (5 centered icons)
        inventory.setItem(20, GuiTheme.item(Material.ITEM_FRAME, "&b&lClipboard & Transform",
                "UTILITY",
                List.of("&7Copy, cut, rotate, flip, paste,", "&7origin anchor & live ghost preview."),
                "&e▸ Left-Click &7to open"));

        inventory.setItem(21, GuiTheme.item(
                cfg.isSchematicEnabled() ? Material.CHISELED_BOOKSHELF : Material.BARRIER,
                "&e&lSchematic Browser",
                "UTILITY",
                List.of("&7Browse, tag, search & preview", "&7schematics (&f" + plugin.getSchematicService().getCachedCount() + " &7cached)."),
                "&e▸ Left-Click &7to open"));

        inventory.setItem(22, GuiTheme.item(Material.FILLED_MAP, "&2&lBiome Painter",
                "UTILITY",
                List.of("&7Browse and paint biomes across", "&7your active WorldEdit selection."),
                "&e▸ Left-Click &7to open"));

        inventory.setItem(23, GuiTheme.item(
                cfg.isCounterEnabled() ? Material.COMPASS : Material.BARRIER,
                "&a&lBlock Counter",
                "UTILITY",
                List.of("&7Count blocks, stacks, shulkers", "&7and estimated Vault build cost."),
                "&e▸ Left-Click &7to scan selection"));

        inventory.setItem(24, GuiTheme.item(
                cfg.isHistoryEnabled() ? Material.CLOCK : Material.BARRIER,
                "&d&lHistory Inspector",
                "UTILITY",
                List.of("&7Step undo/redo & teleport to", "&7recent edits (&f" + plugin.getEditHistoryManager().getHistory(player.getUniqueId()).size() + " &7recorded)."),
                "&e▸ Left-Click &7to open"));

        // Row 4 (slot 31): Divider bar label
        inventory.setItem(31, MessageUtil.createItem(Material.BLACK_STAINED_GLASS_PANE,
                "&7▼ &fPinned Quick-Actions &7▼"));

        // Row 5 (slots 37..43): Pinned Quick-Actions Dock
        renderPinnedRow();

        // Row 6 (Footer): Settings/Viewer (45), Close (49), Help & Reload (53)
        boolean viewerOn = plugin.getSelectionViewerTask().isSelectionViewerEnabled(player.getUniqueId());
        inventory.setItem(45, GuiTheme.item(Material.SPYGLASS,
                "&b&lViewer & Settings",
                "SETTINGS",
                List.of("&7Selection Viewer: " + (viewerOn ? "&aENABLED" : "&cDISABLED"),
                        "&7Customize your pinned quick-actions."),
                "&e▸ Left-Click &7to toggle Selection Viewer",
                "&e▸ Right-Click &7to customize Pins"));

        inventory.setItem(49, GuiTheme.closeItem());

        boolean isAdmin = player.hasPermission("editdeck.admin");
        List<String> helpDesc = new ArrayList<>();
        helpDesc.add("&7Version: &fv" + plugin.getPluginMeta().getVersion());
        String url = cfg.getWebsiteUrl();
        if (url != null && !url.isBlank()) {
            helpDesc.add("&7Website: &b" + url);
        }
        inventory.setItem(53, GuiTheme.item(Material.WRITABLE_BOOK, "&3&lHelp & Reload",
                "INFO",
                helpDesc,
                "&e▸ Left-Click &7for links & commands",
                isAdmin ? "&e▸ Right-Click &7to reload config" : ""));
    }

    private void renderStatusItem() {
        Optional<Region> regionOpt = plugin.getWorldEditHook().getSelection(player);
        String activePalette = plugin.getPaletteManager().buildPatternString(player.getUniqueId());
        boolean fawe = plugin.getWorldEditHook().isFawePresent();
        boolean fast = fawe && plugin.getWorldEditHook().isFastMode(player);

        List<String> desc = new ArrayList<>();
        if (regionOpt.isPresent()) {
            Region r = regionOpt.get();
            desc.add("&7Selection: &f" + r.getWidth() + " x " + r.getHeight() + " x " + r.getLength()
                    + " &7(&b" + String.format("%,d", r.getVolume()) + " blk&7)");
        } else {
            desc.add("&7Selection: &cNone &7(use &f//wand&7)");
        }
        desc.add("&7Palette: " + (activePalette.isEmpty() ? "&7Empty" : "&b" + activePalette));
        desc.add("&7Provider: " + (fawe ? "&dFastAsyncWorldEdit" : "&aWorldEdit"));
        if (fawe) {
            desc.add("&7FAWE //fast: " + (fast ? "&aENABLED" : "&cDISABLED"));
        }

        inventory.setItem(4, GuiTheme.item(
                fawe ? Material.AMETHYST_SHARD : Material.NETHER_STAR,
                "&3&lSession Status",
                "OVERVIEW",
                desc,
                fawe ? "&e▸ Right-Click &7to toggle //fast mode" : "&7Live session summary"
        ));
    }

    private void renderPinnedRow() {
        List<String> pins = plugin.getPlayerDataManager().getPinnedActions(player.getUniqueId());
        for (int i = 0; i < PIN_SLOTS.length; i++) {
            int slot = PIN_SLOTS[i];
            if (i < pins.size()) {
                String actionId = pins.get(i);
                QuickActionMeta meta = metaFor(actionId);
                inventory.setItem(slot, GuiTheme.item(
                        meta.material(),
                        meta.label(),
                        "QUICK ACTION",
                        List.of("&7" + meta.description()),
                        "&e▸ Left-Click &7to execute",
                        "&c▸ Shift-Right-Click &7to unpin"
                ));
            } else {
                inventory.setItem(slot, GuiTheme.emptySlotPane(
                        "&7+ Empty Pin Slot",
                        "QUICK ACTION",
                        List.of("&7Pin a frequent action here for", "&7one-click access from the Hub."),
                        "&e▸ Left-Click &7to choose a pin"
                ));
            }
        }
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

        ConfigManager cfg = plugin.getConfigManager();
        String prefix = cfg.getPrefix();
        int slot = event.getSlot();

        // Pinned Quick-Actions dock (slots 37..43)
        if (slot >= 37 && slot <= 43) {
            int idx = slot - 37;
            List<String> pins = plugin.getPlayerDataManager().getPinnedActions(clicker.getUniqueId());
            if (idx < pins.size()) {
                String actionId = pins.get(idx);
                if (event.isShiftClick() && event.isRightClick()) {
                    plugin.getPlayerDataManager().unpin(clicker.getUniqueId(), actionId);
                    MessageUtil.send(clicker, prefix, "&eUnpinned &f" + actionId + "&e.");
                    render();
                } else {
                    executePinnedAction(clicker, actionId);
                }
            } else {
                clicker.openInventory(new PinSelectorMenu(plugin, clicker).getInventory());
            }
            return;
        }

        switch (slot) {
            case 4 -> {
                if (event.isRightClick() && plugin.getWorldEditHook().isFawePresent()) {
                    boolean next = plugin.getWorldEditHook().toggleFastMode(clicker);
                    MessageUtil.send(clicker, prefix, next
                            ? "&aFAWE fast mode enabled (&f//fast&a)."
                            : "&eFAWE fast mode disabled.");
                    renderStatusItem();
                }
            }
            case 11 -> {
                if (!clicker.hasPermission("editdeck.sel")) {
                    MessageUtil.send(clicker, prefix, "&cYou lack permission &feditdeck.sel&c.");
                    return;
                }
                clicker.openInventory(new SelectionControlsMenu(plugin, clicker).getInventory());
            }
            case 12 -> {
                if (event.isRightClick()) {
                    if (!clicker.hasPermission("editdeck.gradient")) {
                        MessageUtil.send(clicker, prefix, "&cYou lack permission &feditdeck.gradient&c.");
                        return;
                    }
                    clicker.openInventory(new GradientMenu(plugin, clicker).getInventory());
                } else {
                    if (!cfg.isPaletteEnabled()) {
                        MessageUtil.send(clicker, prefix, "&cPattern & Palette Builder is disabled in config.");
                        return;
                    }
                    if (!clicker.hasPermission("editdeck.palette")) {
                        MessageUtil.send(clicker, prefix, "&cYou lack permission &feditdeck.palette&c.");
                        return;
                    }
                    clicker.openInventory(new PaletteBuilderMenu(plugin, clicker).getInventory());
                }
            }
            case 13 -> {
                if (!clicker.hasPermission("editdeck.gen")) {
                    MessageUtil.send(clicker, prefix, "&cYou lack permission &feditdeck.gen&c.");
                    return;
                }
                clicker.openInventory(new GeneratorMenu(plugin, clicker).getInventory());
            }
            case 14 -> {
                if (!clicker.hasPermission("editdeck.gen")) {
                    MessageUtil.send(clicker, prefix, "&cYou lack permission &feditdeck.gen&c.");
                    return;
                }
                clicker.openInventory(new TerrainMenu(plugin, clicker).getInventory());
            }
            case 15 -> {
                if (!clicker.hasPermission("editdeck.stack") && !clicker.hasPermission("editdeck.sel")) {
                    MessageUtil.send(clicker, prefix, "&cYou lack permission &feditdeck.stack&c.");
                    return;
                }
                clicker.openInventory(new StackMoveMenu(plugin, clicker).getInventory());
            }
            case 20 -> {
                if (!clicker.hasPermission("editdeck.clip")) {
                    MessageUtil.send(clicker, prefix, "&cYou lack permission &feditdeck.clip&c.");
                    return;
                }
                clicker.openInventory(new ClipboardMenu(plugin, clicker).getInventory());
            }
            case 21 -> {
                if (!cfg.isSchematicEnabled()) {
                    MessageUtil.send(clicker, prefix, "&cSchematic Browser is disabled in config.");
                    return;
                }
                if (!clicker.hasPermission("editdeck.schem")) {
                    MessageUtil.send(clicker, prefix, "&cYou lack permission &feditdeck.schem&c.");
                    return;
                }
                clicker.openInventory(new SchematicBrowserMenu(plugin, clicker, 0).getInventory());
            }
            case 22 -> {
                if (!clicker.hasPermission("editdeck.biome")) {
                    MessageUtil.send(clicker, prefix, "&cYou lack permission &feditdeck.biome&c.");
                    return;
                }
                clicker.openInventory(new BiomePainterMenu(plugin, clicker, 0, "").getInventory());
            }
            case 23 -> {
                if (!cfg.isCounterEnabled()) {
                    MessageUtil.send(clicker, prefix, "&cSelection Block Counter is disabled in config.");
                    return;
                }
                if (!clicker.hasPermission("editdeck.count")) {
                    MessageUtil.send(clicker, prefix, "&cYou lack permission &feditdeck.count&c.");
                    return;
                }
                BlockCounterMenu.openAsync(plugin, clicker);
            }
            case 24 -> {
                if (!cfg.isHistoryEnabled()) {
                    MessageUtil.send(clicker, prefix, "&cEdit History Inspector is disabled in config.");
                    return;
                }
                if (!clicker.hasPermission("editdeck.history")) {
                    MessageUtil.send(clicker, prefix, "&cYou lack permission &feditdeck.history&c.");
                    return;
                }
                clicker.openInventory(new HistoryMenu(plugin, clicker).getInventory());
            }
            case 45 -> {
                if (event.isRightClick()) {
                    clicker.openInventory(new PinSelectorMenu(plugin, clicker).getInventory());
                } else {
                    boolean enabled = plugin.getSelectionViewerTask().toggleSelectionViewer(clicker);
                    MessageUtil.send(clicker, prefix, enabled
                            ? "&aSelection Viewer enabled!"
                            : "&eSelection Viewer disabled.");
                    render();
                }
            }
            case 49 -> clicker.closeInventory();
            case 53 -> {
                if (event.isRightClick() && clicker.hasPermission("editdeck.admin")) {
                    plugin.reload();
                    MessageUtil.send(clicker, prefix, "&aReloaded EditDeck configuration, palettes & players.");
                    render();
                } else {
                    String url = cfg.getWebsiteUrl();
                    MessageUtil.send(clicker, prefix, "&bCommands: &f/ed [palette|gradient|mask|schem|preview|brush|clip|biome|sel|stack|gen|terrain|count|history|reload]");
                    if (url != null && !url.isBlank()) {
                        Component msg = MessageUtil.color(prefix + "&7Website: &b&n" + url)
                                .clickEvent(ClickEvent.openUrl(url))
                                .hoverEvent(HoverEvent.showText(MessageUtil.color("&bClick to open &f" + url)));
                        clicker.sendMessage(msg);
                    }
                    clicker.closeInventory();
                }
            }
            default -> {
            }
        }
    }

    private void executePinnedAction(Player clicker, String actionId) {
        String prefix = plugin.getConfigManager().getPrefix();
        try {
            switch (actionId) {
                case "undo" -> {
                    boolean ok = plugin.getWorldEditHook().undo(clicker);
                    MessageUtil.send(clicker, prefix, ok ? "&aUndid last WorldEdit edit." : "&eNothing to undo.");
                    renderStatusItem();
                }
                case "redo" -> {
                    boolean ok = plugin.getWorldEditHook().redo(clicker);
                    MessageUtil.send(clicker, prefix, ok ? "&aRedid WorldEdit edit." : "&eNothing to redo.");
                    renderStatusItem();
                }
                case "expand_vert" -> {
                    plugin.getWorldEditHook().expandSelectionVert(clicker);
                    MessageUtil.send(clicker, prefix, "&aExpanded selection vertically.");
                    renderStatusItem();
                }
                case "toggle_viewer" -> {
                    boolean on = plugin.getSelectionViewerTask().toggleSelectionViewer(clicker);
                    MessageUtil.send(clicker, prefix, on ? "&aSelection Viewer enabled." : "&eSelection Viewer disabled.");
                    render();
                }
                case "palette_set" -> {
                    String pattern = plugin.getPaletteManager().buildPatternString(clicker.getUniqueId());
                    if (pattern.isEmpty()) {
                        MessageUtil.send(clicker, prefix, "&cYour active palette is empty. Open Palette Builder first.");
                        return;
                    }
                    Optional<Region> regionOpt = plugin.getWorldEditHook().getSelection(clicker);
                    if (regionOpt.isPresent()) {
                        if (!plugin.getHookManager().checkRegionAccess(clicker, regionOpt.get())) return;
                        if (plugin.getSurvivalBuildService().isActiveFor(clicker)) {
                            var req = plugin.getSurvivalBuildService().estimatePatternBlocks(pattern, regionOpt.get().getVolume());
                            if (!plugin.getSurvivalBuildService().checkAndCharge(clicker, req)) return;
                        }
                    }
                    var snaps = regionOpt.map(r -> plugin.getHookManager().captureSnapshotsIfLogging(clicker, r))
                            .orElse(List.of());
                    int affected = plugin.getWorldEditHook().applySetPattern(clicker, pattern);
                    plugin.getHookManager().logSnapshotDiffs(clicker, snaps);
                    plugin.getEditHistoryManager().recordManualEdit(clicker, "//set " + pattern, affected);
                    MessageUtil.send(clicker, prefix, "&aApplied &f//set " + pattern + " &a(&f" + String.format("%,d", affected) + " &ablocks).");
                    clicker.closeInventory();
                }
                case "paste" -> {
                    var dims = plugin.getWorldEditHook().getClipboardDimensions(clicker);
                    if (dims.isPresent()) {
                        double maxR = Math.max(dims.get().x(), dims.get().z());
                        if (!plugin.getHookManager().checkCenterAndRadiusAccess(clicker, maxR)) return;
                    }
                    if (plugin.getSurvivalBuildService().isActiveFor(clicker)) {
                        var req = plugin.getSurvivalBuildService().countClipboardBlocks(clicker, false);
                        if (!plugin.getSurvivalBuildService().checkAndCharge(clicker, req)) return;
                    }
                    plugin.getWorldEditHook().pasteClipboard(clicker, false, false);
                    plugin.getEditHistoryManager().recordManualEdit(clicker, "//paste", 0);
                    MessageUtil.send(clicker, prefix, "&aPasted clipboard at your location.");
                    clicker.closeInventory();
                }
                case "stack_move" -> {
                    if (!clicker.hasPermission("editdeck.stack") && !clicker.hasPermission("editdeck.sel")) {
                        MessageUtil.send(clicker, prefix, "&cYou lack permission &feditdeck.stack&c.");
                        return;
                    }
                    clicker.openInventory(new StackMoveMenu(plugin, clicker).getInventory());
                }
                case "terrain" -> {
                    if (!clicker.hasPermission("editdeck.gen")) {
                        MessageUtil.send(clicker, prefix, "&cYou lack permission &feditdeck.gen&c.");
                        return;
                    }
                    clicker.openInventory(new TerrainMenu(plugin, clicker).getInventory());
                }
                case "hollow" -> {
                    Optional<Region> regionOpt = plugin.getWorldEditHook().getSelection(clicker);
                    if (regionOpt.isEmpty()) {
                        MessageUtil.send(clicker, prefix, "&cMake a WorldEdit selection first.");
                        return;
                    }
                    if (!plugin.getHookManager().checkRegionAccess(clicker, regionOpt.get())) return;
                    var snaps = plugin.getHookManager().captureSnapshotsIfLogging(clicker, regionOpt.get());
                    int affected = plugin.getWorldEditHook().hollowSelection(clicker, 1);
                    plugin.getHookManager().logSnapshotDiffs(clicker, snaps);
                    plugin.getEditHistoryManager().recordManualEdit(clicker, "//hollow 1", affected);
                    MessageUtil.send(clicker, prefix, "&aHollowed selection (&f" + String.format("%,d", affected) + " &ablocks).");
                    clicker.closeInventory();
                }
                case "center" -> {
                    Optional<Region> regionOpt = plugin.getWorldEditHook().getSelection(clicker);
                    if (regionOpt.isEmpty()) {
                        MessageUtil.send(clicker, prefix, "&cMake a WorldEdit selection first.");
                        return;
                    }
                    if (!plugin.getHookManager().checkRegionAccess(clicker, regionOpt.get())) return;
                    String centerPat = plugin.getPaletteManager().getActivePalette(clicker.getUniqueId()).values().stream()
                            .findFirst().map(e -> e.getMaterial().name().toLowerCase()).orElse("glowstone");
                    var snaps = plugin.getHookManager().captureSnapshotsIfLogging(clicker, regionOpt.get());
                    var pt = plugin.getWorldEditHook().centerSelection(clicker, centerPat);
                    plugin.getHookManager().logSnapshotDiffs(clicker, snaps);
                    plugin.getEditHistoryManager().recordManualEdit(clicker, "//center " + centerPat, 1);
                    MessageUtil.send(clicker, prefix, "&aPlaced &f" + centerPat + " &aat center (&f"
                            + pt.x() + ", " + pt.y() + ", " + pt.z() + "&a).");
                    clicker.closeInventory();
                }
                default -> {
                }
            }
        } catch (Exception e) {
            MessageUtil.send(clicker, prefix, "&cQuick action failed: &f" + e.getMessage());
        }
    }
}
