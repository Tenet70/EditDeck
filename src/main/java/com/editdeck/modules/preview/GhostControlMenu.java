package com.editdeck.modules.preview;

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

import java.util.List;

/**
 * Compact Ghost Preview control GUI (/ed preview).
 */
public class GhostControlMenu implements MenuView {

    private final EditDeckPlugin plugin;
    private final Player player;
    private final Inventory inventory;

    public GhostControlMenu(EditDeckPlugin plugin, Player player) {
        this.plugin = plugin;
        this.player = player;
        this.inventory = Bukkit.createInventory(new MenuHolder(this), 45, GuiTheme.title("Ghost Preview"));
        render();
    }

    public void render() {
        GuiTheme.frameInventory(inventory);
        GhostPreviewManager.PreviewSession session = plugin.getGhostPreviewManager().getSession(player.getUniqueId());

        if (session == null) {
            inventory.setItem(22, GuiTheme.item(Material.ENDER_EYE, "&b&lStart Clipboard Preview",
                    "GHOST PREVIEW",
                    List.of("&7No active ghost preview.", "&7Start previewing your current", "&7WorldEdit clipboard in front of you."),
                    "&e▸ Left-Click &7to start preview"));
            inventory.setItem(36, GuiTheme.backItem("Hub"));
            inventory.setItem(40, GuiTheme.closeItem());
            return;
        }

        // Row 2: Mode, Anchor, Rotate, Flip
        inventory.setItem(11, GuiTheme.toggleItem(
                !session.locked,
                Material.LIME_DYE,
                Material.ORANGE_DYE,
                "&b&lMode:",
                "GHOST PREVIEW",
                List.of(
                        "&7Active: &f" + (session.locked ? "LOCKED" : "FOLLOW"),
                        "&7Anchor: &f" + session.anchorX + ", " + session.anchorY + ", " + session.anchorZ,
                        "&7Blocks: &b" + (session.fallbackBoxMode
                                ? "BOX FALLBACK (" + session.culledCount + ")"
                                : String.format("%,d", session.getDisplayCount()))
                ),
                "&e▸ Left-Click &7to toggle Follow / Lock"));

        inventory.setItem(13, GuiTheme.item(Material.COMPASS, "&e&lRotate 90°",
                "TRANSFORM",
                List.of("&7Current rotation: &f" + session.rotationDegrees + "°", "&7Updates ghost & clipboard."),
                "&e▸ Left-Click &7to rotate +90°"));

        inventory.setItem(15, GuiTheme.item(Material.SHEARS, "&b&lFlip X / Z",
                "TRANSFORM",
                List.of("&7Flip X: " + (session.flipX ? "&aON" : "&cOFF"),
                        "&7Flip Z: " + (session.flipZ ? "&aON" : "&cOFF")),
                "&e▸ Left-Click &7to flip X",
                "&e▸ Right-Click &7to flip Z"));

        // Row 3: Nudge controls (N, S, E, W, Up, Down)
        inventory.setItem(19, GuiTheme.item(Material.BLUE_CONCRETE, "&b&lNudge North (-Z)", "NUDGE",
                List.of("&7Move preview 1 block North."), "&e▸ Left-Click &7to nudge"));
        inventory.setItem(20, GuiTheme.item(Material.RED_CONCRETE, "&c&lNudge South (+Z)", "NUDGE",
                List.of("&7Move preview 1 block South."), "&e▸ Left-Click &7to nudge"));
        inventory.setItem(21, GuiTheme.item(Material.YELLOW_CONCRETE, "&e&lNudge East (+X)", "NUDGE",
                List.of("&7Move preview 1 block East."), "&e▸ Left-Click &7to nudge"));
        inventory.setItem(22, GuiTheme.item(Material.ORANGE_CONCRETE, "&6&lNudge West (-X)", "NUDGE",
                List.of("&7Move preview 1 block West."), "&e▸ Left-Click &7to nudge"));
        inventory.setItem(23, GuiTheme.item(Material.LIME_CONCRETE, "&a&lNudge Up (+Y)", "NUDGE",
                List.of("&7Move preview 1 block Up."), "&e▸ Left-Click &7to nudge"));
        inventory.setItem(24, GuiTheme.item(Material.GRAY_CONCRETE, "&7&lNudge Down (-Y)", "NUDGE",
                List.of("&7Move preview 1 block Down."), "&e▸ Left-Click &7to nudge"));

        // Row 4: Confirm & Cancel
        inventory.setItem(30, GuiTheme.item(Material.EMERALD_BLOCK, "&a&lConfirm Paste",
                "ACTION",
                List.of("&7Pastes &f" + session.name + " &7at the", "&7previewed position using an", "&7undoable WorldEdit EditSession."),
                "&e▸ Left-Click &7to paste & clear ghost"));

        inventory.setItem(32, GuiTheme.item(Material.REDSTONE_BLOCK, "&c&lCancel Preview",
                "ACTION",
                List.of("&7Immediately removes all ghost", "&7entities for your session."),
                "&e▸ Left-Click &7to cancel"));

        // Footer
        inventory.setItem(36, GuiTheme.backItem("Hub"));
        inventory.setItem(40, GuiTheme.closeItem());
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

        GhostPreviewManager mgr = plugin.getGhostPreviewManager();
        int slot = event.getSlot();

        if (slot == 36) {
            clicker.openInventory(new HubMenu(plugin, clicker).getInventory());
            return;
        }
        if (slot == 40) {
            clicker.closeInventory();
            return;
        }

        if (!mgr.hasActivePreview(clicker.getUniqueId())) {
            if (slot == 22 && mgr.startClipboardPreview(clicker)) {
                render();
            }
            return;
        }

        String prefix = plugin.getConfigManager().getPrefix();
        switch (slot) {
            case 11 -> {
                boolean locked = mgr.toggleLock(clicker);
                MessageUtil.send(clicker, prefix, locked ? "&6Ghost preview LOCKED." : "&aGhost preview set to FOLLOW mode.");
                render();
            }
            case 13 -> { mgr.rotate90(clicker); render(); }
            case 15 -> { mgr.flip(clicker, event.isRightClick() ? "z" : "x"); render(); }
            case 19 -> { mgr.nudge(clicker, "n", 1); render(); }
            case 20 -> { mgr.nudge(clicker, "s", 1); render(); }
            case 21 -> { mgr.nudge(clicker, "e", 1); render(); }
            case 22 -> { mgr.nudge(clicker, "w", 1); render(); }
            case 23 -> { mgr.nudge(clicker, "u", 1); render(); }
            case 24 -> { mgr.nudge(clicker, "d", 1); render(); }
            case 30 -> {
                if (mgr.confirmPaste(clicker)) {
                    clicker.closeInventory();
                }
            }
            case 32 -> {
                mgr.clearPreview(clicker.getUniqueId());
                MessageUtil.send(clicker, prefix, "&eGhost preview cancelled.");
                clicker.closeInventory();
            }
            default -> {
            }
        }
    }
}
