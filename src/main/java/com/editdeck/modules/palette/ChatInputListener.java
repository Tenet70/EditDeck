package com.editdeck.modules.palette;

import com.editdeck.plugin.EditDeckPlugin;
import com.editdeck.util.MessageUtil;
import com.editdeck.util.SchedulerUtil;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Captures one-shot chat prompts (e.g., palette save name or //replace target mask).
 */
public class ChatInputListener implements Listener {

    private final EditDeckPlugin plugin;
    private final Map<UUID, Consumer<String>> pendingPrompts = new ConcurrentHashMap<>();

    public ChatInputListener(EditDeckPlugin plugin) {
        this.plugin = plugin;
    }

    public void awaitInput(Player player, String promptMessage, Consumer<String> callback) {
        pendingPrompts.put(player.getUniqueId(), callback);
        player.closeInventory();
        MessageUtil.send(player, plugin.getConfigManager().getPrefix(), promptMessage);
        MessageUtil.send(player, plugin.getConfigManager().getPrefix(), "&7(Type &ccancel &7in chat to abort.)");
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onAsyncChat(AsyncChatEvent event) {
        Player player = event.getPlayer();
        Consumer<String> callback = pendingPrompts.remove(player.getUniqueId());
        if (callback == null) {
            return;
        }
        event.setCancelled(true);
        String input = PlainTextComponentSerializer.plainText().serialize(event.message()).trim();

        SchedulerUtil.runEntity(plugin, player, () -> {
            if (input.equalsIgnoreCase("cancel")) {
                MessageUtil.send(player, plugin.getConfigManager().getPrefix(), "&eCancelled.");
                return;
            }
            callback.accept(input);
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        pendingPrompts.remove(event.getPlayer().getUniqueId());
    }
}
