package com.editdeck.modules.clipboard;

import com.editdeck.gui.GuiTheme;
import com.editdeck.gui.HubMenu;
import com.editdeck.gui.MenuHolder;
import com.editdeck.gui.MenuView;
import com.editdeck.modules.preview.GhostControlMenu;
import com.editdeck.plugin.EditDeckPlugin;
import com.editdeck.util.MessageUtil;
import com.sk89q.worldedit.math.BlockVector3;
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
 * Clipboard & Transform Controls GUI (/ed clip).
 */
public class ClipboardMenu implements MenuView {

    private static final Map<UUID, Boolean> USE_ORIGIN = new ConcurrentHashMap<>();

    private final EditDeckPlugin plugin;
    private final Player player;
    private final Inventory inventory;

    public ClipboardMenu(EditDeckPlugin plugin, Player player) {
        this.plugin = plugin;
        this.player = player;
        this.inventory = Bukkit.createInventory(new MenuHolder(this), 36,
                GuiTheme.title("Clipboard & Transform"));
        render();
    }

    public void render() {
        GuiTheme.frameInventory(inventory);

        Optional<BlockVector3> dimsOpt = plugin.getWorldEditHook().getClipboardDimensions(player);
        String dimsText = dimsOpt.map(d -> d.x() + " x " + d.y() + " x " + d.z()).orElse("Empty");

        inventory.setItem(10, MessageUtil.createItem(Material.BOOK, "&a&lCopy Selection (//copy)",
                List.of("&7Copies your active selection", "&7into your WorldEdit clipboard.")));
        inventory.setItem(11, MessageUtil.createItem(Material.SHEARS, "&c&lCut Selection (//cut)",
                List.of("&7Copies your selection and", "&7replaces it with air.")));

        inventory.setItem(13, MessageUtil.createItem(Material.COMPASS, "&e&lRotate 90°",
                List.of("&7Rotates clipboard 90° clockwise.", "&7Clipboard: &f" + dimsText)));
        inventory.setItem(14, MessageUtil.createItem(Material.CLOCK, "&e&lRotate 180°",
                List.of("&7Rotates clipboard 180°.", "&7Clipboard: &f" + dimsText)));
        inventory.setItem(15, MessageUtil.createItem(Material.RECOVERY_COMPASS, "&e&lRotate 270°",
                List.of("&7Rotates clipboard 270° clockwise.", "&7Clipboard: &f" + dimsText)));

        inventory.setItem(19, MessageUtil.createItem(Material.RED_BANNER, "&b&lFlip X (East/West)",
                List.of("&7Mirrors clipboard along X axis.")));
        inventory.setItem(20, MessageUtil.createItem(Material.YELLOW_BANNER, "&b&lFlip Y (Up/Down)",
                List.of("&7Mirrors clipboard vertically.")));
        inventory.setItem(21, MessageUtil.createItem(Material.BLUE_BANNER, "&b&lFlip Z (North/South)",
                List.of("&7Mirrors clipboard along Z axis.")));

        boolean useOrigin = USE_ORIGIN.getOrDefault(player.getUniqueId(), false);
        inventory.setItem(22, GuiTheme.toggleItem(
                useOrigin,
                Material.LODESTONE,
                Material.PLAYER_HEAD,
                "&6&lAnchor: " + (useOrigin ? "Original (-o)" : "Relative"),
                "CLIPBOARD",
                List.of("&7Switch between pasting at your", "&7location or saved origin (&f-o&7)."),
                "&e▸ Left-Click &7to toggle anchor mode"));

        boolean ghostOn = plugin.getGhostPreviewManager().hasActivePreview(player.getUniqueId());
        inventory.setItem(23, GuiTheme.item(Material.ENDER_EYE,
                "&d&lLive Ghost Preview" + (ghostOn ? " &aACTIVE" : ""),
                "PREVIEW",
                List.of("&7Litematica-style BlockDisplay preview.", "&7Size: &f" + dimsText,
                        "&7Mode: &f" + (ghostOn ? "Running (/ed preview)" : "Ready")),
                "&e▸ Left-Click &7to preview / open controls",
                "&e▸ Right-Click &7for particle bounding box"));

        inventory.setItem(24, GuiTheme.item(Material.LIME_CONCRETE,
                "&a&lPaste (//paste" + (useOrigin ? " -o" : "") + ")",
                "ACTION",
                List.of(useOrigin ? "&7Pastes clipboard at its original origin." : "&7Pastes clipboard at your location."),
                "&e▸ Left-Click &7to paste"));
        inventory.setItem(25, GuiTheme.item(Material.GREEN_CONCRETE,
                "&a&lPaste No-Air (//paste -a" + (useOrigin ? " -o" : "") + ")",
                "ACTION",
                List.of(useOrigin ? "&7Pastes at original origin, ignoring air." : "&7Pastes at your location, ignoring air."),
                "&e▸ Left-Click &7to paste"));

        inventory.setItem(27, GuiTheme.backItem("Hub"));
        inventory.setItem(31, GuiTheme.closeItem());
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
                    long vol = plugin.getWorldEditHook().copySelection(clicker, false);
                    MessageUtil.send(clicker, prefix, "&aCopied &f" + String.format("%,d", vol) + " &ablocks to clipboard.");
                    render();
                }
                case 11 -> {
                    long vol = plugin.getWorldEditHook().copySelection(clicker, true);
                    plugin.getEditHistoryManager().recordManualEdit(clicker, "//cut", vol);
                    MessageUtil.send(clicker, prefix, "&aCut &f" + String.format("%,d", vol) + " &ablocks to clipboard.");
                    render();
                }
                case 13 -> {
                    plugin.getWorldEditHook().rotateClipboard(clicker, 90);
                    MessageUtil.send(clicker, prefix, "&aRotated clipboard &f90°&a.");
                }
                case 14 -> {
                    plugin.getWorldEditHook().rotateClipboard(clicker, 180);
                    MessageUtil.send(clicker, prefix, "&aRotated clipboard &f180°&a.");
                }
                case 15 -> {
                    plugin.getWorldEditHook().rotateClipboard(clicker, 270);
                    MessageUtil.send(clicker, prefix, "&aRotated clipboard &f270°&a.");
                }
                case 19 -> {
                    plugin.getWorldEditHook().flipClipboard(clicker, "x");
                    MessageUtil.send(clicker, prefix, "&aFlipped clipboard along &fX&a.");
                }
                case 20 -> {
                    plugin.getWorldEditHook().flipClipboard(clicker, "y");
                    MessageUtil.send(clicker, prefix, "&aFlipped clipboard along &fY&a.");
                }
                case 21 -> {
                    plugin.getWorldEditHook().flipClipboard(clicker, "z");
                    MessageUtil.send(clicker, prefix, "&aFlipped clipboard along &fZ&a.");
                }
                case 22 -> {
                    boolean next = !USE_ORIGIN.getOrDefault(clicker.getUniqueId(), false);
                    USE_ORIGIN.put(clicker.getUniqueId(), next);
                    MessageUtil.send(clicker, prefix, next
                            ? "&aClipboard anchor set to &fOriginal Origin (-o)&a."
                            : "&bClipboard anchor set to &fRelative (Player Location)&b.");
                    render();
                }
                case 23 -> {
                    if (event.isRightClick()) {
                        Optional<BlockVector3> dims = plugin.getWorldEditHook().getClipboardDimensions(clicker);
                        if (dims.isEmpty()) {
                            MessageUtil.send(clicker, prefix, "&cYour clipboard is empty.");
                            return;
                        }
                        boolean useOrigin = USE_ORIGIN.getOrDefault(clicker.getUniqueId(), false);
                        boolean enabled;
                        if (useOrigin) {
                            Optional<BlockVector3> originOpt = plugin.getWorldEditHook().getClipboardOrigin(clicker);
                            if (originOpt.isPresent()) {
                                BlockVector3 o = originOpt.get();
                                enabled = plugin.getSelectionViewerTask().toggleSchematicPreview(
                                        clicker, "__clipboard__", dims.get(), o.x(), o.y(), o.z(),
                                        plugin.getConfigManager().getPreviewDurationSeconds());
                            } else {
                                enabled = plugin.getSelectionViewerTask().toggleSchematicPreview(
                                        clicker, "__clipboard__", dims.get(),
                                        plugin.getConfigManager().getPreviewDurationSeconds());
                            }
                        } else {
                            enabled = plugin.getSelectionViewerTask().toggleSchematicPreview(
                                    clicker, "__clipboard__", dims.get(),
                                    plugin.getConfigManager().getPreviewDurationSeconds());
                        }
                        MessageUtil.send(clicker, prefix, enabled
                                ? "&aClipboard particle preview enabled (" + (useOrigin ? "original origin" : "relative") + ")."
                                : "&eClipboard particle preview disabled.");
                    } else {
                        if (plugin.getGhostPreviewManager().hasActivePreview(clicker.getUniqueId())) {
                            clicker.openInventory(new GhostControlMenu(plugin, clicker).getInventory());
                        } else if (plugin.getGhostPreviewManager().startClipboardPreview(clicker)) {
                            clicker.closeInventory();
                        }
                    }
                }
                case 24 -> {
                    boolean useOrigin = USE_ORIGIN.getOrDefault(clicker.getUniqueId(), false);
                    Optional<BlockVector3> dims = plugin.getWorldEditHook().getClipboardDimensions(clicker);
                    if (dims.isPresent()) {
                        double maxR = Math.max(dims.get().x(), dims.get().z());
                        if (!plugin.getHookManager().checkCenterAndRadiusAccess(clicker, maxR)) {
                            return;
                        }
                    }
                    if (plugin.getSurvivalBuildService().isActiveFor(clicker)) {
                        var req = plugin.getSurvivalBuildService().countClipboardBlocks(clicker, false);
                        if (!plugin.getSurvivalBuildService().checkAndCharge(clicker, req)) {
                            return;
                        }
                    }
                    plugin.getWorldEditHook().pasteClipboard(clicker, false, useOrigin);
                    String cmdLabel = "//paste" + (useOrigin ? " -o" : "");
                    plugin.getEditHistoryManager().recordManualEdit(clicker, cmdLabel, 0);
                    MessageUtil.send(clicker, prefix, "&aExecuted &f" + cmdLabel + "&a.");
                    clicker.closeInventory();
                }
                case 25 -> {
                    boolean useOrigin = USE_ORIGIN.getOrDefault(clicker.getUniqueId(), false);
                    Optional<BlockVector3> dims = plugin.getWorldEditHook().getClipboardDimensions(clicker);
                    if (dims.isPresent()) {
                        double maxR = Math.max(dims.get().x(), dims.get().z());
                        if (!plugin.getHookManager().checkCenterAndRadiusAccess(clicker, maxR)) {
                            return;
                        }
                    }
                    if (plugin.getSurvivalBuildService().isActiveFor(clicker)) {
                        var req = plugin.getSurvivalBuildService().countClipboardBlocks(clicker, true);
                        if (!plugin.getSurvivalBuildService().checkAndCharge(clicker, req)) {
                            return;
                        }
                    }
                    plugin.getWorldEditHook().pasteClipboard(clicker, true, useOrigin);
                    String cmdLabel = "//paste -a" + (useOrigin ? " -o" : "");
                    plugin.getEditHistoryManager().recordManualEdit(clicker, cmdLabel, 0);
                    MessageUtil.send(clicker, prefix, "&aExecuted &f" + cmdLabel + "&a.");
                    clicker.closeInventory();
                }
                case 27 -> clicker.openInventory(new HubMenu(plugin, clicker).getInventory());
                case 31 -> clicker.closeInventory();
                default -> {
                }
            }
        } catch (Exception e) {
            MessageUtil.send(clicker, prefix, "&cClipboard action failed: &f" + e.getMessage());
        }
    }
}
