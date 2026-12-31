package com.editdeck.modules.generator;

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
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Quick Generators GUI (/ed gen) for spheres, cylinders, pyramids, walls, and faces.
 */
public class GeneratorMenu implements MenuView {

    private static final Map<UUID, GenState> STATES = new ConcurrentHashMap<>();

    private final EditDeckPlugin plugin;
    private final Player player;
    private final Inventory inventory;

    public GeneratorMenu(EditDeckPlugin plugin, Player player) {
        this.plugin = plugin;
        this.player = player;
        this.inventory = Bukkit.createInventory(new MenuHolder(this), 36,
                MessageUtil.color("&8&lEditDeck &7— &eQuick Generators"));
        render();
    }

    private GenState state() {
        return STATES.computeIfAbsent(player.getUniqueId(), k -> new GenState());
    }

    public void render() {
        ItemStack filler = MessageUtil.createItem(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < 36; i++) {
            inventory.setItem(i, filler);
        }

        GenState st = state();
        String activePalette = plugin.getPaletteManager().buildPatternString(player.getUniqueId());
        String pattern = st.customPattern != null ? st.customPattern
                : (!activePalette.isEmpty() ? activePalette : "stone");

        inventory.setItem(10, MessageUtil.createItem(Material.SLIME_BALL, "&a&lGenerate Sphere",
                List.of("&7Radius: &f" + st.radius, "&7Mode: &f" + (st.filled ? "Filled" : "Hollow"), "&7Pattern: &b" + pattern)));
        inventory.setItem(11, MessageUtil.createItem(Material.PISTON, "&a&lGenerate Cylinder",
                List.of("&7Radius: &f" + st.radius + " &7Height: &f" + st.height, "&7Mode: &f" + (st.filled ? "Filled" : "Hollow"), "&7Pattern: &b" + pattern)));
        inventory.setItem(12, MessageUtil.createItem(Material.SANDSTONE, "&a&lGenerate Pyramid",
                List.of("&7Size: &f" + st.radius, "&7Mode: &f" + (st.filled ? "Filled" : "Hollow"), "&7Pattern: &b" + pattern)));
        inventory.setItem(13, MessageUtil.createItem(Material.BRICKS, "&6&lSelection Walls (//walls)",
                List.of("&7Builds walls around your", "&7active WorldEdit selection.")));
        inventory.setItem(14, MessageUtil.createItem(Material.GLASS, "&6&lSelection Faces (//faces)",
                List.of("&7Builds hollow box faces around", "&7your active WorldEdit selection.")));

        inventory.setItem(16, MessageUtil.createItem(
                st.filled ? Material.WATER_BUCKET : Material.GLASS_BOTTLE,
                "&b&lMode: " + (st.filled ? "&aFilled" : "&eHollow"),
                List.of("&eClick to toggle Filled / Hollow")));

        inventory.setItem(20, MessageUtil.createItem(Material.COMPASS, "&b&lRadius / Size: &f" + st.radius,
                List.of("&aLeft-Click: &7+1", "&eRight-Click: &7-1")));
        inventory.setItem(22, MessageUtil.createItem(Material.LADDER, "&b&lCylinder Height: &f" + st.height,
                List.of("&aLeft-Click: &7+1", "&eRight-Click: &7-1")));
        inventory.setItem(24, MessageUtil.createItem(Material.PAINTING, "&6&lPattern: &f" + pattern,
                List.of("&aLeft-Click: &7Custom pattern in chat", "&eRight-Click: &7Reset to Palette / stone")));

        inventory.setItem(26, MessageUtil.createItem(Material.MOSS_BLOCK, "&2&lTerrain & Nature",
                List.of(
                        "&7Open Smooth, Overlay,",
                        "&7Naturalize & Flora tools.",
                        "",
                        "&eClick to open"
                )));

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

        GenState st = state();
        String prefix = plugin.getConfigManager().getPrefix();
        String activePalette = plugin.getPaletteManager().buildPatternString(clicker.getUniqueId());
        String pattern = st.customPattern != null ? st.customPattern
                : (!activePalette.isEmpty() ? activePalette : "stone");

        switch (event.getSlot()) {
            case 10 -> runGen(clicker, "sphere", pattern, st);
            case 11 -> runGen(clicker, "cylinder", pattern, st);
            case 12 -> runGen(clicker, "pyramid", pattern, st);
            case 13 -> runGen(clicker, "walls", pattern, st);
            case 14 -> runGen(clicker, "faces", pattern, st);
            case 16 -> { st.filled = !st.filled; render(); }
            case 20 -> {
                st.radius = event.isRightClick() ? Math.max(1, st.radius - 1) : Math.min(30, st.radius + 1);
                render();
            }
            case 22 -> {
                st.height = event.isRightClick() ? Math.max(1, st.height - 1) : Math.min(50, st.height + 1);
                render();
            }
            case 24 -> {
                if (event.isRightClick()) {
                    st.customPattern = null;
                    render();
                } else {
                    plugin.getChatInputListener().awaitInput(clicker,
                            "&bEnter generator pattern (e.g. &fstone,cobblestone&b):",
                            input -> {
                                st.customPattern = input;
                                clicker.openInventory(new GeneratorMenu(plugin, clicker).getInventory());
                            });
                }
            }
            case 26 -> clicker.openInventory(new TerrainMenu(plugin, clicker).getInventory());
            case 27 -> clicker.openInventory(new HubMenu(plugin, clicker).getInventory());
            default -> {
            }
        }
    }

    private void runGen(Player clicker, String shape, String pattern, GenState st) {
        String prefix = plugin.getConfigManager().getPrefix();
        try {
            boolean isSelShape = shape.equalsIgnoreCase("walls") || shape.equalsIgnoreCase("faces");
            var regionOpt = plugin.getWorldEditHook().getSelection(clicker);
            if (isSelShape && regionOpt.isPresent()) {
                if (!plugin.getHookManager().checkRegionAccess(clicker, regionOpt.get())) {
                    return;
                }
            } else if (!isSelShape && !plugin.getHookManager().checkCenterAndRadiusAccess(clicker, st.radius)) {
                return;
            }
            if (plugin.getSurvivalBuildService().isActiveFor(clicker)) {
                long estVol = plugin.getSurvivalBuildService().estimateShapeVolume(clicker, shape, st.radius, st.height, st.filled);
                var req = plugin.getSurvivalBuildService().estimatePatternBlocks(pattern, estVol);
                if (!plugin.getSurvivalBuildService().checkAndCharge(clicker, req)) {
                    return;
                }
            }
            var snaps = (isSelShape && regionOpt.isPresent())
                    ? plugin.getHookManager().captureSnapshotsIfLogging(clicker, regionOpt.get())
                    : java.util.List.<com.editdeck.hooks.HookManager.BlockSnapshot>of();
            int affected = plugin.getWorldEditHook().generateShape(clicker, shape, pattern, st.radius, st.height, st.filled);
            plugin.getHookManager().logSnapshotDiffs(clicker, snaps);
            plugin.getEditHistoryManager().recordManualEdit(clicker, "gen:" + shape + " " + pattern, affected);
            MessageUtil.send(clicker, prefix, "&aGenerated &f" + shape + " &a(&f" + String.format("%,d", affected) + " &ablocks).");
            clicker.closeInventory();
        } catch (Exception e) {
            MessageUtil.send(clicker, prefix, "&cGenerator failed: &f" + e.getMessage());
        }
    }

    private static class GenState {
        int radius = 5;
        int height = 5;
        boolean filled = true;
        String customPattern = null;
    }
}
