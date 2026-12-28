package com.editdeck.modules.survival;

import com.editdeck.plugin.ConfigManager;
import com.editdeck.plugin.EditDeckPlugin;
import com.editdeck.util.MessageUtil;
import com.editdeck.util.VaultHook;
import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.extent.clipboard.Clipboard;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.regions.Region;
import com.sk89q.worldedit.world.block.BlockState;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Enforces Survival-Safe / Economy Build Mode checks and deductions before WorldEdit operations.
 */
public class SurvivalBuildService {

    private final EditDeckPlugin plugin;

    public SurvivalBuildService(EditDeckPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean isActiveFor(Player player) {
        ConfigManager cfg = plugin.getConfigManager();
        if (!cfg.isSurvivalModeEnabled()) {
            return false;
        }
        String bypass = cfg.getSurvivalBypassPermission();
        return bypass == null || bypass.isBlank() || !player.hasPermission(bypass);
    }

    /**
     * Checks and deducts required blocks and/or Vault currency for the given block requirements.
     *
     * @return true if the edit may proceed, false if cancelled due to missing blocks or funds.
     */
    public boolean checkAndCharge(Player player, Map<Material, Integer> requiredBlocks) {
        if (!isActiveFor(player)) {
            return true;
        }

        ConfigManager cfg = plugin.getConfigManager();
        String prefix = cfg.getPrefix();
        String mode = cfg.getSurvivalModeType();
        boolean checkInventory = mode.equals("INVENTORY") || mode.equals("BOTH");
        boolean checkEconomy = mode.equals("ECONOMY") || mode.equals("BOTH");

        Map<Material, Integer> nonAir = new EnumMap<>(Material.class);
        long totalBlocks = 0;
        for (Map.Entry<Material, Integer> e : requiredBlocks.entrySet()) {
            Material mat = e.getKey();
            int qty = e.getValue();
            if (mat != null && !mat.isAir() && mat.isItem() && qty > 0) {
                nonAir.merge(mat, qty, Integer::sum);
                totalBlocks += qty;
            }
        }

        if (totalBlocks <= 0) {
            return true;
        }

        if (checkInventory) {
            List<String> missing = new ArrayList<>();
            for (Map.Entry<Material, Integer> e : nonAir.entrySet()) {
                int have = countInInventory(player, e.getKey());
                if (have < e.getValue()) {
                    missing.add(MessageUtil.formatMaterialName(e.getKey()) + " x" + (e.getValue() - have));
                }
            }
            if (!missing.isEmpty()) {
                MessageUtil.send(player, prefix, "&cMissing required blocks: &f" + String.join(", ", missing));
                return false;
            }
        }

        double totalCost = totalBlocks * cfg.getSurvivalCostPerBlock();
        VaultHook vault = plugin.getVaultHook();
        if (checkEconomy && totalCost > 0) {
            if (!vault.isAvailable()) {
                MessageUtil.send(player, prefix, "&cSurvival Economy mode is enabled, but Vault economy is unavailable.");
                return false;
            }
            double balance = vault.getEconomy().getBalance(player);
            if (balance < totalCost) {
                String sym = cfg.getCurrencySymbol();
                MessageUtil.send(player, prefix, "&cInsufficient funds! Need &f"
                        + vault.formatCurrency(totalCost, sym)
                        + " &c(balance: &f" + vault.formatCurrency(balance, sym) + "&c).");
                return false;
            }
        }

        // Deduct inventory blocks
        if (checkInventory) {
            for (Map.Entry<Material, Integer> e : nonAir.entrySet()) {
                removeFromInventory(player, e.getKey(), e.getValue());
            }
        }

        // Deduct economy cost
        if (checkEconomy && totalCost > 0 && vault.isAvailable()) {
            vault.getEconomy().withdrawPlayer(player, totalCost);
        }

        return true;
    }

    public Map<Material, Integer> estimatePatternBlocks(String patternInput, long totalVolume) {
        Map<Material, Integer> result = new EnumMap<>(Material.class);
        if (patternInput == null || patternInput.isBlank() || totalVolume <= 0) {
            return result;
        }

        String[] parts = patternInput.split(",");
        List<Material> mats = new ArrayList<>();
        List<Double> weights = new ArrayList<>();
        double totalWeight = 0;

        for (String raw : parts) {
            String token = raw.trim();
            if (token.isEmpty()) continue;
            double weight = 1.0;
            int pctIdx = token.indexOf('%');
            if (pctIdx > 0) {
                try {
                    weight = Double.parseDouble(token.substring(0, pctIdx));
                    token = token.substring(pctIdx + 1);
                } catch (NumberFormatException ignored) {
                }
            }
            if (token.contains(":")) {
                token = token.substring(token.indexOf(':') + 1);
            }
            if (token.contains("[")) {
                token = token.substring(0, token.indexOf('['));
            }
            Material mat = Material.matchMaterial(token.toUpperCase(Locale.ROOT));
            if (mat != null && !mat.isAir() && mat.isItem()) {
                mats.add(mat);
                weights.add(Math.max(0.01, weight));
                totalWeight += Math.max(0.01, weight);
            }
        }

        if (mats.isEmpty() || totalWeight <= 0) {
            return result;
        }

        long remaining = totalVolume;
        for (int i = 0; i < mats.size(); i++) {
            long count = (i == mats.size() - 1)
                    ? remaining
                    : Math.round((weights.get(i) / totalWeight) * totalVolume);
            count = Math.max(0, Math.min(remaining, count));
            remaining -= count;
            if (count > 0) {
                result.merge(mats.get(i), (int) Math.min(Integer.MAX_VALUE, count), Integer::sum);
            }
        }
        return result;
    }

    public Map<Material, Integer> countClipboardBlocks(Player player, boolean ignoreAir) {
        Map<Material, Integer> counts = new EnumMap<>(Material.class);
        try {
            Clipboard clipboard = plugin.getWorldEditHook().getSession(player).getClipboard().getClipboard();
            for (BlockVector3 vec : clipboard.getRegion()) {
                BlockState state = clipboard.getBlock(vec);
                if (ignoreAir && state.getBlockType().getMaterial().isAir()) {
                    continue;
                }
                Material mat = BukkitAdapter.adapt(state.getBlockType());
                if (mat != null && !mat.isAir() && mat.isItem()) {
                    counts.merge(mat, 1, Integer::sum);
                }
            }
        } catch (Exception ignored) {
        }
        return counts;
    }

    public long estimateShapeVolume(Player player, String shape, double radius, int height, boolean filled) {
        switch (shape.toLowerCase(Locale.ROOT)) {
            case "sphere" -> {
                double r = Math.max(1, radius);
                return Math.max(1L, Math.round(filled
                        ? (4.0 / 3.0) * Math.PI * r * r * r
                        : 4.0 * Math.PI * r * r));
            }
            case "cylinder" -> {
                double r = Math.max(1, radius);
                int h = Math.max(1, height);
                return Math.max(1L, Math.round(filled
                        ? Math.PI * r * r * h
                        : 2.0 * Math.PI * r * h));
            }
            case "pyramid" -> {
                int s = (int) Math.max(1, radius);
                return Math.max(1L, (long) s * s * s / 3L);
            }
            case "walls", "faces" -> {
                Optional<Region> regOpt = plugin.getWorldEditHook().getSelection(player);
                if (regOpt.isEmpty()) return 0L;
                Region r = regOpt.get();
                long w = r.getWidth();
                long h = r.getHeight();
                long l = r.getLength();
                long walls = 2L * (w + l) * h;
                return shape.equalsIgnoreCase("faces") ? walls + 2L * w * l : walls;
            }
            default -> {
                return 0L;
            }
        }
    }

    private int countInInventory(Player player, Material material) {
        int total = 0;
        for (ItemStack item : player.getInventory().getStorageContents()) {
            if (item != null && item.getType() == material) {
                total += item.getAmount();
            }
        }
        return total;
    }

    private void removeFromInventory(Player player, Material material, int amount) {
        int remaining = amount;
        ItemStack[] contents = player.getInventory().getStorageContents();
        for (int i = 0; i < contents.length && remaining > 0; i++) {
            ItemStack item = contents[i];
            if (item != null && item.getType() == material) {
                int take = Math.min(remaining, item.getAmount());
                remaining -= take;
                if (take >= item.getAmount()) {
                    contents[i] = null;
                } else {
                    item.setAmount(item.getAmount() - take);
                }
            }
        }
        player.getInventory().setStorageContents(contents);
    }
}
