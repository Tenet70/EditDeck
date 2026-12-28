package com.editdeck.modules.brush;

import com.editdeck.gui.HubMenu;
import com.editdeck.gui.MenuHolder;
import com.editdeck.gui.MenuView;
import com.editdeck.modules.mask.MaskBuilderMenu;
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
 * Brush & Tool Designer GUI (/ed brush).
 */
public class BrushDesignerMenu implements MenuView {

    private static final Map<UUID, BrushState> STATES = new ConcurrentHashMap<>();

    private final EditDeckPlugin plugin;
    private final Player player;
    private final Inventory inventory;

    public BrushDesignerMenu(EditDeckPlugin plugin, Player player) {
        this.plugin = plugin;
        this.player = player;
        this.inventory = Bukkit.createInventory(new MenuHolder(this), 36,
                MessageUtil.color("&8&lEditDeck &7— &3Brush Designer"));
        render();
    }

    private BrushState state() {
        return STATES.computeIfAbsent(player.getUniqueId(), k -> new BrushState());
    }

    public void render() {
        ItemStack filler = MessageUtil.createItem(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < 36; i++) {
            inventory.setItem(i, filler);
        }

        BrushState st = state();
        String activePalette = plugin.getPaletteManager().buildPatternString(player.getUniqueId());
        String effectivePattern = st.customPattern != null ? st.customPattern
                : (!activePalette.isEmpty() ? activePalette : "stone");

        inventory.setItem(10, brushIcon(Material.SNOWBALL, "sphere", "Sphere Brush", st.brushType));
        inventory.setItem(11, brushIcon(Material.SLIME_BALL, "hollow_sphere", "Hollow Sphere Brush", st.brushType));
        inventory.setItem(12, brushIcon(Material.PISTON, "cylinder", "Cylinder Brush", st.brushType));
        inventory.setItem(13, brushIcon(Material.FEATHER, "smooth", "Smooth Brush", st.brushType));
        inventory.setItem(14, brushIcon(Material.SAND, "gravity", "Gravity Brush", st.brushType));

        inventory.setItem(16, MessageUtil.createItem(Material.COMPASS,
                "&b&lBrush Radius: &f" + (int) st.radius,
                List.of(
                        "&7Left-Click: &a+1 radius",
                        "&7Right-Click: &e-1 radius"
                )));

        inventory.setItem(20, MessageUtil.createItem(Material.PAINTING,
                "&6&lBrush Pattern",
                List.of(
                        "&7Current: &f" + effectivePattern,
                        "&7(Uses your Palette Builder mix",
                        "&7automatically unless overridden.)",
                        "",
                        "&aLeft-Click: &7Enter custom pattern in chat",
                        "&eRight-Click: &7Reset to Palette / stone"
                )));

        inventory.setItem(22, MessageUtil.createItem(Material.IRON_BARS,
                "&d&lBrush Mask: &f" + (st.mask != null ? st.mask : "None"),
                List.of(
                        "&aLeft-Click: &7Set mask in chat (e.g. &f#solid&7)",
                        "&eRight-Click: &7Clear mask"
                )));

        ItemStack held = player.getInventory().getItemInMainHand();
        String heldName = held.getType().isAir() ? "&c(Hold an item!)" : "&f" + MessageUtil.formatMaterialName(held.getType());
        inventory.setItem(24, MessageUtil.createItem(Material.LIME_CONCRETE,
                "&a&lBind Brush to Held Item",
                List.of(
                        "&7Held Item: " + heldName,
                        "&7Type: &f" + st.brushType,
                        "&7Radius: &f" + (int) st.radius,
                        "&7Pattern: &b" + effectivePattern,
                        "",
                        "&eClick to bind!"
                )));

        inventory.setItem(27, MessageUtil.createItem(Material.ARROW, "&e&lBack to Hub"));
        inventory.setItem(31, MessageUtil.createItem(Material.IRON_BARS, "&d&lOpen Mask Builder",
                List.of("&7Visually build global & brush", "&7masks without typing syntax.", "&eClick to open")));
    }

    private ItemStack brushIcon(Material mat, String key, String label, String selected) {
        boolean isSelected = key.equals(selected);
        return MessageUtil.createItem(mat,
                (isSelected ? "&a&l✔ " : "&7") + label,
                List.of(isSelected ? "&aCurrently selected" : "&eClick to select"));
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

        BrushState st = state();
        String prefix = plugin.getConfigManager().getPrefix();
        switch (event.getSlot()) {
            case 10 -> { st.brushType = "sphere"; render(); }
            case 11 -> { st.brushType = "hollow_sphere"; render(); }
            case 12 -> { st.brushType = "cylinder"; render(); }
            case 13 -> { st.brushType = "smooth"; render(); }
            case 14 -> { st.brushType = "gravity"; render(); }
            case 16 -> {
                if (event.isRightClick()) {
                    st.radius = Math.max(1, st.radius - 1);
                } else {
                    st.radius = Math.min(15, st.radius + 1);
                }
                render();
            }
            case 20 -> {
                if (event.isRightClick()) {
                    st.customPattern = null;
                    render();
                } else {
                    plugin.getChatInputListener().awaitInput(clicker,
                            "&bEnter brush pattern (e.g. &fstone,cobblestone&b):",
                            input -> {
                                st.customPattern = input;
                                clicker.openInventory(new BrushDesignerMenu(plugin, clicker).getInventory());
                            });
                }
            }
            case 22 -> {
                if (event.isRightClick()) {
                    st.mask = null;
                    render();
                } else {
                    plugin.getChatInputListener().awaitInput(clicker,
                            "&bEnter brush mask (e.g. &f#solid &bor &fstone&b):",
                            input -> {
                                st.mask = input;
                                clicker.openInventory(new BrushDesignerMenu(plugin, clicker).getInventory());
                            });
                }
            }
            case 24 -> {
                ItemStack held = clicker.getInventory().getItemInMainHand();
                if (held.getType().isAir()) {
                    MessageUtil.send(clicker, prefix, "&cHold a tool or item in your main hand first.");
                    return;
                }
                String activePalette = plugin.getPaletteManager().buildPatternString(clicker.getUniqueId());
                String pattern = st.customPattern != null ? st.customPattern
                        : (!activePalette.isEmpty() ? activePalette : "stone");
                try {
                    plugin.getWorldEditHook().bindBrush(clicker, held.getType(), st.brushType, pattern, st.radius, st.mask);
                    MessageUtil.send(clicker, prefix, "&aBound &f" + st.brushType + " &abrush (radius &f"
                            + (int) st.radius + "&a, pattern &f" + pattern + "&a) to &f"
                            + MessageUtil.formatMaterialName(held.getType()) + "&a!");
                    clicker.closeInventory();
                } catch (Exception e) {
                    MessageUtil.send(clicker, prefix, "&cFailed to bind brush: &f" + e.getMessage());
                }
            }
            case 27 -> clicker.openInventory(new HubMenu(plugin, clicker).getInventory());
            case 31 -> clicker.openInventory(new MaskBuilderMenu(plugin, clicker).getInventory());
            default -> {
            }
        }
    }

    private static class BrushState {
        String brushType = "sphere";
        double radius = 3;
        String customPattern = null;
        String mask = null;
    }
}
