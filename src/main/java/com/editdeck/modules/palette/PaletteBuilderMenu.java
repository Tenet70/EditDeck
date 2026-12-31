package com.editdeck.modules.palette;

import com.editdeck.gui.GuiTheme;
import com.editdeck.gui.HubMenu;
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

import java.util.List;
import java.util.Map;

/**
 * Module 1: Pattern & Palette Builder GUI.
 * Slots 0..26 are a 27-slot palette grid where players can drop blocks from their inventory.
 */
public class PaletteBuilderMenu implements MenuView {

    private final EditDeckPlugin plugin;
    private final Player player;
    private final Inventory inventory;

    public PaletteBuilderMenu(EditDeckPlugin plugin, Player player) {
        this.plugin = plugin;
        this.player = player;
        this.inventory = Bukkit.createInventory(new MenuHolder(this), 54,
                GuiTheme.title("Palette Builder"));
        render();
    }

    public void render() {
        Map<Integer, PaletteEntry> entries = plugin.getPaletteManager().getActivePalette(player.getUniqueId());

        // Slots 0..26: 27-slot palette grid
        for (int i = 0; i < 27; i++) {
            PaletteEntry entry = entries.get(i);
            if (entry == null) {
                inventory.setItem(i, null);
            } else {
                inventory.setItem(i, MessageUtil.createItem(
                        entry.getMaterial(),
                        "&b" + MessageUtil.formatMaterialName(entry.getMaterial()) + " &7(" + entry.getWeight() + "%)",
                        List.of(
                                "&7Weight: &f" + entry.getWeight() + "%",
                                "&7Token: &b" + entry.toWorldEditToken(),
                                "",
                                "&aLeft-Click: &7+5% weight",
                                "&eRight-Click: &7-5% weight",
                                "&cShift-Click: &7Remove block"
                        )
                ));
            }
        }

        // Separator row (27..35) and control bar background (36..53)
        ItemStack border = GuiTheme.borderPane();
        for (int i = 27; i < 36; i++) {
            inventory.setItem(i, border);
        }
        for (int i = 36; i < 45; i++) {
            inventory.setItem(i, null);
        }
        for (int i = 45; i < 54; i++) {
            inventory.setItem(i, border);
        }

        // Slot 37: Replace target block
        Material target = plugin.getPaletteManager().getReplaceTarget(player.getUniqueId());
        inventory.setItem(37, MessageUtil.createItem(
                target != null ? target : Material.HOPPER,
                "&6&lReplace Target: &f" + (target != null ? target.name().toLowerCase() : "Ask in Chat"),
                List.of(
                        "&7Drop a block here to set the",
                        "&7target block for &f//replace&7.",
                        "",
                        "&eRight-Click: &7Clear target (ask in chat)"
                )
        ));

        // Slot 38: Preserve Block States (^) toggle
        boolean preserveStates = plugin.getPaletteManager().isPreserveBlockStates(player.getUniqueId());
        inventory.setItem(38, MessageUtil.createItem(
                preserveStates ? Material.LIME_DYE : Material.GRAY_DYE,
                "&b&lPreserve Block States: " + (preserveStates ? "&aON" : "&cOFF"),
                List.of(
                        "&7When ON, &f//replace &7uses WorldEdit's",
                        "&f^ &7state-preserving syntax so stairs,",
                        "&7slabs, logs, fences & waterlogged",
                        "&7blocks keep their properties.",
                        "",
                        "&7Status: " + (preserveStates ? "&aEnabled (^)" : "&cDisabled"),
                        "&eClick to toggle"
                )
        ));

        // Slot 40: Live WorldEdit pattern preview
        String pattern = plugin.getPaletteManager().buildPatternString(player.getUniqueId());
        String replacePreview = plugin.getPaletteManager().buildPatternString(player.getUniqueId(), preserveStates);
        inventory.setItem(40, MessageUtil.createItem(
                Material.PAPER,
                "&b&lGenerated Pattern",
                List.of(
                        pattern.isEmpty() ? "&c(Drop blocks into slots above)" : "&f" + pattern,
                        preserveStates && !replacePreview.isEmpty() ? "&7Replace: &b" + replacePreview : "&7State preserve: &cOFF",
                        "",
                        "&7Drop blocks from your inventory",
                        "&7into any empty slot in rows 1-3."
                )
        ));

        // Slot 45: Back to Hub
        inventory.setItem(45, GuiTheme.backItem("Hub"));

        // Slot 46: Clear palette
        inventory.setItem(46, MessageUtil.createItem(Material.BARRIER, "&c&lClear Palette",
                List.of("&7Removes all blocks from the grid.")));

        // Slot 48: Save Palette
        inventory.setItem(48, MessageUtil.createItem(Material.WRITABLE_BOOK, "&a&lSave Palette",
                List.of("&7Save this mix to &fpalettes.yml&7.")));

        // Slot 49: Load Saved Palettes
        inventory.setItem(49, MessageUtil.createItem(Material.BOOKSHELF, "&e&lLoad Saved Palettes",
                List.of("&7Browse & load your saved palettes.")));

        // Slot 51: Apply //set
        inventory.setItem(51, MessageUtil.createItem(Material.LIME_CONCRETE, "&a&lApply //set <pattern>",
                List.of(
                        "&7Sets your active WorldEdit",
                        "&7selection to this pattern.",
                        "&7Respects WorldEdit undo history."
                )));

        // Slot 52: Apply //replace
        inventory.setItem(52, MessageUtil.createItem(Material.ORANGE_CONCRETE, "&6&lApply //replace <target> <pattern>",
                List.of(
                        "&7Replaces target blocks in your",
                        "&7selection with this pattern.",
                        "&7Respects WorldEdit undo history."
                )));
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    @Override
    public void handleClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player clicker)) {
            event.setCancelled(true);
            return;
        }

        String prefix = plugin.getConfigManager().getPrefix();
        Inventory clickedInv = event.getClickedInventory();

        // Allow picking up items from player's own bottom inventory to drop into palette
        if (clickedInv != null && clickedInv.equals(clicker.getInventory())) {
            if (event.isShiftClick()) {
                event.setCancelled(true);
                ItemStack clickedItem = event.getCurrentItem();
                if (clickedItem != null && clickedItem.getType().isBlock() && !clickedItem.getType().isAir()) {
                    addBlockToFirstEmptySlot(clicker, clickedItem.getType());
                }
            }
            return;
        }

        // Always cancel top inventory clicks to prevent item theft/duplication
        event.setCancelled(true);
        if (clickedInv == null || !clickedInv.equals(inventory)) {
            return;
        }

        int slot = event.getSlot();
        Map<Integer, PaletteEntry> entries = plugin.getPaletteManager().getActivePalette(clicker.getUniqueId());

        // Palette Grid (0..26)
        if (slot >= 0 && slot < 27) {
            ItemStack cursor = event.getCursor();
            if (cursor != null && !cursor.getType().isAir()) {
                if (cursor.getType().isBlock()) {
                    entries.put(slot, new PaletteEntry(cursor.getType(), 50));
                    render();
                } else {
                    MessageUtil.send(clicker, prefix, "&cOnly placeable blocks can be added to a palette.");
                }
                return;
            }

            PaletteEntry existing = entries.get(slot);
            if (existing == null) {
                return;
            }
            if (event.isShiftClick()) {
                entries.remove(slot);
            } else if (event.isLeftClick()) {
                existing.adjustWeight(5);
            } else if (event.isRightClick()) {
                existing.adjustWeight(-5);
            }
            render();
            return;
        }

        // Control Bar
        switch (slot) {
            case 37 -> {
                ItemStack cursor = event.getCursor();
                if (cursor != null && !cursor.getType().isAir() && cursor.getType().isBlock()) {
                    plugin.getPaletteManager().setReplaceTarget(clicker.getUniqueId(), cursor.getType());
                    render();
                } else if (event.isRightClick()) {
                    plugin.getPaletteManager().setReplaceTarget(clicker.getUniqueId(), null);
                    render();
                }
            }
            case 38 -> {
                boolean next = plugin.getPaletteManager().togglePreserveBlockStates(clicker.getUniqueId());
                MessageUtil.send(clicker, prefix, next
                        ? "&aPreserve Block States enabled (&f^ &asyntax for //replace)."
                        : "&ePreserve Block States disabled.");
                render();
            }
            case 45 -> clicker.openInventory(new HubMenu(plugin, clicker).getInventory());
            case 46 -> {
                entries.clear();
                render();
            }
            case 48 -> {
                if (entries.isEmpty()) {
                    MessageUtil.send(clicker, prefix, "&cAdd at least one block before saving.");
                    return;
                }
                plugin.getChatInputListener().awaitInput(clicker,
                        "&bEnter a name for this palette in chat:",
                        name -> {
                            plugin.getPaletteManager().savePalette(clicker.getUniqueId(), name);
                            MessageUtil.send(clicker, prefix, "&aSaved palette &f" + name + "&a!");
                            clicker.openInventory(new PaletteBuilderMenu(plugin, clicker).getInventory());
                        });
            }
            case 49 -> clicker.openInventory(new SavedPalettesMenu(plugin, clicker).getInventory());
            case 51 -> applySet(clicker);
            case 52 -> applyReplace(clicker);
            default -> {
            }
        }
    }

    private void addBlockToFirstEmptySlot(Player clicker, Material material) {
        Map<Integer, PaletteEntry> entries = plugin.getPaletteManager().getActivePalette(clicker.getUniqueId());
        for (int i = 0; i < 27; i++) {
            if (!entries.containsKey(i)) {
                entries.put(i, new PaletteEntry(material, 50));
                render();
                return;
            }
        }
        MessageUtil.send(clicker, plugin.getConfigManager().getPrefix(), "&cPalette grid is full (27 slots).");
    }

    private void applySet(Player clicker) {
        String prefix = plugin.getConfigManager().getPrefix();
        String pattern = plugin.getPaletteManager().buildPatternString(clicker.getUniqueId());
        if (pattern.isEmpty()) {
            MessageUtil.send(clicker, prefix, "&cAdd at least one block to the palette first.");
            return;
        }
        try {
            var regionOpt = plugin.getWorldEditHook().getSelection(clicker);
            if (regionOpt.isPresent()) {
                if (!plugin.getHookManager().checkRegionAccess(clicker, regionOpt.get())) {
                    return;
                }
                if (plugin.getSurvivalBuildService().isActiveFor(clicker)) {
                    var req = plugin.getSurvivalBuildService().estimatePatternBlocks(pattern, regionOpt.get().getVolume());
                    if (!plugin.getSurvivalBuildService().checkAndCharge(clicker, req)) {
                        return;
                    }
                }
            }
            var snaps = regionOpt.map(r -> plugin.getHookManager().captureSnapshotsIfLogging(clicker, r))
                    .orElse(java.util.List.of());
            int affected = plugin.getWorldEditHook().applySetPattern(clicker, pattern);
            plugin.getHookManager().logSnapshotDiffs(clicker, snaps);
            plugin.getEditHistoryManager().recordManualEdit(clicker, "//set " + pattern, affected);
            MessageUtil.send(clicker, prefix, "&aApplied &f//set " + pattern + " &a(&f" + String.format("%,d", affected) + " &ablocks).");
            clicker.closeInventory();
        } catch (Exception e) {
            MessageUtil.send(clicker, prefix, "&cFailed to apply //set: &f" + e.getMessage());
        }
    }

    private void applyReplace(Player clicker) {
        String prefix = plugin.getConfigManager().getPrefix();
        boolean preserve = plugin.getPaletteManager().isPreserveBlockStates(clicker.getUniqueId());
        String pattern = plugin.getPaletteManager().buildPatternString(clicker.getUniqueId(), preserve);
        if (pattern.isEmpty()) {
            MessageUtil.send(clicker, prefix, "&cAdd at least one block to the palette first.");
            return;
        }
        Material target = plugin.getPaletteManager().getReplaceTarget(clicker.getUniqueId());
        if (target != null) {
            executeReplace(clicker, target.name().toLowerCase(), pattern);
        } else {
            plugin.getChatInputListener().awaitInput(clicker,
                    "&bEnter the target block/mask for &f//replace <target> <pattern>&b (e.g. &fstone &bor &f#solid&b):",
                    maskInput -> executeReplace(clicker, maskInput, pattern));
        }
    }

    private void executeReplace(Player clicker, String maskInput, String pattern) {
        String prefix = plugin.getConfigManager().getPrefix();
        try {
            var regionOpt = plugin.getWorldEditHook().getSelection(clicker);
            if (regionOpt.isPresent()) {
                if (!plugin.getHookManager().checkRegionAccess(clicker, regionOpt.get())) {
                    return;
                }
                if (plugin.getSurvivalBuildService().isActiveFor(clicker)) {
                    var req = plugin.getSurvivalBuildService().estimatePatternBlocks(pattern, regionOpt.get().getVolume());
                    if (!plugin.getSurvivalBuildService().checkAndCharge(clicker, req)) {
                        return;
                    }
                }
            }
            var snaps = regionOpt.map(r -> plugin.getHookManager().captureSnapshotsIfLogging(clicker, r))
                    .orElse(java.util.List.of());
            int affected = plugin.getWorldEditHook().applyReplacePattern(clicker, maskInput, pattern);
            plugin.getHookManager().logSnapshotDiffs(clicker, snaps);
            plugin.getEditHistoryManager().recordManualEdit(clicker, "//replace " + maskInput + " " + pattern, affected);
            MessageUtil.send(clicker, prefix, "&aApplied &f//replace " + maskInput + " " + pattern + " &a(&f" + String.format("%,d", affected) + " &ablocks).");
        } catch (Exception e) {
            MessageUtil.send(clicker, prefix, "&cFailed to apply //replace: &f" + e.getMessage());
        }
    }
}
