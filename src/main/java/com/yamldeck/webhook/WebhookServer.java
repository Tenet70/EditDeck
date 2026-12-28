package com.yamldeck.webhook;

import com.yamldeck.YamlDeckPlugin;
import com.yamldeck.gui.GuiManager;
import com.yamldeck.util.PathSecurity;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonSyntaxException;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Lightweight embedded HTTP webhook server (using JDK {@code jdk.httpserver})
 * supporting Bearer-authenticated JSON endpoints and native Ed25519-verified
 * Discord Interactions ({@code POST /discord}).
 */
public final class WebhookServer {

    private static final String DEFAULT_SECRET_PLACEHOLDER = "CHANGE_ME_TO_A_LONG_RANDOM_SECRET";
    private static final int MAX_BODY_BYTES = 64 * 1024;
    private static final byte[] ED25519_X509_PREFIX = HexFormat.of().parseHex("302a300506032b6570032100");
    private static final Gson GSON = new Gson();

    private final YamlDeckPlugin plugin;
    private final GuiManager guiManager;
    private final DiscordWebhookNotifier notifier;

    private HttpServer server;
    private ExecutorService executor;
    private String secret = "";
    private Set<String> allowedPlugins = Set.of();
    private PublicKey discordPublicKey;

    public WebhookServer(YamlDeckPlugin plugin, GuiManager guiManager, DiscordWebhookNotifier notifier) {
        this.plugin = plugin;
        this.guiManager = guiManager;
        this.notifier = notifier;
    }

    public synchronized void start(String bindAddress, int port, String secret,
                                   List<String> allowedPluginNames, String discordPublicKeyHex) throws IOException {
        stop();

        this.secret = secret == null ? "" : secret.trim();
        Set<String> allowed = new HashSet<>();
        if (allowedPluginNames != null) {
            for (String name : allowedPluginNames) {
                if (name != null && !name.isBlank()) {
                    allowed.add(name.trim().toLowerCase());
                }
            }
        }
        this.allowedPlugins = Set.copyOf(allowed);
        this.discordPublicKey = parseEd25519PublicKey(discordPublicKeyHex);

        this.executor = Executors.newFixedThreadPool(2, r -> {
            Thread t = new Thread(r, "YamlDeck-Webhook");
            t.setDaemon(true);
            return t;
        });

        this.server = HttpServer.create(new InetSocketAddress(bindAddress, port), 16);
        this.server.setExecutor(this.executor);
        this.server.createContext("/health", this::handleHealth);
        this.server.createContext("/webhook/get", this::handleGet);
        this.server.createContext("/webhook/edit", this::handleEdit);
        this.server.createContext("/webhook/reload", this::handleReload);
        this.server.createContext("/discord", this::handleDiscordInteraction);
        this.server.start();

        plugin.getLogger().info("Webhook HTTP server listening on " + bindAddress + ":" + port);
    }

    public synchronized void stop() {
        if (server != null) {
            server.stop(0);
            server = null;
        }
        if (executor != null) {
            executor.shutdownNow();
            executor = null;
        }
    }

