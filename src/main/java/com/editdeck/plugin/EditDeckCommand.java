package com.editdeck.plugin;

import com.editdeck.gui.HubMenu;
import com.editdeck.modules.biome.BiomePainterMenu;
import com.editdeck.modules.brush.BrushDesignerMenu;
import com.editdeck.modules.clipboard.ClipboardMenu;
import com.editdeck.modules.counter.BlockCounterMenu;
import com.editdeck.modules.generator.GeneratorMenu;
import com.editdeck.modules.generator.TerrainMenu;
import com.editdeck.modules.gradient.GradientMenu;
import com.editdeck.modules.history.HistoryMenu;
import com.editdeck.modules.mask.MaskBuilderMenu;
import com.editdeck.modules.palette.PaletteBuilderMenu;
import com.editdeck.modules.schematic.SchematicBrowserMenu;
import com.editdeck.modules.selection.SavedRegionsMenu;
import com.editdeck.modules.selection.SelectionControlsMenu;
import com.editdeck.modules.selection.StackMoveMenu;
import com.editdeck.util.MessageUtil;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;

/**
 * Handles /editdeck (/ed, /wegui) and its module subcommands.
 */
public class EditDeckCommand implements CommandExecutor, TabCompleter {

    private static final List<String> SUBCOMMANDS = List.of(
            "palette", "gradient", "mask", "schem", "history", "count", "viewer",
            "brush", "clip", "biome", "sel", "stack", "regions", "gen", "terrain", "reload"
    );

    private final EditDeckPlugin plugin;

    public EditDeckCommand(EditDeckPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        ConfigManager cfg = plugin.getConfigManager();
        String prefix = cfg.getPrefix();

        if (args.length > 0 && args[0].equalsIgnoreCase("reload")) {
            if (!sender.hasPermission("editdeck.admin")) {
                MessageUtil.send(sender, prefix, "&cYou lack permission &feditdeck.admin&c.");
                return true;
            }
            plugin.reload();
            MessageUtil.send(sender, prefix, "&aConfiguration, palettes, regions, and schematic cache reloaded.");
            return true;
        }

        if (!(sender instanceof Player player)) {
            MessageUtil.send(sender, prefix, "&cOnly players can open EditDeck GUIs. Use &f/ed reload &cfrom console.");
            return true;
        }

        if (!player.hasPermission("editdeck.use")) {
            MessageUtil.send(player, prefix, "&cYou lack permission &feditdeck.use&c.");
            return true;
        }

        if (args.length == 0) {
            player.openInventory(new HubMenu(plugin, player).getInventory());
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "palette" -> {
                if (!cfg.isPaletteEnabled()) {
                    MessageUtil.send(player, prefix, "&cPattern & Palette Builder is disabled in config.");
                    return true;
                }
                if (!checkPerm(player, "editdeck.palette")) return true;
                player.openInventory(new PaletteBuilderMenu(plugin, player).getInventory());
            }
            case "schem", "schematic", "schematics" -> {
                if (!cfg.isSchematicEnabled()) {
                    MessageUtil.send(player, prefix, "&cSchematic Browser is disabled in config.");
                    return true;
                }
                if (!checkPerm(player, "editdeck.schem")) return true;
                player.openInventory(new SchematicBrowserMenu(plugin, player, 0).getInventory());
            }
            case "history", "undo" -> {
                if (!cfg.isHistoryEnabled()) {
                    MessageUtil.send(player, prefix, "&cEdit History Inspector is disabled in config.");
                    return true;
                }
                if (!checkPerm(player, "editdeck.history")) return true;
                player.openInventory(new HistoryMenu(plugin, player).getInventory());
            }
            case "count", "counter" -> {
                if (!cfg.isCounterEnabled()) {
                    MessageUtil.send(player, prefix, "&cSelection Block Counter is disabled in config.");
                    return true;
                }
                if (!checkPerm(player, "editdeck.count")) return true;
                BlockCounterMenu.openAsync(plugin, player);
            }
            case "viewer", "view" -> {
                boolean enabled = plugin.getSelectionViewerTask().toggleSelectionViewer(player);
                MessageUtil.send(player, prefix, enabled
                        ? "&aSelection Viewer enabled! Particle bounds will appear around your selection."
                        : "&eSelection Viewer disabled.");
            }
            case "brush" -> {
                if (!checkPerm(player, "editdeck.brush")) return true;
                player.openInventory(new BrushDesignerMenu(plugin, player).getInventory());
            }
            case "clip", "clipboard" -> {
                if (!checkPerm(player, "editdeck.clip")) return true;
                player.openInventory(new ClipboardMenu(plugin, player).getInventory());
            }
            case "biome" -> {
                if (!checkPerm(player, "editdeck.biome")) return true;
                player.openInventory(new BiomePainterMenu(plugin, player, 0, "").getInventory());
            }
            case "sel", "selection" -> {
                if (!checkPerm(player, "editdeck.sel")) return true;
                player.openInventory(new SelectionControlsMenu(plugin, player).getInventory());
            }
            case "stack", "move" -> {
                if (!player.hasPermission("editdeck.stack") && !player.hasPermission("editdeck.sel")) {
                    MessageUtil.send(player, prefix, "&cYou lack permission &feditdeck.stack&c.");
                    return true;
                }
                player.openInventory(new StackMoveMenu(plugin, player).getInventory());
            }
            case "regions", "region" -> {
                if (!checkPerm(player, "editdeck.sel")) return true;
                player.openInventory(new SavedRegionsMenu(plugin, player).getInventory());
            }
            case "gen", "generate" -> {
                if (!checkPerm(player, "editdeck.gen")) return true;
                player.openInventory(new GeneratorMenu(plugin, player).getInventory());
            }
            case "terrain", "nature" -> {
                if (!checkPerm(player, "editdeck.gen")) return true;
                player.openInventory(new TerrainMenu(plugin, player).getInventory());
            }
            case "gradient", "grad" -> {
                if (!checkPerm(player, "editdeck.gradient")) return true;
                player.openInventory(new GradientMenu(plugin, player).getInventory());
            }
            case "mask", "gmask" -> {
                if (!checkPerm(player, "editdeck.mask")) return true;
                player.openInventory(new MaskBuilderMenu(plugin, player).getInventory());
            }
            default -> MessageUtil.send(player, prefix,
                    "&eUsage: &f/" + label + " [palette|gradient|mask|schem|history|count|viewer|brush|clip|biome|sel|stack|regions|gen|terrain|reload]");
        }
        return true;
    }

    private boolean checkPerm(Player player, String perm) {
        if (!player.hasPermission(perm)) {
            MessageUtil.send(player, plugin.getConfigManager().getPrefix(), "&cYou lack permission &f" + perm + "&c.");
            return false;
        }
        return true;
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                                @NotNull String alias, @NotNull String[] args) {
        if (args.length == 1) {
            String partial = args[0].toLowerCase(Locale.ROOT);
            return SUBCOMMANDS.stream()
                    .filter(s -> s.startsWith(partial))
                    .filter(s -> !s.equals("reload") || sender.hasPermission("editdeck.admin"))
                    .toList();
        }
        return List.of();
    }
}
