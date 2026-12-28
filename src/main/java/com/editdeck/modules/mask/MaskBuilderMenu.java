package com.editdeck.modules.mask;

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

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Visual Mask Builder GUI (/ed mask) for global (//gmask) and brush (//mask) masks.
 */
public class MaskBuilderMenu implements MenuView {

    private static final int[] CUSTOM_SLOTS = {19, 20, 21, 22, 23, 24, 25};
    private static final Map<UUID, MaskState> STATES = new ConcurrentHashMap<>();

    private final EditDeckPlugin plugin;
    private final Player player;
    private final Inventory inventory;

    public MaskBuilderMenu(EditDeckPlugin plugin, Player player) {
        this.plugin = plugin;
        this.player = player;
        this.inventory = Bukkit.createInventory(new MenuHolder(this), 45,
                MessageUtil.color("&8&lEditDeck &7— &dMask Builder"));
        render();
    }

    private MaskState state() {
        return STATES.computeIfAbsent(player.getUniqueId(), k -> new MaskState());
    }

    public void render() {
        ItemStack filler = MessageUtil.createItem(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < 45; i++) {
            inventory.setItem(i, filler);
        }

        MaskState st = state();

        inventory.setItem(10, MessageUtil.createItem(
                st.onlyAir ? Material.LIME_DYE : Material.GRAY_DYE,
                (st.onlyAir ? "&a&l✔ " : "&7") + "Only Air (air)",
                List.of("&7Only affect air blocks.", "", "&eClick to toggle")));

        inventory.setItem(11, MessageUtil.createItem(
                st.excludeAir ? Material.LIME_DYE : Material.GRAY_DYE,
                (st.excludeAir ? "&a&l✔ " : "&7") + "Exclude Air (!air)",
                List.of("&7Affect only non-air blocks.", "", "&eClick to toggle")));

        inventory.setItem(13, MessageUtil.createItem(
                st.aboveBlock != null ? st.aboveBlock : Material.HOPPER,
                "&b&lAbove Block (>block): &f" + (st.aboveBlock != null ? st.aboveBlock.name().toLowerCase(Locale.ROOT) : "None"),
                List.of("&7Drop a block here or", "&aLeft-Click: &7Type block in chat", "&cRight-Click: &7Clear")));

        inventory.setItem(15, MessageUtil.createItem(
                st.belowBlock != null ? st.belowBlock : Material.DROPPER,
                "&b&lBelow Block (<block): &f" + (st.belowBlock != null ? st.belowBlock.name().toLowerCase(Locale.ROOT) : "None"),
                List.of("&7Drop a block here or", "&aLeft-Click: &7Type block in chat", "&cRight-Click: &7Clear")));

        inventory.setItem(16, MessageUtil.createItem(
                st.blacklistMode ? Material.BLACK_WOOL : Material.WHITE_WOOL,
                "&6&lCustom List: " + (st.blacklistMode ? "&cBlacklist (!)" : "&aWhitelist"),
                List.of("&7Controls whether the custom row", "&7below includes or excludes blocks.", "", "&eClick to toggle mode")));

        // Custom block row (19..25)
        for (int i = 0; i < CUSTOM_SLOTS.length; i++) {
            int slot = CUSTOM_SLOTS[i];
            Material mat = st.customBlocks[i];
            if (mat == null) {
                inventory.setItem(slot, MessageUtil.createItem(Material.LIGHT_GRAY_STAINED_GLASS_PANE,
                        "&7Custom Block #" + (i + 1),
                        List.of("&7Drop a block here or", "&7Shift-Click from inventory.")));
            } else {
                inventory.setItem(slot, MessageUtil.createItem(mat,
                        "&d" + MessageUtil.formatMaterialName(mat),
                        List.of("&7Included in custom " + (st.blacklistMode ? "blacklist" : "whitelist"), "", "&cRight-Click: &7Remove")));
            }
        }

        String builtMask = st.buildMaskString();
        inventory.setItem(36, MessageUtil.createItem(Material.ARROW, "&e&lBack to Hub"));

        inventory.setItem(38, MessageUtil.createItem(Material.PAPER,
                "&d&lActive Mask Summary",
                List.of(
                        builtMask.isEmpty() ? "&c(No mask rules selected)" : "&f" + builtMask,
                        "",
                        "&7Last Applied: &b" + (st.lastAppliedSummary.isEmpty() ? "None" : st.lastAppliedSummary)
                )));

        inventory.setItem(40, MessageUtil.createItem(Material.EMERALD_BLOCK,
                "&a&lApply as Global Mask (//gmask)",
                List.of("&7Applies this mask to your", "&7WorldEdit LocalSession.", "&7Mask: &f" + (builtMask.isEmpty() ? "<none>" : builtMask))));

        inventory.setItem(42, MessageUtil.createItem(Material.BLAZE_ROD,
                "&3&lApply to Active Brush (//mask)",
                List.of("&7Applies this mask to the", "&7brush on your held item.", "&7Mask: &f" + (builtMask.isEmpty() ? "<none>" : builtMask))));

        inventory.setItem(44, MessageUtil.createItem(Material.BARRIER,
                "&c&lClear Mask",
                List.of("&7Clears global & brush masks", "&7and resets the builder.")));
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

        if (clickedInv != null && clickedInv.equals(clicker.getInventory())) {
            if (event.isShiftClick()) {
                event.setCancelled(true);
                ItemStack item = event.getCurrentItem();
                if (item != null && item.getType().isBlock() && !item.getType().isAir()) {
                    MaskState st = state();
                    for (int i = 0; i < st.customBlocks.length; i++) {
                        if (st.customBlocks[i] == null) {
                            st.customBlocks[i] = item.getType();
                            render();
                            return;
                        }
                    }
                    MessageUtil.send(clicker, prefix, "&cAll 7 custom mask slots are full.");
                }
            }
            return;
        }

        event.setCancelled(true);
        if (clickedInv == null || !clickedInv.equals(inventory)) {
            return;
        }

        MaskState st = state();
        int slot = event.getSlot();

        for (int i = 0; i < CUSTOM_SLOTS.length; i++) {
            if (slot == CUSTOM_SLOTS[i]) {
                ItemStack cursor = event.getCursor();
                if (cursor != null && !cursor.getType().isAir()) {
                    if (cursor.getType().isBlock()) {
                        st.customBlocks[i] = cursor.getType();
                        render();
                    } else {
                        MessageUtil.send(clicker, prefix, "&cOnly block materials can be added to a mask.");
                    }
                    return;
                }
                if (event.isRightClick() || event.isShiftClick()) {
                    st.customBlocks[i] = null;
                    render();
                }
                return;
            }
        }

        switch (slot) {
            case 10 -> {
                st.onlyAir = !st.onlyAir;
                if (st.onlyAir) st.excludeAir = false;
                render();
            }
            case 11 -> {
                st.excludeAir = !st.excludeAir;
                if (st.excludeAir) st.onlyAir = false;
                render();
            }
            case 13 -> handleDirectionalBlockSlot(clicker, event, true, st);
            case 15 -> handleDirectionalBlockSlot(clicker, event, false, st);
            case 16 -> {
                st.blacklistMode = !st.blacklistMode;
                render();
            }
            case 36 -> clicker.openInventory(new HubMenu(plugin, clicker).getInventory());
            case 40 -> {
                String maskStr = st.buildMaskString();
                if (maskStr.isEmpty()) {
                    MessageUtil.send(clicker, prefix, "&cSelect at least one mask option first.");
                    return;
                }
                try {
                    plugin.getWorldEditHook().applyGlobalMask(clicker, maskStr);
                    st.lastAppliedSummary = "Global: " + maskStr;
                    MessageUtil.send(clicker, prefix, "&aApplied global mask (//gmask): &f" + maskStr);
                    render();
                } catch (Exception e) {
                    MessageUtil.send(clicker, prefix, "&cFailed to apply global mask: &f" + e.getMessage());
                }
            }
            case 42 -> {
                String maskStr = st.buildMaskString();
                if (maskStr.isEmpty()) {
                    MessageUtil.send(clicker, prefix, "&cSelect at least one mask option first.");
                    return;
                }
                ItemStack held = clicker.getInventory().getItemInMainHand();
                if (held.getType().isAir()) {
                    MessageUtil.send(clicker, prefix, "&cHold your brush item in your main hand first.");
                    return;
                }
                try {
                    plugin.getWorldEditHook().applyBrushMask(clicker, held.getType(), maskStr);
                    st.lastAppliedSummary = "Brush: " + maskStr;
                    MessageUtil.send(clicker, prefix, "&aApplied brush mask (//mask) to &f"
                            + MessageUtil.formatMaterialName(held.getType()) + "&a: &f" + maskStr);
                    render();
                } catch (Exception e) {
                    MessageUtil.send(clicker, prefix, "&cFailed to apply brush mask: &f" + e.getMessage());
                }
            }
            case 44 -> {
                plugin.getWorldEditHook().clearMasks(clicker);
                st.reset();
                MessageUtil.send(clicker, prefix, "&eCleared global & brush masks.");
                render();
            }
            default -> {
            }
        }
    }

    private void handleDirectionalBlockSlot(Player clicker, InventoryClickEvent event, boolean above, MaskState st) {
        ItemStack cursor = event.getCursor();
        if (cursor != null && !cursor.getType().isAir() && cursor.getType().isBlock()) {
            if (above) st.aboveBlock = cursor.getType();
            else st.belowBlock = cursor.getType();
            render();
            return;
        }
        if (event.isRightClick()) {
            if (above) st.aboveBlock = null;
            else st.belowBlock = null;
            render();
            return;
        }
        plugin.getChatInputListener().awaitInput(clicker,
                "&bEnter block name for " + (above ? "above (>)" : "below (<)") + " mask (e.g. &fstone&b):",
                input -> {
                    Material mat = Material.matchMaterial(input.toUpperCase(Locale.ROOT));
                    if (mat == null || !mat.isBlock()) {
                        MessageUtil.send(clicker, plugin.getConfigManager().getPrefix(), "&cUnknown block: &f" + input);
                    } else {
                        if (above) st.aboveBlock = mat;
                        else st.belowBlock = mat;
                    }
                    clicker.openInventory(new MaskBuilderMenu(plugin, clicker).getInventory());
                });
    }

    private static class MaskState {
        boolean onlyAir = false;
        boolean excludeAir = false;
        Material aboveBlock = null;
        Material belowBlock = null;
        boolean blacklistMode = false;
        final Material[] customBlocks = new Material[7];
        String lastAppliedSummary = "";

        void reset() {
            onlyAir = false;
            excludeAir = false;
            aboveBlock = null;
            belowBlock = null;
            blacklistMode = false;
            for (int i = 0; i < customBlocks.length; i++) {
                customBlocks[i] = null;
            }
            lastAppliedSummary = "Cleared";
        }

        String buildMaskString() {
            List<String> parts = new ArrayList<>();
            if (onlyAir) parts.add("air");
            if (excludeAir) parts.add("!air");
            if (aboveBlock != null) parts.add(">" + aboveBlock.name().toLowerCase(Locale.ROOT));
            if (belowBlock != null) parts.add("<" + belowBlock.name().toLowerCase(Locale.ROOT));

            List<String> custom = new ArrayList<>();
            for (Material m : customBlocks) {
                if (m != null) {
                    custom.add(m.name().toLowerCase(Locale.ROOT));
                }
            }
            if (!custom.isEmpty()) {
                String joined = String.join(",", custom);
                parts.add(blacklistMode ? "![" + joined + "]" : joined);
            }
            return String.join(" ", parts);
        }
    }
}
