package com.editdeck.modules.schematic;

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

/**
 * Module 2: Paginated 54-slot Schematic Browser & Preview GUI.
 */
public class SchematicBrowserMenu implements MenuView {

    private static final int PAGE_SIZE = 45;

    private final EditDeckPlugin plugin;
    private final Player player;
    private final Inventory inventory;
    private int page;
    private List<SchematicInfo> pageItems = new ArrayList<>();

    public SchematicBrowserMenu(EditDeckPlugin plugin, Player player, int page) {
        this.plugin = plugin;
        this.player = player;
        this.page = Math.max(0, page);
        this.inventory = Bukkit.createInventory(new MenuHolder(this), 54,
                MessageUtil.color("&8&lEditDeck &7— &eSchematics"));
        render();
    }

    public void render() {
        inventory.clear();
        List<SchematicInfo> all = plugin.getSchematicService().getCachedSchematics();
        int totalPages = Math.max(1, (int) Math.ceil(all.size() / (double) PAGE_SIZE));
        if (page >= totalPages) {
            page = totalPages - 1;
        }

        int start = page * PAGE_SIZE;
        int end = Math.min(all.size(), start + PAGE_SIZE);
        pageItems = all.subList(start, end);

        for (int i = 0; i < pageItems.size(); i++) {
            SchematicInfo info = pageItems.get(i);
            List<String> lore = new ArrayList<>();
            lore.add("&7File: &f" + info.relativePath());
            lore.add("&7Size: &f" + MessageUtil.formatFileSize(info.fileSize()));
            if (info.volume() > 0) {
                lore.add("&7Dimensions: &f" + info.width() + " x " + info.height() + " x " + info.length());
                lore.add("&7Volume: &b" + String.format("%,d", info.volume()) + " blocks");
            } else {
                lore.add("&cMetadata unavailable");
            }
            lore.add("");
            lore.add("&aLeft-Click: &7Load into WorldEdit clipboard");
            lore.add("&eRight-Click: &7Toggle particle preview here");

            Material icon = info.relativePath().contains("/") ? Material.FILLED_MAP : Material.PAPER;
            inventory.setItem(i, MessageUtil.createItem(icon, "&e&l" + info.file().getName(), lore));
        }

        ItemStack filler = MessageUtil.createItem(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int i = 45; i < 54; i++) {
            inventory.setItem(i, filler);
        }

        inventory.setItem(45, MessageUtil.createItem(Material.ARROW, "&e&lBack to Hub"));

        if (page > 0) {
            inventory.setItem(48, MessageUtil.createItem(Material.SPECTRAL_ARROW, "&a&lPrevious Page",
                    List.of("&7Page " + page + " of " + totalPages)));
        }

        inventory.setItem(49, MessageUtil.createItem(Material.SUNFLOWER, "&b&lRefresh Schematics",
                List.of(
                        "&7Page &f" + (page + 1) + " &7/ &f" + totalPages,
                        "&7Total cached: &f" + all.size(),
                        "",
                        "&eClick to rescan schematics folder"
                )));

        if (page + 1 < totalPages) {
            inventory.setItem(50, MessageUtil.createItem(Material.SPECTRAL_ARROW, "&a&lNext Page",
                    List.of("&7Page " + (page + 2) + " of " + totalPages)));
        }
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

        int slot = event.getSlot();
        String prefix = plugin.getConfigManager().getPrefix();

        if (slot == 45) {
            clicker.openInventory(new HubMenu(plugin, clicker).getInventory());
            return;
        }
        if (slot == 48 && page > 0) {
            page--;
            render();
            return;
        }
        if (slot == 49) {
            MessageUtil.send(clicker, prefix, "&7Refreshing schematics cache asynchronously...");
            plugin.getSchematicService().refreshAsync(() -> {
                if (clicker.isOnline() && clicker.getOpenInventory().getTopInventory().equals(inventory)) {
                    render();
                }
                MessageUtil.send(clicker, prefix, "&aSchematics cache updated (&f"
                        + plugin.getSchematicService().getCachedCount() + " &afound).");
            });
            return;
        }
        if (slot == 50) {
            page++;
            render();
            return;
        }

        if (slot >= 0 && slot < pageItems.size()) {
            SchematicInfo chosen = pageItems.get(slot);
            if (event.isRightClick()) {
                if (chosen.volume() <= 0) {
                    MessageUtil.send(clicker, prefix, "&cCannot preview schematic without valid dimensions.");
                    return;
                }
                boolean enabled = plugin.getSelectionViewerTask().toggleSchematicPreview(
                        clicker,
                        chosen.relativePath(),
                        chosen.dimensionsVector(),
                        plugin.getConfigManager().getPreviewDurationSeconds()
                );
                MessageUtil.send(clicker, prefix, enabled
                        ? "&aParticle bounding-box preview enabled for &f" + chosen.file().getName() + "&a."
                        : "&eParticle preview disabled.");
            } else {
                plugin.getSchematicService().loadIntoClipboardAsync(clicker, chosen);
                clicker.closeInventory();
            }
        }
    }
}
