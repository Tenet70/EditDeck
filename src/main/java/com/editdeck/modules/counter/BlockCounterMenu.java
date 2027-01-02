package com.editdeck.modules.counter;

import com.editdeck.gui.GuiTheme;
import com.editdeck.gui.HubMenu;
import com.editdeck.gui.MenuHolder;
import com.editdeck.gui.MenuView;
import com.editdeck.plugin.ConfigManager;
import com.editdeck.plugin.EditDeckPlugin;
import com.editdeck.util.MessageUtil;
import com.editdeck.util.SchedulerUtil;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.regions.Region;
import org.bukkit.Bukkit;
import org.bukkit.ChunkSnapshot;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Module 4: Selection Block Counter & Cost Estimator GUI.
 */
public class BlockCounterMenu implements MenuView {

    private static final int PAGE_SIZE = 45;

    private final EditDeckPlugin plugin;
    private final Player player;
    private final List<BlockCountEntry> entries;
    private final long totalBlocks;
    private final double totalCost;
    private final Inventory inventory;
    private int page = 0;

    public BlockCounterMenu(EditDeckPlugin plugin, Player player, List<BlockCountEntry> entries,
                            long totalBlocks, double totalCost) {
        this.plugin = plugin;
        this.player = player;
        this.entries = entries;
        this.totalBlocks = totalBlocks;
        this.totalCost = totalCost;
        this.inventory = Bukkit.createInventory(new MenuHolder(this), 54,
                GuiTheme.title("Block Counter"));
        render();
    }

    public static void openAsync(EditDeckPlugin plugin, Player player) {
        String prefix = plugin.getConfigManager().getPrefix();
        Optional<Region> regionOpt = plugin.getWorldEditHook().getSelection(player);
        if (regionOpt.isEmpty()) {
            MessageUtil.send(player, prefix, "&cNo active WorldEdit selection found. Use &f//wand &cfirst.");
            return;
        }

        Region region = regionOpt.get().clone();
        long volume = region.getVolume();
        long maxVolume = plugin.getConfigManager().getMaxScanVolume();
        if (volume > maxVolume) {
            MessageUtil.send(player, prefix, "&cSelection too large (&f" + String.format("%,d", volume)
                    + " &cblocks). Max allowed: &f" + String.format("%,d", maxVolume) + "&c.");
            return;
        }

        World world = player.getWorld();
        int minY = world.getMinHeight();
        int maxY = world.getMaxHeight() - 1;

        BlockVector3 min = region.getMinimumPoint();
        BlockVector3 max = region.getMaximumPoint();
        int minCx = min.x() >> 4;
        int maxCx = max.x() >> 4;
        int minCz = min.z() >> 4;
        int maxCz = max.z() >> 4;

        MessageUtil.send(player, prefix, "&7Counting blocks in selection (&f" + String.format("%,d", volume) + " &7blocks)...");

        Map<Long, ChunkSnapshot> snapshots = new ConcurrentHashMap<>();
        List<CompletableFuture<Void>> captures = new ArrayList<>();
        for (int cx = minCx; cx <= maxCx; cx++) {
            for (int cz = minCz; cz <= maxCz; cz++) {
                int chunkX = cx;
                int chunkZ = cz;
                CompletableFuture<Void> capture = new CompletableFuture<>();
                captures.add(capture);
                Location chunkLocation = new Location(world, chunkX * 16.0 + 8.0, minY, chunkZ * 16.0 + 8.0);
                try {
                    SchedulerUtil.runRegion(plugin, chunkLocation, () -> {
                        try {
                            snapshots.put(chunkKey(chunkX, chunkZ),
                                    world.getChunkAt(chunkX, chunkZ).getChunkSnapshot(false, false, false));
                            capture.complete(null);
                        } catch (RuntimeException e) {
                            capture.completeExceptionally(e);
                        }
                    });
                } catch (RuntimeException e) {
                    capture.completeExceptionally(e);
                }
            }
        }

        CompletableFuture.allOf(captures.toArray(CompletableFuture<?>[]::new))
                .whenComplete((ignored, failure) -> {
                    if (failure != null) {
                        plugin.getLogger().warning("Failed to capture chunks for block counter: " + failure.getMessage());
                        SchedulerUtil.runEntity(plugin, player, () -> {
                            if (player.isOnline()) {
                                MessageUtil.send(player, prefix, "&cCould not safely read all chunks in that selection.");
                            }
                        });
                        return;
                    }
                    countSnapshots(plugin, player, prefix, region, snapshots, minY, maxY);
                });
    }

