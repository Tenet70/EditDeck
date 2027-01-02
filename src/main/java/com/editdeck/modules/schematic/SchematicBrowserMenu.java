package com.editdeck.modules.schematic;

import com.editdeck.gui.GuiTheme;
import com.editdeck.gui.HubMenu;
import com.editdeck.gui.MenuHolder;
import com.editdeck.gui.MenuView;
import com.editdeck.plugin.EditDeckPlugin;
import com.editdeck.util.MessageUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Module 2: Paginated 54-slot Schematic Browser & Preview GUI with Search, Favorites & Tags.
 */
public class SchematicBrowserMenu implements MenuView {

    public enum FilterMode {
        ALL("All Schematics"),
        FAVORITES("Favorites Only"),
        TAG("Tag Filter");

        private final String label;

        FilterMode(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }

        public FilterMode next() {
            FilterMode[] vals = values();
            return vals[(ordinal() + 1) % vals.length];
        }
    }

    private static final int PAGE_SIZE = 45;
    private static final Map<UUID, BrowserState> STATES = new ConcurrentHashMap<>();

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
                GuiTheme.title("Schematics"));
        render();
    }

    private BrowserState state() {
        return STATES.computeIfAbsent(player.getUniqueId(), k -> new BrowserState());
    }

    public void render() {
        inventory.clear();
        BrowserState st = state();
        SchematicMetaManager metaMgr = plugin.getSchematicMetaManager();
        UUID uuid = player.getUniqueId();

        List<SchematicInfo> filtered = new ArrayList<>();
        for (SchematicInfo info : plugin.getSchematicService().getCachedSchematics()) {
            if (!st.searchQuery.isEmpty()
                    && !info.relativePath().toLowerCase(Locale.ROOT).contains(st.searchQuery.toLowerCase(Locale.ROOT))) {
                continue;
            }
            boolean fav = metaMgr.isFavorite(uuid, info.relativePath());
            String tag = metaMgr.getTag(uuid, info.relativePath());
            if (st.filterMode == FilterMode.FAVORITES && !fav) {
                continue;
            }
            if (st.filterMode == FilterMode.TAG && !st.activeTag.isEmpty()
                    && !tag.equalsIgnoreCase(st.activeTag)) {
                continue;
            }
            filtered.add(info);
        }

        int totalPages = Math.max(1, (int) Math.ceil(filtered.size() / (double) PAGE_SIZE));
        if (page >= totalPages) {
            page = totalPages - 1;
        }

        int start = page * PAGE_SIZE;
        int end = Math.min(filtered.size(), start + PAGE_SIZE);
        pageItems = filtered.subList(start, end);

        for (int i = 0; i < pageItems.size(); i++) {
            SchematicInfo info = pageItems.get(i);
            boolean fav = metaMgr.isFavorite(uuid, info.relativePath());
            String tag = metaMgr.getTag(uuid, info.relativePath());

            List<String> lore = new ArrayList<>();
            if (fav) {
                lore.add("&6★ Favorited");
            }
            if (!tag.isEmpty()) {
                lore.add("&dTag: &f#" + tag);
            }
            lore.add("&7File: &f" + info.relativePath());
            lore.add("&7Size: &f" + MessageUtil.formatFileSize(info.fileSize()));
            if (info.volume() > 0) {
                lore.add("&7Dimensions: &f" + info.width() + " x " + info.height() + " x " + info.length());
                lore.add("&7Volume: &b" + String.format("%,d", info.volume()) + " blocks");
            } else {
                lore.add("&cMetadata unavailable");
            }
            lore.add("");
            lore.add("&e▸ Left-Click &7to load into clipboard");
            lore.add("&e▸ Right-Click &7for Live Ghost Preview");
            lore.add("&6▸ Shift-Left &7to toggle Favorite ★");
            lore.add("&d▸ Shift-Right &7to assign / clear Tag");

            Material icon = info.relativePath().contains("/") ? Material.FILLED_MAP : Material.PAPER;
            String title = (fav ? "&6★ " : "&e&l") + info.file().getName();
            ItemStack item = MessageUtil.createItem(icon, title, lore);
            if (fav) {
                ItemMeta im = item.getItemMeta();
                if (im != null) {
                    im.addEnchant(Enchantment.UNBREAKING, 1, true);
                    im.addItemFlags(ItemFlag.HIDE_ENCHANTS);
                    item.setItemMeta(im);
                }
            }
            inventory.setItem(i, item);
        }

        ItemStack filler = GuiTheme.borderPane();
        for (int i = 45; i < 54; i++) {
            inventory.setItem(i, filler);
        }

        inventory.setItem(45, GuiTheme.backItem("Hub"));
        inventory.setItem(53, GuiTheme.closeItem());

        inventory.setItem(46, MessageUtil.createItem(Material.COMPASS,
                "&b&lSearch by Chat",
                List.of(
                        "&7Current Query: &f" + (st.searchQuery.isEmpty() ? "<none>" : st.searchQuery),
                        "",
                        "&aLeft-Click: &7Type search keyword",
                        "&cRight-Click: &7Clear search"
                )));

        inventory.setItem(47, MessageUtil.createItem(Material.HOPPER,
                "&6&lFilter: &f" + st.filterMode.getLabel(),
                List.of(
                        "&7Active Tag: &f" + (st.activeTag.isEmpty() ? "<any>" : "#" + st.activeTag),
                        "",
                        "&aLeft-Click: &7Cycle filter mode",
                        "&eRight-Click: &7Enter tag to filter"
                )));

        if (page > 0) {
            inventory.setItem(48, MessageUtil.createItem(Material.SPECTRAL_ARROW, "&a&lPrevious Page",
                    List.of("&7Page " + page + " of " + totalPages)));
        }

        inventory.setItem(49, MessageUtil.createItem(Material.SUNFLOWER, "&b&lRefresh Schematics",
                List.of(
                        "&7Page &f" + (page + 1) + " &7/ &f" + totalPages,
                        "&7Showing: &f" + filtered.size() + " &7/ &f" + plugin.getSchematicService().getCachedCount(),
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
        BrowserState st = state();

        if (slot == 45) {
            clicker.openInventory(new HubMenu(plugin, clicker).getInventory());
            return;
        }
        if (slot == 53) {
            clicker.closeInventory();
            return;
        }
        if (slot == 46) {
            if (event.isRightClick()) {
                st.searchQuery = "";
                page = 0;
                render();
            } else {
                plugin.getChatInputListener().awaitInput(clicker,
                        "&bEnter schematic search keyword (or &cclear &bto reset):",
                        input -> {
                            st.searchQuery = input.equalsIgnoreCase("clear") ? "" : input;
                            clicker.openInventory(new SchematicBrowserMenu(plugin, clicker, 0).getInventory());
                        });
            }
            return;
        }
        if (slot == 47) {
            if (event.isRightClick()) {
                plugin.getChatInputListener().awaitInput(clicker,
                        "&bEnter tag name to filter by (or &cclear &bfor any):",
                        input -> {
                            st.activeTag = input.equalsIgnoreCase("clear") ? "" : input;
                            st.filterMode = FilterMode.TAG;
                            clicker.openInventory(new SchematicBrowserMenu(plugin, clicker, 0).getInventory());
                        });
            } else {
                st.filterMode = st.filterMode.next();
                if (st.filterMode == FilterMode.TAG && st.activeTag.isEmpty()) {
                    List<String> tags = plugin.getSchematicMetaManager().getAllTags(clicker.getUniqueId());
                    if (!tags.isEmpty()) {
                        st.activeTag = tags.get(0);
                    }
                }
                page = 0;
                render();
            }
            return;
        }
        if (slot == 48 && page > 0) {
            page--;
            render();
            return;
        }
        if (slot == 49) {
            MessageUtil.send(clicker, prefix, "&7Refreshing schematics cache asynchronously...");
            plugin.getSchematicService().refreshAsync(clicker, () -> {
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
            if (event.isShiftClick() && event.isLeftClick()) {
                boolean fav = plugin.getSchematicMetaManager().toggleFavorite(clicker.getUniqueId(), chosen.relativePath());
                MessageUtil.send(clicker, prefix, fav
                        ? "&6★ Added &f" + chosen.file().getName() + " &6to favorites."
                        : "&eRemoved &f" + chosen.file().getName() + " &efrom favorites.");
                render();
                return;
            }
            if (event.isShiftClick() && event.isRightClick()) {
                plugin.getChatInputListener().awaitInput(clicker,
                        "&bEnter a short tag for &f" + chosen.file().getName() + " &b(or &cclear &bto remove):",
                        tag -> {
                            plugin.getSchematicMetaManager().setTag(clicker.getUniqueId(), chosen.relativePath(), tag);
                            MessageUtil.send(clicker, prefix, tag.equalsIgnoreCase("clear")
                                    ? "&eCleared tag for &f" + chosen.file().getName() + "&e."
                                    : "&aTagged &f" + chosen.file().getName() + " &awith &d#" + tag + "&a.");
                            clicker.openInventory(new SchematicBrowserMenu(plugin, clicker, page).getInventory());
                        });
                return;
            }
            if (event.isRightClick()) {
                plugin.getSchematicService().startGhostPreviewAsync(clicker, chosen);
                clicker.closeInventory();
            } else {
                plugin.getSchematicService().loadIntoClipboardAsync(clicker, chosen);
                clicker.closeInventory();
            }
        }
    }

    private static class BrowserState {
        String searchQuery = "";
        FilterMode filterMode = FilterMode.ALL;
        String activeTag = "";
    }
}
