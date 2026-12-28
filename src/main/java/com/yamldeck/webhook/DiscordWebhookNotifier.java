package com.yamldeck.webhook;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.bukkit.plugin.Plugin;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.logging.Logger;

/**
 * Sends asynchronous outbound notifications to a configured Discord channel webhook URL.
 */
public final class DiscordWebhookNotifier {

    private final Logger logger;
    private final HttpClient httpClient;
    private volatile String webhookUrl;

    public DiscordWebhookNotifier(Plugin plugin, String webhookUrl) {
        this.logger = plugin.getLogger();
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
        setWebhookUrl(webhookUrl);
    }

    public void setWebhookUrl(String webhookUrl) {
        if (webhookUrl == null || webhookUrl.isBlank()) {
            this.webhookUrl = "";
            return;
        }
        String trimmed = webhookUrl.trim();
        if (!trimmed.startsWith("https://")) {
            logger.warning("Ignoring discord.notify-webhook-url because it must use https://");
            this.webhookUrl = "";
            return;
        }
        this.webhookUrl = trimmed;
    }

    public boolean isConfigured() {
        return !webhookUrl.isEmpty();
    }

    /**
     * Posts a formatted embed to Discord asynchronously.
     */
    public void notifyConfigAction(String actor, String pluginName, String action, String details, int colorRgb) {
        String url = this.webhookUrl;
        if (url.isEmpty()) {
            return;
        }

        JsonObject embed = new JsonObject();
        embed.addProperty("title", "YamlDeck • " + action);
        embed.addProperty("description",
                "**Plugin:** `" + pluginName + "`\n"
                        + "**Actor:** " + actor + "\n"
                        + (details != null && !details.isBlank() ? "**Details:** " + details : ""));
        embed.addProperty("color", colorRgb);
        embed.addProperty("timestamp", Instant.now().toString());

        JsonArray embeds = new JsonArray();
        embeds.add(embed);

        JsonObject payload = new JsonObject();
        payload.addProperty("username", "YamlDeck");
        payload.add("embeds", embeds);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(8))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(payload.toString()))
                .build();

        httpClient.sendAsync(request, HttpResponse.BodyHandlers.discarding())
                .thenAccept(res -> {
                    if (res.statusCode() < 200 || res.statusCode() >= 300) {
                        logger.warning("Discord webhook returned HTTP " + res.statusCode());
                    }
                })
                .exceptionally(ex -> {
                    logger.warning("Failed to send Discord webhook notification: " + ex.getMessage());
                    return null;
                });
    }
}
