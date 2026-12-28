package com.yamldeck;

import com.yamldeck.command.YamlDeckCommand;
import com.yamldeck.gui.GuiManager;
import com.yamldeck.listener.ChatInputListener;
import com.yamldeck.listener.GuiListener;
import com.yamldeck.webhook.DiscordWebhookNotifier;
import com.yamldeck.webhook.WebhookServer;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.util.List;

/**
 * Main entrypoint for the YamlDeck plugin.
 */
public final class YamlDeckPlugin extends JavaPlugin {

    private GuiManager guiManager;
    private DiscordWebhookNotifier notifier;
    private WebhookServer webhookServer;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        this.guiManager = new GuiManager();
        this.notifier = new DiscordWebhookNotifier(this, getConfig().getString("discord.notify-webhook-url", ""));
        this.guiManager.setNotifier(this.notifier);
        this.webhookServer = new WebhookServer(this, this.guiManager, this.notifier);

        PluginCommand cmd = getCommand("yamldeck");
        if (cmd != null) {
            YamlDeckCommand executor = new YamlDeckCommand(this, guiManager);
            cmd.setExecutor(executor);
            cmd.setTabCompleter(executor);
        } else {
            getLogger().severe("Failed to register /cfgedit command from plugin.yml!");
        }

        getServer().getPluginManager().registerEvents(new GuiListener(guiManager), this);
        getServer().getPluginManager().registerEvents(new ChatInputListener(this, guiManager), this);

        configureWebhookServer();
    }

    @Override
    public void onDisable() {
        if (webhookServer != null) {
            webhookServer.stop();
        }
        if (guiManager != null) {
            getServer().getOnlinePlayers().forEach(p -> guiManager.clearPlayerState(p.getUniqueId()));
        }
    }

    public DiscordWebhookNotifier getNotifier() {
        return notifier;
    }

    /**
     * Reloads YamlDeck's own {@code config.yml} and reconfigures the Discord notifier and HTTP webhook server.
     */
    public void reloadPluginConfig() {
        reloadConfig();
        if (notifier != null) {
            notifier.setWebhookUrl(getConfig().getString("discord.notify-webhook-url", ""));
        }
        configureWebhookServer();
    }

    private void configureWebhookServer() {
        if (webhookServer == null) {
            return;
        }
        boolean enabled = getConfig().getBoolean("webhook.enabled", false);
        if (!enabled) {
            webhookServer.stop();
            return;
        }
        String bindAddress = getConfig().getString("webhook.bind-address", "0.0.0.0");
        int port = getConfig().getInt("webhook.port", 8765);
        String secret = getConfig().getString("webhook.secret", "");
        List<String> allowedPlugins = getConfig().getStringList("webhook.allowed-plugins");
        String publicKey = getConfig().getString("discord.public-key", "");

        try {
            webhookServer.start(bindAddress, port, secret, allowedPlugins, publicKey);
        } catch (IOException e) {
            getLogger().severe("Failed to start webhook HTTP server on " + bindAddress + ":" + port + " - " + e.getMessage());
        }
    }
}
