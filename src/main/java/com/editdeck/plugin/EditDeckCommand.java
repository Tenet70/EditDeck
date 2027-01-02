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
import com.editdeck.modules.preview.GhostControlMenu;
import com.editdeck.modules.preview.GhostPreviewManager;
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
            "palette", "gradient", "mask", "schem", "preview", "history", "count", "viewer",
            "brush", "clip", "biome", "sel", "stack", "regions", "gen", "terrain", "sync", "reload"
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
            case "preview", "ghost" -> {
                if (!player.hasPermission("editdeck.schem") && !player.hasPermission("editdeck.clip")) {
                    MessageUtil.send(player, prefix, "&cYou lack permission &feditdeck.schem &cor &feditdeck.clip&c.");
                    return true;
                }
                GhostPreviewManager mgr = plugin.getGhostPreviewManager();
                if (args.length == 1) {
                    player.openInventory(new GhostControlMenu(plugin, player).getInventory());
                    return true;
                }
                String action = args[1].toLowerCase(Locale.ROOT);
                switch (action) {
                    case "cancel", "clear", "stop", "off" -> {
                        mgr.clearPreview(player.getUniqueId());
                        MessageUtil.send(player, prefix, "&eGhost preview cancelled.");
                    }
                    case "paste", "confirm" -> mgr.confirmPaste(player);
                    case "lock", "follow", "toggle" -> {
                        if (!mgr.hasActivePreview(player.getUniqueId())) {
                            MessageUtil.send(player, prefix, "&eNo active ghost preview.");
                            return true;
                        }
                        boolean locked = mgr.toggleLock(player);
                        MessageUtil.send(player, prefix, locked ? "&6Ghost preview LOCKED." : "&aGhost preview set to FOLLOW.");
                    }
                    case "rotate" -> mgr.rotate90(player);
                    case "flip" -> {
                        String axis = args.length >= 3 ? args[2] : "x";
                        mgr.flip(player, axis);
                    }
                    case "nudge" -> {
                        if (args.length < 3) {
                            MessageUtil.send(player, prefix, "&eUsage: &f/ed preview nudge <n|s|e|w|up|down> [amount]");
                            return true;
                        }
                        int amt = 1;
                        if (args.length >= 4) {
                            try {
                                amt = Math.max(1, Math.min(32, Integer.parseInt(args[3])));
                            } catch (NumberFormatException ignored) {
                            }
                        }
                        mgr.nudge(player, args[2], amt);
                    }
                    default -> player.openInventory(new GhostControlMenu(plugin, player).getInventory());
                }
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
            case "sync" -> {
                if (!plugin.getConfigManager().isProxyEnabled()) {
                    MessageUtil.send(player, prefix, "&cProxy bridge is disabled in config.yml.");
                    return true;
                }
                if (args.length < 2) {
                    MessageUtil.send(player, prefix, "&eUsage: &f/" + label + " sync <paletteName|reload>");
                    return true;
                }
                if (args[1].equalsIgnoreCase("reload")) {
                    if (!checkPerm(player, "editdeck.admin")) return true;
                    boolean sent = plugin.getProxyBridgeListener().sendReloadNetwork(player);
                    MessageUtil.send(player, prefix, sent
                            ? "&aSent network-wide reload request via proxy bridge."
                            : "&cProxy bridge is not registered.");
                    return true;
                }
                if (!checkPerm(player, "editdeck.palette")) return true;
                String paletteName = args[1];
                boolean sent = plugin.getProxyBridgeListener().sendPaletteSync(player, paletteName);
                MessageUtil.send(player, prefix, sent
                        ? "&aSynced active palette as &f" + paletteName + " &aacross the proxy network!"
                        : "&cYour active palette is empty or palette sync is disabled.");
            }
            default -> MessageUtil.send(player, prefix,
                    "&eUsage: &f/" + label + " [palette|gradient|mask|schem|preview|history|count|viewer|brush|clip|biome|sel|stack|regions|gen|terrain|sync|reload]");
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
