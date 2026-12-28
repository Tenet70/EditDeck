package com.editdeck.modules.gradient;

import com.editdeck.gui.HubMenu;
import com.editdeck.gui.MenuHolder;
import com.editdeck.gui.MenuView;
import com.editdeck.plugin.EditDeckPlugin;
import com.editdeck.util.MessageUtil;
import com.sk89q.worldedit.EditSession;
import com.sk89q.worldedit.LocalSession;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.regions.Region;
import com.sk89q.worldedit.world.block.BlockState;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Gradient & Noise Pattern Generator GUI (/ed gradient).
 */
public class GradientMenu implements MenuView {

    public enum Direction {
        VERTICAL_Y("VERTICAL (Y)"),
        HORIZONTAL_X("HORIZONTAL (X)"),
        HORIZONTAL_Z("HORIZONTAL (Z)"),
        RADIAL("RADIAL (Center-Out)");

        private final String label;

        Direction(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }

        public Direction next() {
            Direction[] vals = values();
            return vals[(ordinal() + 1) % vals.length];
        }
    }

    public enum DitherStrength {
        SHARP(0.0, "0% (Sharp)"),
        SUBTLE(0.15, "15% (Subtle)"),
        NATURAL(0.30, "30% (Natural)"),
        HEAVY(0.50, "50% (Heavy)");

        private final double factor;
        private final String label;

        DitherStrength(double factor, String label) {
            this.factor = factor;
            this.label = label;
        }

        public double getFactor() {
            return factor;
        }

        public String getLabel() {
            return label;
        }

        public DitherStrength next() {
            DitherStrength[] vals = values();
            return vals[(ordinal() + 1) % vals.length];
        }
    }

    private static final int[] BLOCK_SLOTS = {11, 12, 13, 14, 15};
    private static final Map<UUID, GradientState> STATES = new ConcurrentHashMap<>();

    private final EditDeckPlugin plugin;
    private final Player player;
    private final Inventory inventory;

    public GradientMenu(EditDeckPlugin plugin, Player player) {
        this.plugin = plugin;
        this.player = player;
        this.inventory = Bukkit.createInventory(new MenuHolder(this), 36,
                MessageUtil.color("&8&lEditDeck &7— &bGradient Generator"));
        render();
    }

    private GradientState state() {
        return STATES.computeIfAbsent(player.getUniqueId(), k -> new GradientState());
    }

