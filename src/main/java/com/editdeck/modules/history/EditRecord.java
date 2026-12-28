package com.editdeck.modules.history;

/**
 * In-memory snapshot of a WorldEdit EditSession operation.
 */
public record EditRecord(
        long timestampMillis,
        String worldName,
        String boundsText,
        double centerX,
        double centerY,
        double centerZ,
        long approximateBlocks,
        String actionSummary
) {
}