    private void handleHealth(HttpExchange exchange) throws IOException {
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 405, errorJson("Method not allowed"));
            return;
        }
        JsonObject obj = new JsonObject();
        obj.addProperty("status", "ok");
        obj.addProperty("plugin", "YamlDeck");
        sendJson(exchange, 200, obj);
    }

    private void handleGet(HttpExchange exchange) throws IOException {
        if (!isAuthorized(exchange)) {
            sendJson(exchange, 401, errorJson("Unauthorized"));
            return;
        }
        String pluginName;
        String key;
        if ("GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            String query = exchange.getRequestURI().getRawQuery();
            pluginName = getQueryParam(query, "plugin");
            key = getQueryParam(query, "key");
        } else if ("POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            JsonObject body = parseJsonBody(exchange);
            if (body == null) {
                return;
            }
            pluginName = getString(body, "plugin");
            key = getString(body, "key");
        } else {
            sendJson(exchange, 405, errorJson("Method not allowed"));
            return;
        }

        if (pluginName == null || pluginName.isBlank() || key == null || key.isBlank()) {
            sendJson(exchange, 400, errorJson("Missing 'plugin' or 'key'"));
            return;
        }

        try {
            JsonObject result = runOnMainThread(() -> getConfigValue(pluginName, key));
            int status = result.has("error") ? 400 : 200;
            sendJson(exchange, status, result);
        } catch (Exception e) {
            sendJson(exchange, 500, errorJson("Server error: " + e.getMessage()));
        }
    }

    private void handleEdit(HttpExchange exchange) throws IOException {
        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 405, errorJson("Method not allowed"));
            return;
        }
        if (!isAuthorized(exchange)) {
            sendJson(exchange, 401, errorJson("Unauthorized"));
            return;
        }
        JsonObject body = parseJsonBody(exchange);
        if (body == null) {
            return;
        }

        String pluginName = getString(body, "plugin");
        String key = getString(body, "key");
        JsonElement value = body.get("value");
        boolean saveAndReload = !body.has("saveAndReload") || body.get("saveAndReload").getAsBoolean();

        if (pluginName == null || pluginName.isBlank() || key == null || key.isBlank() || value == null) {
            sendJson(exchange, 400, errorJson("Missing 'plugin', 'key', or 'value'"));
            return;
        }

        try {
            JsonObject result = runOnMainThread(() -> editConfigValue("Webhook API", pluginName, key, value, saveAndReload));
            int status = result.has("error") ? 400 : 200;
            sendJson(exchange, status, result);
        } catch (Exception e) {
            sendJson(exchange, 500, errorJson("Server error: " + e.getMessage()));
        }
    }

    private void handleReload(HttpExchange exchange) throws IOException {
        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 405, errorJson("Method not allowed"));
            return;
        }
        if (!isAuthorized(exchange)) {
            sendJson(exchange, 401, errorJson("Unauthorized"));
            return;
        }
        JsonObject body = parseJsonBody(exchange);
        if (body == null) {
            return;
        }
        String pluginName = getString(body, "plugin");

        try {
            JsonObject result = runOnMainThread(() -> reloadTarget("Webhook API", pluginName));
            int status = result.has("error") ? 400 : 200;
            sendJson(exchange, status, result);
        } catch (Exception e) {
            sendJson(exchange, 500, errorJson("Server error: " + e.getMessage()));
        }
    }

    private void handleDiscordInteraction(HttpExchange exchange) throws IOException {
        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 405, errorJson("Method not allowed"));
            return;
        }
        if (discordPublicKey == null) {
            sendJson(exchange, 503, errorJson("Discord public-key is not configured"));
            return;
        }

        byte[] rawBody = readLimitedBody(exchange);
        if (rawBody == null) {
            sendJson(exchange, 413, errorJson("Payload too large"));
            return;
        }

        String sigHex = exchange.getRequestHeaders().getFirst("X-Signature-Ed25519");
        String timestamp = exchange.getRequestHeaders().getFirst("X-Signature-Timestamp");
        if (!verifyDiscordSignature(sigHex, timestamp, rawBody)) {
            sendJson(exchange, 401, errorJson("Invalid request signature"));
            return;
        }

        JsonObject payload;
        try {
            payload = JsonParser.parseString(new String(rawBody, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (JsonSyntaxException | IllegalStateException e) {
            sendJson(exchange, 400, errorJson("Invalid JSON"));
            return;
        }

        int type = payload.has("type") ? payload.get("type").getAsInt() : 0;
        if (type == 1) {
            // Discord PING verification
            JsonObject pong = new JsonObject();
            pong.addProperty("type", 1);
            sendJson(exchange, 200, pong);
            return;
        }

        if (type == 2) {
            String discordUser = extractDiscordUsername(payload);
            JsonObject data = payload.has("data") && payload.get("data").isJsonObject()
                    ? payload.getAsJsonObject("data") : new JsonObject();
            String replyText = processDiscordCommand(discordUser, data);

            JsonObject respData = new JsonObject();
            respData.addProperty("content", replyText);
            JsonObject resp = new JsonObject();
            resp.addProperty("type", 4);
            resp.add("data", respData);
            sendJson(exchange, 200, resp);
            return;
        }

        sendJson(exchange, 400, errorJson("Unsupported interaction type"));
    }

    private String processDiscordCommand(String actor, JsonObject data) {
        String subcommand = null;
        JsonArray options = data.has("options") && data.get("options").isJsonArray()
                ? data.getAsJsonArray("options") : new JsonArray();

        if (!options.isEmpty() && options.get(0).isJsonObject()) {
            JsonObject first = options.get(0).getAsJsonObject();
            if (first.has("type") && first.get("type").getAsInt() == 1) {
                subcommand = getString(first, "name");
                options = first.has("options") && first.get("options").isJsonArray()
                        ? first.getAsJsonArray("options") : new JsonArray();
            }
        }

        String pluginName = findOptionString(options, "plugin");
        String key = findOptionString(options, "key");
        String valueStr = findOptionString(options, "value");
        if (subcommand == null) {
            subcommand = findOptionString(options, "action");
        }
        if (subcommand == null) {
            return "Usage: `/config <get|set|reload> plugin:<name> [key:<path>] [value:<val>]`";
        }

        final String action = subcommand.toLowerCase();
        try {
            return runOnMainThread(() -> switch (action) {
                case "get" -> {
                    if (pluginName == null || key == null) {
                        yield "Missing `plugin` or `key`.";
                    }
                    JsonObject res = getConfigValue(pluginName, key);
                    yield res.has("error")
                            ? "Error: " + res.get("error").getAsString()
                            : "`" + pluginName + "` • `" + key + "` = `" + res.get("value") + "`";
                }
                case "set" -> {
                    if (pluginName == null || key == null || valueStr == null) {
                        yield "Missing `plugin`, `key`, or `value`.";
                    }
                    JsonElement parsedVal = parseSmartJsonValue(valueStr);
                    JsonObject res = editConfigValue("Discord (" + actor + ")", pluginName, key, parsedVal, true);
                    yield res.has("error")
                            ? "Error: " + res.get("error").getAsString()
                            : "Updated `" + pluginName + "` • `" + key + "` = `" + valueStr + "` and reloaded!";
                }
                case "reload" -> {
                    JsonObject res = reloadTarget("Discord (" + actor + ")", pluginName);
                    yield res.has("error")
                            ? "Error: " + res.get("error").getAsString()
                            : res.get("message").getAsString();
                }
                default -> "Unknown subcommand `" + action + "`. Use `get`, `set`, or `reload`.";
            });
        } catch (Exception e) {
            return "Failed to execute on server: " + e.getMessage();
        }
    }

    private JsonObject getConfigValue(String pluginName, String key) {
        Plugin target = findPlugin(pluginName);
        if (target == null) {
            return errorJson("Plugin not found or not allowed: " + pluginName);
        }
        Optional<Path> configOpt = PathSecurity.resolveSafePluginFile(target, "config.yml");
        if (configOpt.isEmpty() || !Files.isRegularFile(configOpt.get())) {
            return errorJson("config.yml not found for " + target.getName());
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(configOpt.get().toFile());
        Object val = yaml.get(key);
        JsonObject ok = new JsonObject();
        ok.addProperty("plugin", target.getName());
        ok.addProperty("key", key);
        ok.add("value", GSON.toJsonTree(val));
        return ok;
    }

    private JsonObject editConfigValue(String actor, String pluginName, String key,
                                       JsonElement value, boolean saveAndReload) {
        Plugin target = findPlugin(pluginName);
        if (target == null) {
            return errorJson("Plugin not found or not allowed: " + pluginName);
        }
        Optional<Path> configOpt = PathSecurity.resolveSafePluginFile(target, "config.yml");
        Optional<Path> backupOpt = PathSecurity.resolveSafePluginFile(target, "config.yml.bak");
        if (configOpt.isEmpty() || backupOpt.isEmpty() || !Files.isRegularFile(configOpt.get())) {
            return errorJson("config.yml not found for " + target.getName());
        }

        Object converted = convertJsonElement(value);
        if (converted == null) {
            return errorJson("Unsupported JSON value type (must be boolean, number, string, or string array)");
        }

        Path configPath = configOpt.get();
        Path backupPath = backupOpt.get();
        try {
            if (!Files.exists(backupPath)) {
                Files.copy(configPath, backupPath, StandardCopyOption.REPLACE_EXISTING);
            }
            YamlConfiguration yaml = YamlConfiguration.loadConfiguration(configPath.toFile());
            yaml.set(key, converted);
            yaml.save(configPath.toFile());
            if (saveAndReload) {
                target.reloadConfig();
                guiManager.reloadActiveSessionsFor(target);
            }
            notifier.notifyConfigAction(actor, target.getName(),
                    saveAndReload ? "Webhook Edit & Reload" : "Webhook Edit",
                    "`" + key + "` = `" + converted + "`", 0x57F287);

            JsonObject ok = new JsonObject();
            ok.addProperty("status", "ok");
            ok.addProperty("plugin", target.getName());
            ok.addProperty("key", key);
            ok.addProperty("reloaded", saveAndReload);
            return ok;
        } catch (IOException e) {
            return errorJson("Failed to write config.yml: " + e.getMessage());
        }
    }

    private JsonObject reloadTarget(String actor, String pluginName) {
        if (pluginName == null || pluginName.isBlank() || pluginName.equalsIgnoreCase("YamlDeck")) {
            plugin.reloadPluginConfig();
            JsonObject ok = new JsonObject();
            ok.addProperty("status", "ok");
            ok.addProperty("message", "Reloaded YamlDeck configuration.");
            return ok;
        }

        Plugin target = findPlugin(pluginName);
        if (target == null) {
            return errorJson("Plugin not found or not allowed: " + pluginName);
        }
        Optional<Path> configOpt = PathSecurity.resolveSafePluginFile(target, "config.yml");
        if (configOpt.isEmpty() || !Files.isRegularFile(configOpt.get())) {
            return errorJson("config.yml not found for " + target.getName());
        }

        target.reloadConfig();
        guiManager.reloadActiveSessionsFor(target);
        notifier.notifyConfigAction(actor, target.getName(), "Config Reloaded", "Reloaded from disk", 0x5865F2);

        JsonObject ok = new JsonObject();
        ok.addProperty("status", "ok");
        ok.addProperty("plugin", target.getName());
        ok.addProperty("message", "Reloaded config.yml for " + target.getName() + ".");
        return ok;
    }

    private Plugin findPlugin(String name) {
        for (Plugin p : Bukkit.getPluginManager().getPlugins()) {
            if (p.getName().equalsIgnoreCase(name)) {
                if (!allowedPlugins.isEmpty() && !allowedPlugins.contains(p.getName().toLowerCase())) {
                    return null;
                }
                return p;
            }
        }
        return null;
    }

    private boolean isAuthorized(HttpExchange exchange) {
        if (secret.isEmpty() || DEFAULT_SECRET_PLACEHOLDER.equals(secret)) {
            return false;
        }
        String provided = null;
        String authHeader = exchange.getRequestHeaders().getFirst("Authorization");
        if (authHeader != null && authHeader.regionMatches(true, 0, "Bearer ", 0, 7)) {
            provided = authHeader.substring(7).trim();
        } else {
            String xSecret = exchange.getRequestHeaders().getFirst("X-Webhook-Secret");
            if (xSecret != null) {
                provided = xSecret.trim();
            }
        }
        if (provided == null) {
            return false;
        }
        return MessageDigest.isEqual(
                secret.getBytes(StandardCharsets.UTF_8),
                provided.getBytes(StandardCharsets.UTF_8));
    }

    private boolean verifyDiscordSignature(String sigHex, String timestamp, byte[] body) {
        if (sigHex == null || timestamp == null || discordPublicKey == null) {
            return false;
        }
        try {
            byte[] sigBytes = HexFormat.of().parseHex(sigHex.trim());
            byte[] tsBytes = timestamp.getBytes(StandardCharsets.UTF_8);
            byte[] message = new byte[tsBytes.length + body.length];
            System.arraycopy(tsBytes, 0, message, 0, tsBytes.length);
            System.arraycopy(body, 0, message, tsBytes.length, body.length);

            Signature verifier = Signature.getInstance("Ed25519");
            verifier.initVerify(discordPublicKey);
            verifier.update(message);
            return verifier.verify(sigBytes);
        } catch (Exception e) {
            return false;
        }
    }

    private static PublicKey parseEd25519PublicKey(String hex) {
        if (hex == null || hex.isBlank()) {
            return null;
        }
        try {
            byte[] raw = HexFormat.of().parseHex(hex.trim());
            if (raw.length != 32) {
                return null;
            }
            byte[] x509 = new byte[ED25519_X509_PREFIX.length + raw.length];
            System.arraycopy(ED25519_X509_PREFIX, 0, x509, 0, ED25519_X509_PREFIX.length);
            System.arraycopy(raw, 0, x509, ED25519_X509_PREFIX.length, raw.length);
            return KeyFactory.getInstance("Ed25519").generatePublic(new X509EncodedKeySpec(x509));
        } catch (Exception e) {
            return null;
        }
    }

    private <T> T runOnMainThread(java.util.concurrent.Callable<T> task)
            throws ExecutionException, InterruptedException, TimeoutException {
        return Bukkit.getScheduler().callSyncMethod(plugin, task).get(5, TimeUnit.SECONDS);
    }

    private JsonObject parseJsonBody(HttpExchange exchange) throws IOException {
        byte[] raw = readLimitedBody(exchange);
        if (raw == null) {
            sendJson(exchange, 413, errorJson("Payload too large"));
            return null;
        }
        if (raw.length == 0) {
            return new JsonObject();
        }
        try {
            return JsonParser.parseString(new String(raw, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (JsonSyntaxException | IllegalStateException e) {
            sendJson(exchange, 400, errorJson("Invalid JSON body"));
            return null;
        }
    }

    private static byte[] readLimitedBody(HttpExchange exchange) throws IOException {
        try (InputStream in = exchange.getRequestBody()) {
            byte[] data = in.readNBytes(MAX_BODY_BYTES + 1);
            return data.length > MAX_BODY_BYTES ? null : data;
        }
    }

    private static void sendJson(HttpExchange exchange, int status, JsonObject body) throws IOException {
        byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    private static JsonObject errorJson(String message) {
        JsonObject obj = new JsonObject();
        obj.addProperty("error", message);
        return obj;
    }

    private static Object convertJsonElement(JsonElement el) {
        if (el == null || el.isJsonNull()) {
            return null;
        }
        if (el.isJsonPrimitive()) {
            var p = el.getAsJsonPrimitive();
            if (p.isBoolean()) {
                return p.getAsBoolean();
            }
            if (p.isNumber()) {
                double d = p.getAsDouble();
                if (d == Math.rint(d) && d >= Integer.MIN_VALUE && d <= Integer.MAX_VALUE) {
                    return (int) d;
                }
                if (d == Math.rint(d) && d >= Long.MIN_VALUE && d <= Long.MAX_VALUE) {
                    return (long) d;
                }
                return d;
            }
            return p.getAsString();
        }
        if (el.isJsonArray()) {
            List<String> list = new ArrayList<>();
            for (JsonElement item : el.getAsJsonArray()) {
                if (!item.isJsonPrimitive()) {
                    return null;
                }
                list.add(item.getAsString());
            }
            return list;
        }
        return null;
    }

    private static JsonElement parseSmartJsonValue(String raw) {
        String trimmed = raw.trim();
        if ("true".equalsIgnoreCase(trimmed) || "false".equalsIgnoreCase(trimmed)) {
            return JsonParser.parseString(trimmed.toLowerCase());
        }
        try {
            Double.parseDouble(trimmed);
            return JsonParser.parseString(trimmed);
        } catch (NumberFormatException ignored) {
            return GSON.toJsonTree(raw);
        }
    }

    private static String findOptionString(JsonArray options, String name) {
        for (JsonElement el : options) {
            if (el.isJsonObject()) {
                JsonObject obj = el.getAsJsonObject();
                if (name.equals(getString(obj, "name")) && obj.has("value")) {
                    return obj.get("value").getAsString();
                }
            }
        }
        return null;
    }

    private static String extractDiscordUsername(JsonObject payload) {
        if (payload.has("member") && payload.get("member").isJsonObject()) {
            JsonObject member = payload.getAsJsonObject("member");
            if (member.has("user") && member.get("user").isJsonObject()) {
                String u = getString(member.getAsJsonObject("user"), "username");
                if (u != null) {
                    return u;
                }
            }
        }
        if (payload.has("user") && payload.get("user").isJsonObject()) {
            String u = getString(payload.getAsJsonObject("user"), "username");
            if (u != null) {
                return u;
            }
        }
        return "Discord User";
    }

    private static String getString(JsonObject obj, String key) {
        if (obj == null || !obj.has(key) || obj.get(key).isJsonNull()) {
            return null;
        }
        return obj.get(key).getAsString();
    }

    private static String getQueryParam(String query, String key) {
        if (query == null || query.isEmpty()) {
            return null;
        }
        for (String pair : query.split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0 && pair.substring(0, eq).equals(key)) {
                return java.net.URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8);
            }
        }
        return null;
    }
}