    public void render() {
        ItemStack filler = MessageUtil.createItem(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < 36; i++) {
            inventory.setItem(i, filler);
        }

        GradientState st = state();

        // 5 ordered block slots (11..15)
        for (int i = 0; i < BLOCK_SLOTS.length; i++) {
            int slot = BLOCK_SLOTS[i];
            Material mat = st.blocks[i];
            if (mat == null) {
                inventory.setItem(slot, MessageUtil.createItem(Material.LIGHT_GRAY_STAINED_GLASS_PANE,
                        "&7Gradient Slot #" + (i + 1),
                        List.of("&7Drop a block here from", "&7your inventory (or Shift-Click).")));
            } else {
                inventory.setItem(slot, MessageUtil.createItem(mat,
                        "&b#" + (i + 1) + ": &f" + MessageUtil.formatMaterialName(mat),
                        List.of("&7Ordered gradient stop " + (i + 1), "", "&cRight-Click or Shift-Click: &7Clear")));
            }
        }

        inventory.setItem(20, MessageUtil.createItem(Material.COMPASS,
                "&6&lDirection: &f" + st.direction.getLabel(),
                List.of(
                        "&7Controls how the gradient",
                        "&7progresses across your selection.",
                        "",
                        "&eClick to cycle direction"
                )));

        inventory.setItem(22, MessageUtil.createItem(Material.GUNPOWDER,
                "&d&lNoise / Dither: &f" + st.dither.getLabel(),
                List.of(
                        "&7Blends block transitions",
                        "&7organically using spatial noise.",
                        "",
                        "&eClick to cycle strength"
                )));

        List<Material> active = st.activeBlocks();
        inventory.setItem(24, MessageUtil.createItem(
                active.size() >= 2 ? Material.LIME_CONCRETE : Material.RED_CONCRETE,
                "&a&lApply Gradient to Selection",
                List.of(
                        "&7Blocks in sequence: &f" + active.size() + " / 5" + (active.size() < 2 ? " &c(need 2+)" : ""),
                        "&7Direction: &f" + st.direction.getLabel(),
                        "&7Dither: &f" + st.dither.getLabel(),
                        "",
                        "&eClick to apply via WorldEdit!"
                )));

        inventory.setItem(27, MessageUtil.createItem(Material.ARROW, "&e&lBack to Hub"));
        inventory.setItem(35, MessageUtil.createItem(Material.BARRIER, "&c&lClear All Slots"));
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

        // Allow shift-clicking blocks from player inventory into first empty gradient slot
        if (clickedInv != null && clickedInv.equals(clicker.getInventory())) {
            if (event.isShiftClick()) {
                event.setCancelled(true);
                ItemStack item = event.getCurrentItem();
                if (item != null && item.getType().isBlock() && !item.getType().isAir()) {
                    GradientState st = state();
                    for (int i = 0; i < st.blocks.length; i++) {
                        if (st.blocks[i] == null) {
                            st.blocks[i] = item.getType();
                            render();
                            return;
                        }
                    }
                    MessageUtil.send(clicker, prefix, "&cAll 5 gradient slots are filled.");
                }
            }
            return;
        }

        event.setCancelled(true);
        if (clickedInv == null || !clickedInv.equals(inventory)) {
            return;
        }

        GradientState st = state();
        int slot = event.getSlot();

        for (int i = 0; i < BLOCK_SLOTS.length; i++) {
            if (slot == BLOCK_SLOTS[i]) {
                ItemStack cursor = event.getCursor();
                if (cursor != null && !cursor.getType().isAir()) {
                    if (cursor.getType().isBlock()) {
                        st.blocks[i] = cursor.getType();
                        render();
                    } else {
                        MessageUtil.send(clicker, prefix, "&cOnly placeable blocks can be used in a gradient.");
                    }
                    return;
                }
                if (event.isRightClick() || event.isShiftClick()) {
                    st.blocks[i] = null;
                    render();
                }
                return;
            }
        }

        switch (slot) {
            case 20 -> {
                st.direction = st.direction.next();
                render();
            }
            case 22 -> {
                st.dither = st.dither.next();
                render();
            }
            case 24 -> applyGradient(clicker, st);
            case 27 -> clicker.openInventory(new HubMenu(plugin, clicker).getInventory());
            case 35 -> {
                for (int i = 0; i < st.blocks.length; i++) {
                    st.blocks[i] = null;
                }
                render();
            }
            default -> {
            }
        }
    }

