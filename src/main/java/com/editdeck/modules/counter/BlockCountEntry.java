package com.editdeck.modules.counter;

import org.bukkit.Material;

/**
 * Aggregated count and estimated Vault cost for a single block type in a selection.
 */
public record BlockCountEntry(
        Material material,
        long count,
        double estimatedCost
) {
}
