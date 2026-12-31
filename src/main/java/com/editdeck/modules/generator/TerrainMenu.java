package com.editdeck.modules.generator;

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
 * Terrain & Nature sub-GUI (//smooth, //overlay, //naturalize, //flora).
 */
public class TerrainMenu implements MenuView {

    private static final double[] DENSITIES = {0.05, 0.10, 0.20, 0.35, 0.50};
    private static final Map<UUID, State> STATES = new ConcurrentHashMap<>();

    private final EditDeckPlugin plugin;
    private final Player player;
    private final Inventory inventory;

    public TerrainMenu(EditDeckPlugin plugin, Player player) {
        this.plugin = plugin;
        this.player = player;
        this.inventory = Bukkit.createInventory(new MenuHolder(this), 36,
                MessageUtil.color("&8&lEditDeck &7— &2Terrain & Nature"));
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
        String activePalette = plugin.getPaletteManager().buildPatternString(player.getUniqueId());
        String overlayPattern = activePalette.isEmpty() ? "grass_block" : activePalette;
        int densityPct = (int) Math.round(DENSITIES[st.densityIndex % DENSITIES.length] * 100);

        inventory.setItem(10, MessageUtil.createItem(Material.COARSE_DIRT, "&e&lSmooth Terrain (//smooth)",
                List.of(
                        "&7Smooths elevation across your",
                        "&7active WorldEdit selection.",
                        "&7Iterations: &f" + st.smoothIterations,
                        "",
                        "&eClick to smooth"
                )));

        inventory.setItem(12, MessageUtil.createItem(Material.MOSS_CARPET, "&a&lOverlay (//overlay)",
                List.of(
                        "&7Places a layer on top of blocks",
                        "&7using your active palette.",
                        "&7Pattern: &b" + overlayPattern,
                        "",
                        "&eClick to apply overlay"
                )));

        inventory.setItem(14, MessageUtil.createItem(Material.GRASS_BLOCK, "&2&lNaturalize (//naturalize)",
                List.of(
                        "&7Applies standard grass, dirt,",
                        "&7and stone terrain layering.",
                        "",
                        "&eClick to naturalize"
                )));

        inventory.setItem(16, MessageUtil.createItem(Material.SHORT_GRASS, "&a&lFlora (//flora)",
                List.of(
                        "&7Scatters grass & flowers across",
                        "&7surfaces in your selection.",
                        "&7Density: &f" + densityPct + "%",
                        "",
                        "&eClick to generate flora"
                )));

        inventory.setItem(19, MessageUtil.createItem(Material.CLOCK, "&b&lSmooth Iterations: &f" + st.smoothIterations,
                List.of(
                        "&7Choose between 1 and 5 passes.",
                        "&aLeft-Click: &7+1",
                        "&eRight-Click: &7-1"
                )));

        inventory.setItem(25, MessageUtil.createItem(Material.BONE_MEAL, "&b&lFlora Density: &f" + densityPct + "%",
                List.of(
                        "&7Cycles: 5%, 10%, 20%, 35%, 50%.",
                        "&aLeft-Click: &7Next density",
                        "&eRight-Click: &7Previous density"
                )));

        inventory.setItem(27, MessageUtil.createItem(Material.ARROW, "&e&lBack to Quick Generators"));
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
        switch (event.getSlot()) {
            case 10 -> runSmooth(clicker, st);
            case 12 -> runOverlay(clicker);
            case 14 -> runNaturalize(clicker);
            case 16 -> runFlora(clicker, st);
            case 19 -> {
                st.smoothIterations = event.isRightClick()
                        ? Math.max(1, st.smoothIterations - 1)
                        : Math.min(5, st.smoothIterations + 1);
                render();
            }
            case 25 -> {
                if (event.isRightClick()) {
                    st.densityIndex = (st.densityIndex - 1 + DENSITIES.length) % DENSITIES.length;
                } else {
                    st.densityIndex = (st.densityIndex + 1) % DENSITIES.length;
                }
                render();
            }
            case 27 -> clicker.openInventory(new GeneratorMenu(plugin, clicker).getInventory());
            case 31 -> clicker.openInventory(new HubMenu(plugin, clicker).getInventory());
            default -> {
            }
        }
    }

    private Optional<Region> requireAllowedSelection(Player clicker) {
        String prefix = plugin.getConfigManager().getPrefix();
        Optional<Region> regionOpt = plugin.getWorldEditHook().getSelection(clicker);
        if (regionOpt.isEmpty()) {
            MessageUtil.send(clicker, prefix, "&cMake a WorldEdit selection first.");
            return Optional.empty();
        }
        if (!plugin.getHookManager().checkRegionAccess(clicker, regionOpt.get())) {
            return Optional.empty();
        }
        return regionOpt;
    }

    private void runSmooth(Player clicker, State st) {
        Optional<Region> regionOpt = requireAllowedSelection(clicker);
        if (regionOpt.isEmpty()) return;
        String prefix = plugin.getConfigManager().getPrefix();
        try {
            var snaps = plugin.getHookManager().captureSnapshotsIfLogging(clicker, regionOpt.get());
            int affected = plugin.getWorldEditHook().smoothSelection(clicker, st.smoothIterations);
            plugin.getHookManager().logSnapshotDiffs(clicker, snaps);
            plugin.getEditHistoryManager().recordManualEdit(clicker, "//smooth " + st.smoothIterations, affected);
            MessageUtil.send(clicker, prefix, "&aSmoothed selection (&f" + st.smoothIterations + "x&a, &f"
                    + String.format("%,d", affected) + " &ablocks).");
            clicker.closeInventory();
        } catch (Exception e) {
            MessageUtil.send(clicker, prefix, "&cSmooth failed: &f" + e.getMessage());
        }
    }

    private void runOverlay(Player clicker) {
        Optional<Region> regionOpt = requireAllowedSelection(clicker);
        if (regionOpt.isEmpty()) return;
        Region region = regionOpt.get();
        String prefix = plugin.getConfigManager().getPrefix();
        String activePalette = plugin.getPaletteManager().buildPatternString(clicker.getUniqueId());
        String pattern = activePalette.isEmpty() ? "grass_block" : activePalette;

        if (plugin.getSurvivalBuildService().isActiveFor(clicker)) {
            long estSurface = (long) region.getWidth() * region.getLength();
            var req = plugin.getSurvivalBuildService().estimatePatternBlocks(pattern, estSurface);
            if (!plugin.getSurvivalBuildService().checkAndCharge(clicker, req)) {
                return;
            }
        }
        try {
            var snaps = plugin.getHookManager().captureSnapshotsIfLogging(clicker, region);
            int affected = plugin.getWorldEditHook().overlaySelection(clicker, pattern);
            plugin.getHookManager().logSnapshotDiffs(clicker, snaps);
            plugin.getEditHistoryManager().recordManualEdit(clicker, "//overlay " + pattern, affected);
            MessageUtil.send(clicker, prefix, "&aApplied &f//overlay " + pattern + " &a(&f"
                    + String.format("%,d", affected) + " &ablocks).");
            clicker.closeInventory();
        } catch (Exception e) {
            MessageUtil.send(clicker, prefix, "&cOverlay failed: &f" + e.getMessage());
        }
    }

    private void runNaturalize(Player clicker) {
        Optional<Region> regionOpt = requireAllowedSelection(clicker);
        if (regionOpt.isEmpty()) return;
        String prefix = plugin.getConfigManager().getPrefix();
        try {
            var snaps = plugin.getHookManager().captureSnapshotsIfLogging(clicker, regionOpt.get());
            int affected = plugin.getWorldEditHook().naturalizeSelection(clicker);
            plugin.getHookManager().logSnapshotDiffs(clicker, snaps);
            plugin.getEditHistoryManager().recordManualEdit(clicker, "//naturalize", affected);
            MessageUtil.send(clicker, prefix, "&aNaturalized selection (&f"
                    + String.format("%,d", affected) + " &ablocks).");
            clicker.closeInventory();
        } catch (Exception e) {
            MessageUtil.send(clicker, prefix, "&cNaturalize failed: &f" + e.getMessage());
        }
    }

    private void runFlora(Player clicker, State st) {
        Optional<Region> regionOpt = requireAllowedSelection(clicker);
        if (regionOpt.isEmpty()) return;
        double density = DENSITIES[st.densityIndex % DENSITIES.length];
        String prefix = plugin.getConfigManager().getPrefix();
        try {
            var snaps = plugin.getHookManager().captureSnapshotsIfLogging(clicker, regionOpt.get());
            int affected = plugin.getWorldEditHook().floraSelection(clicker, density);
            plugin.getHookManager().logSnapshotDiffs(clicker, snaps);
            int pct = (int) Math.round(density * 100);
            plugin.getEditHistoryManager().recordManualEdit(clicker, "//flora " + pct + "%", affected);
            MessageUtil.send(clicker, prefix, "&aGenerated flora (&f" + pct + "% &adensity, &f"
                    + String.format("%,d", affected) + " &ablocks).");
            clicker.closeInventory();
        } catch (Exception e) {
            MessageUtil.send(clicker, prefix, "&cFlora failed: &f" + e.getMessage());
        }
    }

    private static class State {
        int smoothIterations = 2;
        int densityIndex = 1; // 10%
    }
}
