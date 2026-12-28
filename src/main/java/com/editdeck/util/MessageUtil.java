package com.editdeck.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Material;
import org.bukkit.command.CommandSender;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

/**
 * Utility methods for chat formatting, Adventure components, ItemStacks, and unit formatting.
 */
public final class MessageUtil {

    private static final LegacyComponentSerializer AMPERSAND = LegacyComponentSerializer.legacyAmpersand();

    private MessageUtil() {
    }

    public static Component color(String text) {
        if (text == null || text.isEmpty()) {
            return Component.empty();
        }
        return AMPERSAND.deserialize(text).decoration(TextDecoration.ITALIC, false);
    }

    public static List<Component> colorLines(List<String> lines) {
        List<Component> result = new ArrayList<>(lines.size());
        for (String line : lines) {
            result.add(color(line));
        }
        return result;
    }

    public static void send(CommandSender sender, String prefix, String message) {
        sender.sendMessage(AMPERSAND.deserialize(prefix + message));
    }

    public static ItemStack createItem(Material material, String name, String... loreLines) {
        return createItem(material, 1, name, List.of(loreLines));
    }

    public static ItemStack createItem(Material material, String name, List<String> loreLines) {
        return createItem(material, 1, name, loreLines);
    }

    public static ItemStack createItem(Material material, int amount, String name, List<String> loreLines) {
        Material safeMat = (material != null && material.isItem()) ? material : Material.BARRIER;
        ItemStack stack = new ItemStack(safeMat, Math.max(1, Math.min(64, amount)));
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.displayName(color(name));
            if (loreLines != null && !loreLines.isEmpty()) {
                meta.lore(colorLines(loreLines));
            }
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS, ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
            stack.setItemMeta(meta);
        }
        return stack;
    }

    public static String formatStacks(long count) {
        long stacks = count / 64;
        long rem = count % 64;
        if (stacks == 0) {
            return rem + " blocks";
        }
        if (rem == 0) {
            return stacks + (stacks == 1 ? " stack" : " stacks");
        }
        return stacks + (stacks == 1 ? " stack + " : " stacks + ") + rem;
    }

    public static String formatShulkers(long count) {
        double shulkers = count / 1728.0;
        if (shulkers < 0.01) {
            return "< 0.01 shulkers";
        }
        return String.format("%.2f shulkers (%d full)", shulkers, (long) Math.ceil(shulkers));
    }

    public static String formatFileSize(long bytes) {
        if (bytes < 1024) {
            return bytes + " B";
        }
        double kb = bytes / 1024.0;
        if (kb < 1024) {
            return String.format("%.1f KB", kb);
        }
        return String.format("%.2f MB", kb / 1024.0);
    }

    public static String formatMaterialName(Material material) {
        String raw = material.name().toLowerCase().replace('_', ' ');
        String[] parts = raw.split(" ");
        StringBuilder sb = new StringBuilder();
        for (String part : parts) {
            if (!part.isEmpty()) {
                if (!sb.isEmpty()) {
                    sb.append(' ');
                }
                sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
            }
        }
        return sb.toString();
    }
}
