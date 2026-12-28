package com.editdeck.hooks;

import com.editdeck.plugin.EditDeckPlugin;
import com.sk89q.worldedit.regions.Region;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

/**
 * Isolated PlaceholderAPI expansion registering %editdeck_*% placeholders.
 */
public class PlaceholderAPIHook {

    private final EditDeckExpansion expansion;

    public PlaceholderAPIHook(EditDeckPlugin plugin) {
        this.expansion = new EditDeckExpansion(plugin);
        this.expansion.register();
    }

    public void unregister() {
        if (expansion.isRegistered()) {
            expansion.unregister();
        }
    }

    private static class EditDeckExpansion extends PlaceholderExpansion {

        private final EditDeckPlugin plugin;

        EditDeckExpansion(EditDeckPlugin plugin) {
            this.plugin = plugin;
        }

        @Override
        public @NotNull String getIdentifier() {
            return "editdeck";
        }

        @Override
        public @NotNull String getAuthor() {
            return "EditDeck";
        }

        @Override
        public @NotNull String getVersion() {
            return plugin.getPluginMeta().getVersion();
        }

        @Override
        public boolean persist() {
            return true;
        }

        @Override
        public @Nullable String onRequest(OfflinePlayer offlinePlayer, @NotNull String params) {
            if (offlinePlayer == null) {
                return "";
            }
            return switch (params.toLowerCase()) {
                case "selection_volume" -> {
                    Player p = offlinePlayer.getPlayer();
                    if (p == null) yield "0";
                    Optional<Region> reg = plugin.getWorldEditHook().getSelection(p);
                    yield reg.map(r -> String.valueOf(r.getVolume())).orElse("0");
                }
                case "active_palette" -> {
                    String pattern = plugin.getPaletteManager().buildPatternString(offlinePlayer.getUniqueId());
                    yield pattern.isEmpty() ? "None" : pattern;
                }
                case "viewer_status" ->
                        plugin.getSelectionViewerTask().isSelectionViewerEnabled(offlinePlayer.getUniqueId()) ? "ON" : "OFF";
                case "history_count" ->
                        String.valueOf(plugin.getEditHistoryManager().getHistory(offlinePlayer.getUniqueId()).size());
                default -> null;
            };
        }
    }
}
