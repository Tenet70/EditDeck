package com.yamldeck.command;

import com.yamldeck.YamlDeckPlugin;
import com.yamldeck.gui.GuiManager;
import com.yamldeck.util.ItemBuilder;
import com.yamldeck.util.PathSecurity;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/**
 * Handles {@code /yamldeck} (and aliases {@code /yd}, {@code /cfgedit}, {@code /cgui}),
 * including {@code /cfgedit reload [plugin]}.
 */
public final class YamlDeckCommand implements CommandExecutor, TabCompleter {

    private final YamlDeckPlugin plugin;
    private final GuiManager guiManager;

    public YamlDeckCommand(YamlDeckPlugin plugin, GuiManager guiManager) {
        this.plugin = plugin;
        this.guiManager = guiManager;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("yamldeck.admin")) {
            sender.sendMessage(ItemBuilder.color("&cYou do not have permission to use YamlDeck."));
            return true;
        }

        if (args.length >= 1 && args[0].equalsIgnoreCase("reload")) {
            if (args.length == 1 || args[1].equalsIgnoreCase("YamlDeck")) {
                plugin.reloadPluginConfig();
                sender.sendMessage(ItemBuilder.color("&a[YamlDeck] Reloaded YamlDeck config.yml & webhook settings."));
                return true;
            }
            String targetName = args[1];
            Plugin target = findLoadedPlugin(targetName);
            if (target == null) {
                sender.sendMessage(ItemBuilder.color("&c[YamlDeck] Plugin '" + targetName + "' is not loaded."));
                return true;
            }
            if (PathSecurity.resolveSafePluginFile(target, "config.yml")
                    .filter(Files::isRegularFile)
                    .isEmpty()) {
                sender.sendMessage(ItemBuilder.color("&c[YamlDeck] Plugin '" + target.getName() + "' has no config.yml."));
                return true;
            }
            target.reloadConfig();
            guiManager.reloadActiveSessionsFor(target);
            if (plugin.getNotifier() != null) {
                plugin.getNotifier().notifyConfigAction(sender.getName(), target.getName(),
                        "Command Reload", "Reloaded via /" + label + " reload", 0x5865F2);
            }
            sender.sendMessage(ItemBuilder.color("&a[YamlDeck] Reloaded config.yml for &f" + target.getName() + "&a."));
            return true;
        }

        if (!(sender instanceof Player player)) {
            sender.sendMessage("[YamlDeck] Console usage: /" + label + " reload [plugin]");
            return true;
        }

        guiManager.clearPendingInput(player.getUniqueId());
        guiManager.openPluginSelector(player, 0);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission("yamldeck.admin")) {
            return List.of();
        }
        if (args.length == 1) {
            String prefix = args[0].toLowerCase();
            return "reload".startsWith(prefix) ? List.of("reload") : List.of();
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("reload")) {
            String prefix = args[1].toLowerCase();
            List<String> matches = new ArrayList<>();
            for (Plugin p : Bukkit.getPluginManager().getPlugins()) {
                if (p.getName().toLowerCase().startsWith(prefix)
                        && PathSecurity.resolveSafePluginFile(p, "config.yml").filter(Files::isRegularFile).isPresent()) {
                    matches.add(p.getName());
                }
            }
            return matches;
        }
        return List.of();
    }

    private static Plugin findLoadedPlugin(String name) {
        for (Plugin p : Bukkit.getPluginManager().getPlugins()) {
            if (p.getName().equalsIgnoreCase(name)) {
                return p;
            }
        }
        return null;
    }
}
