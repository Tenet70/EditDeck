package com.editdeck.modules.schematic;

import com.sk89q.worldedit.math.BlockVector3;

import java.io.File;

/**
 * Cached metadata for a schematic file.
 */
public record SchematicInfo(
        String relativePath,
        File file,
        long fileSize,
        int width,
        int height,
        int length,
        long volume,
        long lastModified
) {
    public BlockVector3 dimensionsVector() {
        return BlockVector3.at(Math.max(1, width), Math.max(1, height), Math.max(1, length));
    }
}
