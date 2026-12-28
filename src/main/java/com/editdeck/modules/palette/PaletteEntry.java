package com.editdeck.modules.palette;

import org.bukkit.Material;

/**
 * Represents a single block material and its percentage weight in a palette.
 */
public class PaletteEntry {

    private final Material material;
    private int weight;

    public PaletteEntry(Material material, int weight) {
        this.material = material;
        this.weight = Math.max(5, Math.min(100, weight));
    }

    public Material getMaterial() {
        return material;
    }

    public int getWeight() {
        return weight;
    }

    public void setWeight(int weight) {
        this.weight = Math.max(5, Math.min(100, weight));
    }

    public void adjustWeight(int delta) {
        setWeight(this.weight + delta);
    }

    public String toWorldEditToken() {
        return weight + "%" + material.name().toLowerCase();
    }
}
