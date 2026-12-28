package com.yamldeck.listener;

import com.yamldeck.gui.GuiManager;
import com.yamldeck.session.EditSession;
import com.yamldeck.session.PendingInput;
import com.yamldeck.util.ItemBuilder;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.List;

/**
 * Captures chat input when an admin is editing a string, exact number, or list entry.
 */
public final class ChatInputListener implements Listener {

    private final Plugin plugin;
    private final GuiManager guiManager;

    public ChatInputListener(Plugin plugin, GuiManager guiManager) {
        this.plugin = plugin;
        this.guiManager = guiManager;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onAsyncPlayerChat(AsyncPlayerChatEvent event) {
        Player player = event.getPlayer();
        PendingInput pending = guiManager.getPendingInput(player.getUniqueId());
        if (pending == null) {
            return;
        }

        event.setCancelled(true);
        String message = event.getMessage();

        Bukkit.getScheduler().runTask(plugin, () -> processInputOnMainThread(player, pending, message));
    }

    private void processInputOnMainThread(Player player, PendingInput pending, String message) {
        if (!player.isOnline()) {
            return;
        }

        EditSession session = pending.getSession();
        if (message.equalsIgnoreCase("cancel")) {
            guiManager.clearPendingInput(player.getUniqueId());
            player.sendMessage(ItemBuilder.color("&e[YamlDeck] Input cancelled."));
            reopenView(player, pending, session);
            return;
        }

        switch (pending.getType()) {
            case NUMBER -> {
                String trimmed = message.trim();
                try {
                    if (pending.isFloatingPoint()) {
                        double val = Double.parseDouble(trimmed);
                        if (Double.isNaN(val) || Double.isInfinite(val)) {
                            throw new NumberFormatException("Non-finite double");
                        }
                        session.getConfig().set(pending.getFullKeyPath(), val);
                    } else {
                        long val = Long.parseLong(trimmed);
                        if (val >= Integer.MIN_VALUE && val <= Integer.MAX_VALUE) {
                            session.getConfig().set(pending.getFullKeyPath(), (int) val);
                        } else {
                            session.getConfig().set(pending.getFullKeyPath(), val);
                        }
                    }
                    session.markDirty();
                    guiManager.clearPendingInput(player.getUniqueId());
                    player.sendMessage(ItemBuilder.color("&a[YamlDeck] Updated &f" + pending.getFullKeyPath() + "&a to &f" + trimmed + "&a."));
                    reopenView(player, pending, session);
                } catch (NumberFormatException e) {
                    player.sendMessage(ItemBuilder.color("&c[YamlDeck] Invalid number '" + trimmed + "'. Type a valid number or 'cancel':"));
                }
            }
            case STRING -> {
                session.getConfig().set(pending.getFullKeyPath(), message);
                session.markDirty();
                guiManager.clearPendingInput(player.getUniqueId());
                player.sendMessage(ItemBuilder.color("&a[YamlDeck] Updated &f" + pending.getFullKeyPath() + "&a."));
                reopenView(player, pending, session);
            }
            case LIST_ADD -> {
                List<String> list = new ArrayList<>(session.getConfig().getStringList(pending.getFullKeyPath()));
                list.add(message);
                session.getConfig().set(pending.getFullKeyPath(), list);
                session.markDirty();
                guiManager.clearPendingInput(player.getUniqueId());
                player.sendMessage(ItemBuilder.color("&a[YamlDeck] Added entry to &f" + pending.getFullKeyPath() + "&a."));
                reopenView(player, pending, session);
            }
        }
    }

    private void reopenView(Player player, PendingInput pending, EditSession session) {
        if (pending.getType() == PendingInput.InputType.LIST_ADD) {
            guiManager.openListEditor(player, session, pending.getFullKeyPath(), pending.getReturnPage());
        } else {
            session.setPage(pending.getReturnPage());
            guiManager.openYamlBrowser(player, session);
        }
    }
}
