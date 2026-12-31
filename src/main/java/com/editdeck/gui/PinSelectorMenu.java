package com.editdeck.gui;

import com.editdeck.plugin.EditDeckPlugin;
import com.editdeck.plugin.PlayerDataManager;
import com.editdeck.util.MessageUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/**
 * Compact selector GUI allowing players to pin/unpin quick actions in the Hub.
 */
public class PinSelectorMenu implements MenuView {

    private final EditDeckPlugin plugin;
    private final Player player;
    private final Inventory inventory;

    public PinSelectorMenu(EditDeckPlugin plugin, Player player) {
        this.plugin = plugin;
        this.player = player;
        this.inventory = Bukkit.createInventory(new MenuHolder(this), 36,
                MessageUtil.color("&8&lEditDeck &7— &eCustomize Pins"));
        render();
    }

    public void render() {
        ItemStack filler = MessageUtil.createItem(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < 36; i++) {
            inventory.setItem(i, filler);
        }

        List<String> pinned = plugin.getPlayerDataManager().getPinnedActions(player.getUniqueId());
        int[] slots = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21};
        List<String> all = PlayerDataManager.ALL_SUPPORTED_ACTIONS;
        for (int i = 0; i < all.size() && i < slots.length; i++) {
            String actionId = all.get(i);
            boolean isPinned = pinned.contains(actionId);
            HubMenu.QuickActionMeta meta = HubMenu.metaFor(actionId);
            inventory.setItem(slots[i], MessageUtil.createItem(
                    isPinned ? meta.material() : Material.GRAY_DYE,
                    (isPinned ? "&a&l[PINNED] " : "&7") + meta.label(),
                    List.of(
                            "&7" + meta.description(),
                            "",
                            isPinned ? "&cClick to unpin" : "&aClick to pin &7(" + pinned.size() + "/" + PlayerDataManager.MAX_PINS + ")"
                    )
            ));
        }

        inventory.setItem(27, MessageUtil.createItem(Material.ARROW, "&e&lBack to Hub"));
        inventory.setItem(31, MessageUtil.createItem(Material.BARRIER, "&c&lReset to Defaults",
                List.of("&7Restores the default quick-action pins.")));
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    @Override
    public void handleClick(InventoryClickEvent event) {
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player clicker)) {
            return;
        }
        if (!event.getInventory().equals(event.getClickedInventory())) {
            return;
        }

        int slot = event.getSlot();
        String prefix = plugin.getConfigManager().getPrefix();
        if (slot == 27) {
            clicker.openInventory(new HubMenu(plugin, clicker).getInventory());
            return;
        }
        if (slot == 31) {
            plugin.getPlayerDataManager().resetPins(clicker.getUniqueId());
            MessageUtil.send(clicker, prefix, "&aReset pinned quick-actions to defaults.");
            render();
            return;
        }

        int[] slots = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21};
        List<String> all = PlayerDataManager.ALL_SUPPORTED_ACTIONS;
        for (int i = 0; i < all.size() && i < slots.length; i++) {
            if (slots[i] == slot) {
                String actionId = all.get(i);
                boolean wasPinned = plugin.getPlayerDataManager().isPinned(clicker.getUniqueId(), actionId);
                boolean nowPinned = plugin.getPlayerDataManager().togglePin(clicker.getUniqueId(), actionId);
                if (!wasPinned && !nowPinned) {
                    MessageUtil.send(clicker, prefix, "&cYou can pin at most " + PlayerDataManager.MAX_PINS + " actions.");
                }
                render();
                return;
            }
        }
    }
}
