package com.editdeck.proxy.common;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;

/**
 * Platform-independent binary protocol used by EditDeck's built-in BungeeCord,
 * Velocity, and Bukkit/Paper/Folia bridge over plugin messaging.
 */
public final class EditDeckBridgeProtocol {

    public static final String CHANNEL = "editdeck:sync";

    public static final String TYPE_PING = "PING";
    public static final String TYPE_PONG = "PONG";
    public static final String TYPE_PALETTE_SYNC = "PALETTE_SYNC";
    public static final String TYPE_RELOAD_NETWORK = "RELOAD_NETWORK";
    public static final String TYPE_BROADCAST_NOTICE = "BROADCAST_NOTICE";

    private EditDeckBridgeProtocol() {
    }

    public static byte[] encodePing() {
        return writeStrings(TYPE_PING);
    }

    public static byte[] encodePong(String version, String platform) {
        return writeStrings(TYPE_PONG, safe(version), safe(platform));
    }

    public static byte[] encodePaletteSync(String senderName, String paletteName, String serializedEntries, String pattern) {
        return writeStrings(TYPE_PALETTE_SYNC, safe(senderName), safe(paletteName), safe(serializedEntries), safe(pattern));
    }

    public static byte[] encodeReloadNetwork(String senderName) {
        return writeStrings(TYPE_RELOAD_NETWORK, safe(senderName));
    }

    public static byte[] encodeBroadcastNotice(String message) {
        return writeStrings(TYPE_BROADCAST_NOTICE, safe(message));
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }

    private static byte[] writeStrings(String... values) {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(baos)) {
            for (String v : values) {
                out.writeUTF(v);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Failed to encode EditDeck bridge message", e);
        }
        return baos.toByteArray();
    }
}
