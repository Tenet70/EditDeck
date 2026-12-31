package com.editdeck.modules.biome;

import com.editdeck.gui.GuiTheme;
import com.editdeck.gui.HubMenu;
import com.editdeck.gui.MenuHolder;
import com.editdeck.gui.MenuView;
import com.editdeck.plugin.EditDeckPlugin;
import com.editdeck.util.MessageUtil;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Registry;
import org.bukkit.block.Biome;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Biome Painter & Inspector GUI (/ed biome).
 */
public class BiomePainterMenu implements MenuView {

    private static final int PAGE_SIZE = 45;

    private final EditDeckPlugin plugin;
    private final Player player;
    private final Inventory inventory;
    private final String filter;
    private int page;
    private List<Biome> pageBiomes = new ArrayList<>();

    public BiomePainterMenu(EditDeckPlugin plugin, Player player, int page, String filter) {
        this.plugin = plugin;
        this.player = player;
        this.page = Math.max(0, page);
        this.filter = filter == null ? "" : filter.trim().toLowerCase(Locale.ROOT);
        this.inventory = Bukkit.createInventory(new MenuHolder(this), 54,
                GuiTheme.title("Biome Painter"));
        render();
    }

    public void render() {
        inventory.clear();

        Registry<Biome> registry = RegistryAccess.registryAccess().getRegistry(RegistryKey.BIOME);
        List<Biome> all = new ArrayList<>();
        for (Biome b : registry) {
            String key = b.getKey().getKey();
            if (filter.isEmpty() || key.toLowerCase(Locale.ROOT).contains(filter)) {
                all.add(b);
            }
        }
        all.sort(Comparator.comparing(b -> b.getKey().getKey()));

        int totalPages = Math.max(1, (int) Math.ceil(all.size() / (double) PAGE_SIZE));
        if (page >= totalPages) {
            page = totalPages - 1;
        }
        int start = page * PAGE_SIZE;
        int end = Math.min(all.size(), start + PAGE_SIZE);
        pageBiomes = all.subList(start, end);

        for (int i = 0; i < pageBiomes.size(); i++) {
            Biome b = pageBiomes.get(i);
            String key = b.getKey().getKey();
            Material icon = iconForBiome(key);
            inventory.setItem(i, MessageUtil.createItem(icon, "&a&l" + key, List.of(
                    "&7Namespace: &f" + b.getKey(),
                    "",
                    "&eClick: &7Apply &f//setbiome " + key + " &7to selection"
            )));
        }

        ItemStack filler = GuiTheme.borderPane();
        for (int i = 45; i < 54; i++) {
            inventory.setItem(i, filler);
        }

        inventory.setItem(45, GuiTheme.backItem("Hub"));
        inventory.setItem(53, GuiTheme.closeItem());

        Location loc = player.getLocation();
        Biome current = loc.getWorld().getBiome(loc);
        inventory.setItem(47, MessageUtil.createItem(Material.COMPASS, "&b&lCurrent Biome",
                List.of("&7At your location: &f" + current.getKey().getKey())));

        if (page > 0) {
            inventory.setItem(48, MessageUtil.createItem(Material.SPECTRAL_ARROW, "&a&lPrevious Page"));
        }

        inventory.setItem(49, MessageUtil.createItem(Material.OAK_SIGN,
                "&e&lSearch Biome" + (filter.isEmpty() ? "" : " &7(" + filter + ")"),
                List.of(
                        "&7Page &f" + (page + 1) + " &7/ &f" + totalPages,
                        "&aLeft-Click: &7Filter by name in chat",
                        "&eRight-Click: &7Clear filter"
                )));

        if (page + 1 < totalPages) {
            inventory.setItem(50, MessageUtil.createItem(Material.SPECTRAL_ARROW, "&a&lNext Page"));
        }
    }

    private Material iconForBiome(String key) {
        if (key.contains("nether") || key.contains("crimson") || key.contains("warped") || key.contains("basalt")) {
            return Material.NETHERRACK;
        }
        if (key.contains("end")) {
            return Material.END_STONE;
        }
        if (key.contains("ocean") || key.contains("river")) {
            return Material.WATER_BUCKET;
        }
        if (key.contains("desert") || key.contains("badlands") || key.contains("beach")) {
            return Material.SAND;
        }
        if (key.contains("snow") || key.contains("ice") || key.contains("frozen") || key.contains("grove")) {
            return Material.SNOW_BLOCK;
        }
        if (key.contains("cherry")) {
            return Material.CHERRY_LEAVES;
        }
        if (key.contains("jungle")) {
            return Material.JUNGLE_SAPLING;
        }
        if (key.contains("mushroom")) {
            return Material.RED_MUSHROOM_BLOCK;
        }
        return Material.GRASS_BLOCK;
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
        if (slot == 53) {
            clicker.closeInventory();
            return;
        }
        if (slot == 48 && page > 0) {
            page--;
            render();
            return;
        }
        if (slot == 49) {
            if (event.isRightClick()) {
                clicker.openInventory(new BiomePainterMenu(plugin, clicker, 0, "").getInventory());
            } else {
                plugin.getChatInputListener().awaitInput(clicker,
                        "&bEnter biome search filter (e.g. &fcherry &bor &focean&b):",
                        q -> clicker.openInventory(new BiomePainterMenu(plugin, clicker, 0, q).getInventory()));
            }
            return;
        }
        if (slot == 50) {
            page++;
            render();
            return;
        }

        if (slot >= 0 && slot < pageBiomes.size()) {
            Biome chosen = pageBiomes.get(slot);
            try {
                int blocks = plugin.getWorldEditHook().setSelectionBiome(clicker, chosen);
                plugin.getEditHistoryManager().recordManualEdit(clicker, "//setbiome " + chosen.getKey().getKey(), blocks);
                MessageUtil.send(clicker, prefix, "&aSet selection biome to &f" + chosen.getKey().getKey()
                        + " &a(&f" + String.format("%,d", blocks) + " &ablocks).");
                clicker.closeInventory();
            } catch (Exception e) {
                MessageUtil.send(clicker, prefix, "&cFailed to set biome: &f" + e.getMessage());
            }
        }
    }
}