    private static void countSnapshots(EditDeckPlugin plugin, Player player, String prefix, Region region,
                                       Map<Long, ChunkSnapshot> snapshots, int minY, int maxY) {
        SchedulerUtil.runAsync(plugin, () -> {
            Map<Material, Long> counts = new EnumMap<>(Material.class);
            long nonAirTotal = 0L;

            for (BlockVector3 vec : region) {
                int y = vec.y();
                if (y < minY || y > maxY) {
                    continue;
                }
                int x = vec.x();
                int z = vec.z();
                ChunkSnapshot snap = snapshots.get(chunkKey(x >> 4, z >> 4));
                if (snap == null) {
                    continue;
                }
                Material mat = snap.getBlockType(x & 15, y, z & 15);
                if (!mat.isAir()) {
                    nonAirTotal++;
                }
                counts.merge(mat, 1L, Long::sum);
            }

            ConfigManager cfg = plugin.getConfigManager();
            boolean useVault = cfg.isVaultEnabled();
            List<BlockCountEntry> sorted = new ArrayList<>(counts.size());
            double totalCost = 0.0;

            for (Map.Entry<Material, Long> e : counts.entrySet()) {
                Material mat = e.getKey();
                long cnt = e.getValue();
                double cost = (useVault && !mat.isAir()) ? cnt * cfg.getPriceForMaterial(mat) : 0.0;
                totalCost += cost;
                sorted.add(new BlockCountEntry(mat, cnt, cost));
            }

            sorted.sort(Comparator.comparingLong(BlockCountEntry::count).reversed());

            final long finalTotal = nonAirTotal;
            final double finalCost = totalCost;
            SchedulerUtil.runEntity(plugin, player, () -> {
                if (player.isOnline()) {
                    player.openInventory(new BlockCounterMenu(plugin, player, sorted, finalTotal, finalCost).getInventory());
                }
            });
        });
    }

    private static long chunkKey(int cx, int cz) {
        return (((long) cx) << 32) | (cz & 0xffffffffL);
    }

    public void render() {
        inventory.clear();
        int totalPages = Math.max(1, (int) Math.ceil(entries.size() / (double) PAGE_SIZE));
        if (page >= totalPages) {
            page = totalPages - 1;
        }

        int start = page * PAGE_SIZE;
        int end = Math.min(entries.size(), start + PAGE_SIZE);

        ConfigManager cfg = plugin.getConfigManager();
        boolean showCost = cfg.isVaultEnabled();

        for (int i = start; i < end; i++) {
            BlockCountEntry entry = entries.get(i);
            Material mat = entry.material();
            List<String> lore = new ArrayList<>();
            lore.add("&7Count: &b" + String.format("%,d", entry.count()));
            lore.add("&7Stacks: &f" + MessageUtil.formatStacks(entry.count()));
            lore.add("&7Shulkers: &f" + MessageUtil.formatShulkers(entry.count()));
            if (showCost && !mat.isAir()) {
                lore.add("&7Est. Cost: &a" + plugin.getVaultHook().formatCurrency(entry.estimatedCost(), cfg.getCurrencySymbol()));
            }

            Material displayMat = mat.isItem() ? mat : Material.BARRIER;
            inventory.setItem(i - start, MessageUtil.createItem(
                    displayMat,
                    "&f&l" + MessageUtil.formatMaterialName(mat),
                    lore
            ));
        }

        ItemStack filler = GuiTheme.borderPane();
        for (int i = 45; i < 54; i++) {
            inventory.setItem(i, filler);
        }

        inventory.setItem(45, GuiTheme.backItem("Hub"));
        inventory.setItem(53, GuiTheme.closeItem());

        if (page > 0) {
            inventory.setItem(48, MessageUtil.createItem(Material.SPECTRAL_ARROW, "&a&lPrevious Page",
                    List.of("&7Page " + page + " of " + totalPages)));
        }

        List<String> summaryLore = new ArrayList<>();
        summaryLore.add("&7Unique Block Types: &f" + entries.size());
        summaryLore.add("&7Non-Air Blocks: &b" + String.format("%,d", totalBlocks));
        if (showCost) {
            summaryLore.add("&7Total Est. Cost: &a" + plugin.getVaultHook().formatCurrency(totalCost, cfg.getCurrencySymbol()));
        }
        summaryLore.add("");
        summaryLore.add("&eClick: &7Export summary to chat");

        inventory.setItem(49, MessageUtil.createItem(Material.WRITABLE_BOOK, "&a&lExport to Chat", summaryLore));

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
        if (slot == 45) {
            clicker.openInventory(new HubMenu(plugin, clicker).getInventory());
        } else if (slot == 53) {
            clicker.closeInventory();
        } else if (slot == 48 && page > 0) {
            page--;
            render();
        } else if (slot == 49) {
            exportToChat(clicker);
            clicker.closeInventory();
        } else if (slot == 50) {
            page++;
            render();
        }
    }

    private void exportToChat(Player target) {
        ConfigManager cfg = plugin.getConfigManager();
        String prefix = cfg.getPrefix();
        MessageUtil.send(target, prefix, "&b&lSelection Block Summary &7(&f" + String.format("%,d", totalBlocks) + " &7non-air blocks):");

        int limit = Math.min(15, entries.size());
        for (int i = 0; i < limit; i++) {
            BlockCountEntry e = entries.get(i);
            String line = String.format("&7- &f%s&7: &b%,d &7(%s)",
                    MessageUtil.formatMaterialName(e.material()),
                    e.count(),
                    MessageUtil.formatStacks(e.count()));
            if (cfg.isVaultEnabled() && !e.material().isAir()) {
                line += " &a[" + plugin.getVaultHook().formatCurrency(e.estimatedCost(), cfg.getCurrencySymbol()) + "]";
            }
            MessageUtil.send(target, "", line);
        }
        if (entries.size() > limit) {
            MessageUtil.send(target, prefix, "&7...and &f" + (entries.size() - limit) + " &7more block types.");
        }
        if (cfg.isVaultEnabled()) {
            MessageUtil.send(target, prefix, "&aTotal Estimated Cost: &f"
                    + plugin.getVaultHook().formatCurrency(totalCost, cfg.getCurrencySymbol()));
        }
    }
}
