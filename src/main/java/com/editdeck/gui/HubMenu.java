package com.editdeck.gui;

import com.editdeck.modules.biome.BiomePainterMenu;
import com.editdeck.modules.brush.BrushDesignerMenu;
import com.editdeck.modules.clipboard.ClipboardMenu;
import com.editdeck.modules.counter.BlockCounterMenu;
import com.editdeck.modules.generator.GeneratorMenu;
import com.editdeck.modules.generator.TerrainMenu;
import com.editdeck.modules.gradient.GradientMenu;
import com.editdeck.modules.history.HistoryMenu;
import com.editdeck.modules.mask.MaskBuilderMenu;
import com.editdeck.modules.palette.PaletteBuilderMenu;
import com.editdeck.modules.schematic.SchematicBrowserMenu;
import com.editdeck.modules.selection.SavedRegionsMenu;
import com.editdeck.modules.selection.SelectionControlsMenu;
import com.editdeck.modules.selection.StackMoveMenu;
import com.editdeck.plugin.ConfigManager;
import com.editdeck.plugin.EditDeckPlugin;
import com.editdeck.plugin.PlayerDataManager;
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
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Main EditDeck Hub GUI (/editdeck).
 */
public class HubMenu implements MenuView {

    private static final int[] PIN_SLOTS = {28, 29, 30, 31, 32, 33, 34};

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
        this.inventory = Bukkit.createInventory(new MenuHolder(this), 45, MessageUtil.color("&8&lEditDeck &7— &bHub"));
        render();
    }

    public void render() {
        ItemStack filler = MessageUtil.createItem(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < 45; i++) {
            inventory.setItem(i, filler);
        }

        ConfigManager cfg = plugin.getConfigManager();

        // Row 2: Core Modules + Brush + Clipboard + Biome
        inventory.setItem(10, MessageUtil.createItem(
                cfg.isPaletteEnabled() ? Material.PAINTING : Material.BARRIER,
                "&b&lPattern & Palette Builder",
                List.of("&7Build weighted block mixes.", "&7Status: " + (cfg.isPaletteEnabled() ? "&aEnabled" : "&cDisabled"), "&eClick to open")
        ));

        inventory.setItem(11, MessageUtil.createItem(
                cfg.isSchematicEnabled() ? Material.CHEST_MINECART : Material.BARRIER,
                "&e&lSchematic Browser",
                List.of("&7Browse & load schematics.", "&7Cached: &f" + plugin.getSchematicService().getCachedCount(), "&eClick to open")
        ));

        inventory.setItem(12, MessageUtil.createItem(
                cfg.isHistoryEnabled() ? Material.CLOCK : Material.BARRIER,
                "&d&lEdit History Inspector",
                List.of("&7Undo/redo & teleport to edits.", "&7Recorded: &f" + plugin.getEditHistoryManager().getHistory(player.getUniqueId()).size(), "&eClick to open")
        ));

        inventory.setItem(13, MessageUtil.createItem(
                cfg.isCounterEnabled() ? Material.SPYGLASS : Material.BARRIER,
                "&a&lSelection Block Counter",
                List.of("&7Count blocks & Vault cost.", "&7Status: " + (cfg.isCounterEnabled() ? "&aEnabled" : "&cDisabled"), "&eClick to open")
        ));

        inventory.setItem(14, MessageUtil.createItem(Material.BLAZE_ROD, "&3&lBrush & Tool Designer",
                List.of("&7Configure WorldEdit/FAWE brushes,", "&7radius, masks & palette patterns.", "&eClick to open")));

        inventory.setItem(15, MessageUtil.createItem(Material.SHEARS, "&b&lClipboard & Transform",
                List.of("&7Copy, cut, rotate, flip, paste,", "&7and preview your clipboard.", "&eClick to open")));

        inventory.setItem(16, MessageUtil.createItem(Material.GRASS_BLOCK, "&2&lBiome Painter",
                List.of("&7Browse & apply biomes to", "&7your active selection.", "&eClick to open")));

        // Row 3: Gradient Generator, Quick Generators, Selection Info/Controls/Viewer, Saved Regions, Mask Builder
        inventory.setItem(19, MessageUtil.createItem(Material.PRISMARINE_SHARD, "&b&lGradient Generator",
                List.of("&7Create 2-5 block directional", "&7or radial noise gradients.", "&eClick to open")));

        inventory.setItem(20, MessageUtil.createItem(Material.PISTON, "&e&lQuick Generators",
                List.of("&7Generate spheres, cylinders,", "&7pyramids, walls & faces.", "&eClick to open")));

        renderSelectionInfo();

        inventory.setItem(24, MessageUtil.createItem(Material.FILLED_MAP, "&6&lSaved Regions",
                List.of("&7Save & reload named region", "&7bookmarks (&fregions.yml&7).", "&eClick to open")));

        inventory.setItem(25, MessageUtil.createItem(Material.IRON_BARS, "&d&lMask Builder",
                List.of("&7Visually build global (//gmask)", "&7and brush (//mask) filters.", "&eClick to open")));

        // Row 4: Pinned Quick-Actions Row (slots 28..34)
        renderPinnedRow();

        // Bottom row (36..44): Customize Pins, FAWE-only controls, Website & YamlDeck bridge
        inventory.setItem(36, MessageUtil.createItem(Material.NAME_TAG, "&e&lCustomize Pins",
                List.of(
                        "&7Pin or unpin your favorite",
                        "&7quick actions in the row above.",
                        "",
                        "&eClick to open Pin Selector"
                )));

        if (plugin.getWorldEditHook().isFawePresent()) {
            boolean fast = plugin.getWorldEditHook().isFastMode(player);
            inventory.setItem(38, MessageUtil.createItem(
                    fast ? Material.REDSTONE_TORCH : Material.LEVER,
                    "&b&lFAWE //fast: " + (fast ? "&aON" : "&cOFF"),
                    List.of(
                            "&7Toggles FastAsyncWorldEdit's",
                            "&7fast mode for your session.",
                            "",
                            "&eClick to toggle"
                    )));

            inventory.setItem(39, MessageUtil.createItem(Material.AMETHYST_SHARD, "&d&lFAWE Detected",
                    List.of(
                            "&7Provider: &aFastAsyncWorldEdit",
                            "&7Async edits & fast mode active."
                    )));
        }

        String url = cfg.getWebsiteUrl();
        if (url != null && !url.isBlank()) {
            inventory.setItem(40, MessageUtil.createItem(Material.NETHER_STAR, "&b&lEditDeck Suite",
                    List.of("&7Website: &b" + url, "&eClick to get clickable link in chat")));
        }

        if (Bukkit.getPluginManager().getPlugin("YamlDeck") != null && player.hasPermission("yamldeck.admin")) {
            inventory.setItem(44, MessageUtil.createItem(Material.WRITABLE_BOOK, "&d&lEdit Config (YamlDeck)",
                    List.of("&7Open YamlDeck to edit", "&7plugin configs in-game.", "&eClick to open /yd")));
        }
    }

    private void renderPinnedRow() {
        List<String> pins = plugin.getPlayerDataManager().getPinnedActions(player.getUniqueId());
        for (int i = 0; i < PIN_SLOTS.length; i++) {
            int slot = PIN_SLOTS[i];
            if (i < pins.size()) {
                String actionId = pins.get(i);
                QuickActionMeta meta = metaFor(actionId);
                inventory.setItem(slot, MessageUtil.createItem(
                        meta.material(),
                        meta.label(),
                        List.of(
                                "&7" + meta.description(),
                                "",
                                "&aClick: &7Run quick action",
                                "&cShift-Right-Click: &7Unpin"
                        )
                ));
            } else {
                inventory.setItem(slot, MessageUtil.createItem(
                        Material.LIGHT_GRAY_STAINED_GLASS_PANE,
                        "&7Empty Pin Slot",
                        List.of("&7Use &fCustomize Pins &7below", "&7to add a quick action.")
                ));
            }
        }
    }

    private void renderSelectionInfo() {
        Optional<Region> regionOpt = plugin.getWorldEditHook().getSelection(player);
        boolean viewerOn = plugin.getSelectionViewerTask().isSelectionViewerEnabled(player.getUniqueId());

        List<String> lore = new ArrayList<>();
        if (regionOpt.isPresent()) {
            Region region = regionOpt.get();
            lore.add("&7World: &f" + player.getWorld().getName());
            lore.add("&7Bounds: &f" + WorldEditHook.formatBounds(region));
            lore.add("&7Dimensions: &f" + region.getWidth() + " x " + region.getHeight() + " x " + region.getLength());
            lore.add("&7Volume: &b" + String.format("%,d", region.getVolume()) + " blocks");
        } else {
            lore.add("&cNo active WorldEdit selection.");
            lore.add("&7Use &f//wand &7to select a region.");
        }
        lore.add("");
        lore.add("&7Selection Viewer: " + (viewerOn ? "&aON &7(Particles active)" : "&cOFF"));
        lore.add("&aLeft-Click: &7Open Selection Controls");
        lore.add("&eRight-Click: &7Toggle Selection Viewer");

        inventory.setItem(22, MessageUtil.createItem(
                viewerOn ? Material.ENDER_EYE : Material.WOODEN_AXE,
                "&6&lSelection Controls & Viewer",
                lore
        ));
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
        if (slot >= 28 && slot <= 34) {
            int idx = slot - 28;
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
            case 10 -> {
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
            case 11 -> {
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
            case 12 -> {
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
            case 13 -> {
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
            case 14 -> {
                if (!clicker.hasPermission("editdeck.brush")) {
                    MessageUtil.send(clicker, prefix, "&cYou lack permission &feditdeck.brush&c.");
                    return;
                }
                clicker.openInventory(new BrushDesignerMenu(plugin, clicker).getInventory());
            }
            case 15 -> {
                if (!clicker.hasPermission("editdeck.clip")) {
                    MessageUtil.send(clicker, prefix, "&cYou lack permission &feditdeck.clip&c.");
                    return;
                }
                clicker.openInventory(new ClipboardMenu(plugin, clicker).getInventory());
            }
            case 16 -> {
                if (!clicker.hasPermission("editdeck.biome")) {
                    MessageUtil.send(clicker, prefix, "&cYou lack permission &feditdeck.biome&c.");
                    return;
                }
                clicker.openInventory(new BiomePainterMenu(plugin, clicker, 0, "").getInventory());
            }
            case 19 -> {
                if (!clicker.hasPermission("editdeck.gradient")) {
                    MessageUtil.send(clicker, prefix, "&cYou lack permission &feditdeck.gradient&c.");
                    return;
                }
                clicker.openInventory(new GradientMenu(plugin, clicker).getInventory());
            }
            case 20 -> {
                if (!clicker.hasPermission("editdeck.gen")) {
                    MessageUtil.send(clicker, prefix, "&cYou lack permission &feditdeck.gen&c.");
                    return;
                }
                clicker.openInventory(new GeneratorMenu(plugin, clicker).getInventory());
            }
            case 22 -> {
                if (event.isRightClick()) {
                    boolean enabled = plugin.getSelectionViewerTask().toggleSelectionViewer(clicker);
                    MessageUtil.send(clicker, prefix, enabled
                            ? "&aSelection Viewer enabled! Particle bounds will appear around your selection."
                            : "&eSelection Viewer disabled.");
                    renderSelectionInfo();
                } else {
                    if (!clicker.hasPermission("editdeck.sel")) {
                        MessageUtil.send(clicker, prefix, "&cYou lack permission &feditdeck.sel&c.");
                        return;
                    }
                    clicker.openInventory(new SelectionControlsMenu(plugin, clicker).getInventory());
                }
            }
            case 24 -> {
                if (!clicker.hasPermission("editdeck.sel")) {
                    MessageUtil.send(clicker, prefix, "&cYou lack permission &feditdeck.sel&c.");
                    return;
                }
                clicker.openInventory(new SavedRegionsMenu(plugin, clicker).getInventory());
            }
            case 25 -> {
                if (!clicker.hasPermission("editdeck.mask")) {
                    MessageUtil.send(clicker, prefix, "&cYou lack permission &feditdeck.mask&c.");
                    return;
                }
                clicker.openInventory(new MaskBuilderMenu(plugin, clicker).getInventory());
            }
            case 36 -> clicker.openInventory(new PinSelectorMenu(plugin, clicker).getInventory());
            case 38 -> {
                if (!plugin.getWorldEditHook().isFawePresent()) return;
                boolean next = plugin.getWorldEditHook().toggleFastMode(clicker);
                MessageUtil.send(clicker, prefix, next
                        ? "&aFAWE fast mode enabled (&f//fast&a)."
                        : "&eFAWE fast mode disabled.");
                render();
            }
            case 40 -> {
                String url = cfg.getWebsiteUrl();
                if (url != null && !url.isBlank()) {
                    Component msg = MessageUtil.color(prefix + "&7Visit: &b&n" + url)
                            .clickEvent(ClickEvent.openUrl(url))
                            .hoverEvent(HoverEvent.showText(MessageUtil.color("&bClick to open &f" + url)));
                    clicker.sendMessage(msg);
                    clicker.closeInventory();
                }
            }
            case 44 -> {
                if (Bukkit.getPluginManager().getPlugin("YamlDeck") != null && clicker.hasPermission("yamldeck.admin")) {
                    clicker.closeInventory();
                    clicker.performCommand("yd");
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
                    renderSelectionInfo();
                }
                case "redo" -> {
                    boolean ok = plugin.getWorldEditHook().redo(clicker);
                    MessageUtil.send(clicker, prefix, ok ? "&aRedid WorldEdit edit." : "&eNothing to redo.");
                    renderSelectionInfo();
                }
                case "expand_vert" -> {
                    plugin.getWorldEditHook().expandSelectionVert(clicker);
                    MessageUtil.send(clicker, prefix, "&aExpanded selection vertically.");
                    renderSelectionInfo();
                }
                case "toggle_viewer" -> {
                    boolean on = plugin.getSelectionViewerTask().toggleSelectionViewer(clicker);
                    MessageUtil.send(clicker, prefix, on ? "&aSelection Viewer enabled." : "&eSelection Viewer disabled.");
                    renderSelectionInfo();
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