    private void applyGradient(Player clicker, GradientState st) {
        String prefix = plugin.getConfigManager().getPrefix();
        List<Material> blocks = st.activeBlocks();
        if (blocks.size() < 2) {
            MessageUtil.send(clicker, prefix, "&cAdd at least 2 blocks to the gradient sequence first.");
            return;
        }

        Optional<Region> regionOpt = plugin.getWorldEditHook().getSelection(clicker);
        if (regionOpt.isEmpty()) {
            MessageUtil.send(clicker, prefix, "&cYou need an active WorldEdit selection first.");
            return;
        }

        Region region = regionOpt.get();
        if (!plugin.getHookManager().checkRegionAccess(clicker, region)) {
            return;
        }
        BlockVector3 min = region.getMinimumPoint();
        BlockVector3 max = region.getMaximumPoint();

        double centerX = (min.x() + max.x()) / 2.0;
        double centerY = (min.y() + max.y()) / 2.0;
        double centerZ = (min.z() + max.z()) / 2.0;
        double maxRadius = Math.max(1.0, Math.sqrt(
                Math.pow(max.x() - centerX, 2)
                        + Math.pow(max.y() - centerY, 2)
                        + Math.pow(max.z() - centerZ, 2)
        ));

        int spanX = Math.max(1, max.x() - min.x());
        int spanY = Math.max(1, max.y() - min.y());
        int spanZ = Math.max(1, max.z() - min.z());
        double ditherFactor = st.dither.getFactor();

        // Pre-calculate exact block placements so Survival Mode can verify & charge accurately
        int volume = (int) Math.min(Integer.MAX_VALUE, region.getVolume());
        List<BlockVector3> positions = new ArrayList<>(volume);
        List<Material> chosenMaterials = new ArrayList<>(volume);
        Map<Material, Integer> requiredCounts = new EnumMap<>(Material.class);

        for (BlockVector3 vec : region) {
            double t = switch (st.direction) {
                case VERTICAL_Y -> (max.y() == min.y()) ? 0.0 : (vec.y() - min.y()) / (double) spanY;
                case HORIZONTAL_X -> (max.x() == min.x()) ? 0.0 : (vec.x() - min.x()) / (double) spanX;
                case HORIZONTAL_Z -> (max.z() == min.z()) ? 0.0 : (vec.z() - min.z()) / (double) spanZ;
                case RADIAL -> {
                    double dist = Math.sqrt(
                            Math.pow(vec.x() - centerX, 2)
                                    + Math.pow(vec.y() - centerY, 2)
                                    + Math.pow(vec.z() - centerZ, 2)
                    );
                    yield dist / maxRadius;
                }
            };

            if (ditherFactor > 0.0) {
                double noise = spatialHash(vec.x(), vec.y(), vec.z()) - 0.5;
                t += noise * 2.0 * ditherFactor;
            }
            t = Math.max(0.0, Math.min(0.999999, t));

            int idx = (int) Math.floor(t * blocks.size());
            idx = Math.max(0, Math.min(blocks.size() - 1, idx));
            Material mat = blocks.get(idx);

            positions.add(vec);
            chosenMaterials.add(mat);
            requiredCounts.merge(mat, 1, Integer::sum);
        }

        if (!plugin.getSurvivalBuildService().checkAndCharge(clicker, requiredCounts)) {
            return;
        }

        try {
            com.sk89q.worldedit.entity.Player wePlayer = plugin.getWorldEditHook().adaptPlayer(clicker);
            LocalSession session = WorldEdit.getInstance().getSessionManager().get(wePlayer);

            boolean logCp = plugin.getHookManager().getCoreProtectHook() != null
                    && plugin.getConfigManager().isHookCoreProtectLogEdits();
            org.bukkit.World bukkitWorld = clicker.getWorld();

            int affected = 0;
            try (EditSession editSession = WorldEdit.getInstance().newEditSession(wePlayer)) {
                for (int i = 0; i < positions.size(); i++) {
                    BlockVector3 vec = positions.get(i);
                    Material newMat = chosenMaterials.get(i);
                    org.bukkit.block.Block bukkitBlock = logCp ? bukkitWorld.getBlockAt(vec.x(), vec.y(), vec.z()) : null;
                    Material oldMat = bukkitBlock != null ? bukkitBlock.getType() : null;
                    org.bukkit.block.data.BlockData oldData = bukkitBlock != null ? bukkitBlock.getBlockData().clone() : null;

                    org.bukkit.block.data.BlockData newData = newMat.createBlockData();
                    BlockState state = BukkitAdapter.adapt(newData);
                    if (editSession.setBlock(vec, state)) {
                        affected++;
                        if (logCp && oldMat != newMat) {
                            plugin.getHookManager().logBlockChange(clicker, bukkitBlock.getLocation(),
                                    oldMat, oldData, newMat, newData);
                        }
                    }
                }
                session.remember(editSession);
            }

            plugin.getEditHistoryManager().recordManualEdit(clicker,
                    "gradient:" + st.direction.name().toLowerCase(), affected);
            MessageUtil.send(clicker, prefix, "&aApplied &f" + st.direction.getLabel()
                    + " &agradient (&f" + String.format("%,d", affected) + " &ablocks).");
            clicker.closeInventory();
        } catch (Exception e) {
            MessageUtil.send(clicker, prefix, "&cFailed to apply gradient: &f" + e.getMessage());
        }
    }

    /**
     * Deterministic spatial hash returning [0.0, 1.0) for organic dithering.
     */
    private static double spatialHash(int x, int y, int z) {
        long h = x * 374761393L + y * 668265263L + z * 2147483647L;
        h = (h ^ (h >> 13)) * 1274126177L;
        h ^= (h >> 16);
        return (h & 0xFFFFFFL) / (double) 0x1000000L;
    }

    private static class GradientState {
        final Material[] blocks = new Material[5];
        Direction direction = Direction.VERTICAL_Y;
        DitherStrength dither = DitherStrength.NATURAL;

        List<Material> activeBlocks() {
            List<Material> list = new ArrayList<>();
            for (Material m : blocks) {
                if (m != null) {
                    list.add(m);
                }
            }
            return list;
        }
    }
}
