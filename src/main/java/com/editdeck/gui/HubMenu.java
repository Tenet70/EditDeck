package com.editdeck.gui;

import com.editdeck.modules.biome.BiomePainterMenu;
import com.editdeck.modules.brush.BrushDesignerMenu;
import com.editdeck.modules.clipboard.ClipboardMenu;
import com.editdeck.modules.counter.BlockCounterMenu;
import com.editdeck.modules.generator.GeneratorMenu;
import com.editdeck.modules.gradient.GradientMenu;
import com.editdeck.modules.history.HistoryMenu;
import com.editdeck.modules.mask.MaskBuilderMenu;
import com.editdeck.modules.palette.PaletteBuilderMenu;
import com.editdeck.modules.schematic.SchematicBrowserMenu;
import com.editdeck.modules.selection.SavedRegionsMenu;
import com.editdeck.modules.selection.SelectionControlsMenu;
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
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Main EditDeck Hub GUI (/editdeck).
 */
public class HubMenu implements MenuView {

    private final EditDeckPlugin plugin;
    private final Player player;
    private final Inventory inventory;

    public HubMenu(EditDeckPlugin plugin, Player player) {
        this.plugin = plugin;
        this.player = player;
        this.inventory = Bukkit.createInventory(new MenuHolder(this), 36, MessageUtil.color("&8&lEditDeck &7— &bHub"));
        render();
    }

    public void render() {
        ItemStack filler = MessageUtil.createItem(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < 36; i++) {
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

        // Bottom row: Website & YamlDeck bridge
        String url = cfg.getWebsiteUrl();
        if (url != null && !url.isBlank()) {
            inventory.setItem(31, MessageUtil.createItem(Material.NETHER_STAR, "&b&lEditDeck Suite",
                    List.of("&7Website: &b" + url, "&eClick to get clickable link in chat")));
        }

        if (Bukkit.getPluginManager().getPlugin("YamlDeck") != null && player.hasPermission("yamldeck.admin")) {
            inventory.setItem(35, MessageUtil.createItem(Material.WRITABLE_BOOK, "&d&lEdit Config (YamlDeck)",
                    List.of("&7Open YamlDeck to edit", "&7plugin configs in-game.", "&eClick to open /yd")));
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

        switch (event.getSlot()) {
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
            case 31 -> {
                String url = cfg.getWebsiteUrl();
                if (url != null && !url.isBlank()) {
                    Component msg = MessageUtil.color(prefix + "&7Visit: &b&n" + url)
                            .clickEvent(ClickEvent.openUrl(url))
                            .hoverEvent(HoverEvent.showText(MessageUtil.color("&bClick to open &f" + url)));
                    clicker.sendMessage(msg);
                    clicker.closeInventory();
                }
            }
            case 35 -> {
                if (Bukkit.getPluginManager().getPlugin("YamlDeck") != null && clicker.hasPermission("yamldeck.admin")) {
                    clicker.closeInventory();
                    clicker.performCommand("yd");
                }
            }
            default -> {
            }
        }
    }
}
