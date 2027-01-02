package com.editdeck.modules.preview;

import com.editdeck.plugin.ConfigManager;
import com.editdeck.plugin.EditDeckPlugin;
import com.editdeck.util.MessageUtil;
import com.editdeck.util.SchedulerUtil;
import com.sk89q.worldedit.EditSession;
import com.sk89q.worldedit.LocalSession;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.extent.clipboard.Clipboard;
import com.sk89q.worldedit.function.operation.Operations;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.math.transform.AffineTransform;
import com.sk89q.worldedit.regions.Region;
import com.sk89q.worldedit.session.ClipboardHolder;
import com.sk89q.worldedit.world.block.BlockState;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Player;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Zero-NMS, per-player live schematic & clipboard preview engine using {@link BlockDisplay} entities.
 * Features 6-neighbor interior culling, automatic bounding-box particle fallback above max-blocks,
 * Follow & Lock/Nudge modes, rotation/flip syncing with WorldEdit ClipboardHolder, and strict cleanup.
 */
public class GhostPreviewManager {

    private static final float GHOST_SCALE = 0.995f;
    private static final float GHOST_OFFSET = (1.0f - GHOST_SCALE) * 0.5f;
    private static final Particle.DustOptions BOX_DUST = new Particle.DustOptions(Color.fromRGB(0, 230, 210), 1.0f);
    private static final Particle.DustOptions FLOOR_DUST = new Particle.DustOptions(Color.fromRGB(110, 255, 130), 1.0f);

    private static final Transformation GHOST_TRANSFORM = new Transformation(
            new Vector3f(GHOST_OFFSET, GHOST_OFFSET, GHOST_OFFSET),
            new AxisAngle4f(0, 0, 0, 1),
            new Vector3f(GHOST_SCALE, GHOST_SCALE, GHOST_SCALE),
            new AxisAngle4f(0, 0, 0, 1)
    );

    private final EditDeckPlugin plugin;
    private final Map<UUID, PreviewSession> activePreviews = new ConcurrentHashMap<>();
    private SchedulerUtil.TaskHandle tickTask;

    public GhostPreviewManager(EditDeckPlugin plugin) {
        this.plugin = plugin;
    }

    public void startTask() {
        stopTask();
        tickTask = SchedulerUtil.runGlobalTimer(plugin, this::tick, 4L, 4L);
    }

    public void stopTask() {
        if (tickTask != null) {
            tickTask.cancel();
            tickTask = null;
        }
    }

    public boolean hasActivePreview(UUID playerId) {
        return activePreviews.containsKey(playerId);
    }

    public PreviewSession getSession(UUID playerId) {
        return activePreviews.get(playerId);
    }

    /**
     * Starts a live ghost preview from the player's current WorldEdit clipboard.
     */
    public boolean startClipboardPreview(Player player) {
        String prefix = plugin.getConfigManager().getPrefix();
        if (!plugin.getConfigManager().isGhostPreviewEnabled()) {
            MessageUtil.send(player, prefix, "&cLive Ghost Preview is disabled in config.yml.");
            return false;
        }
        try {
            ClipboardHolder holder = plugin.getWorldEditHook().getSession(player).getClipboard();
            return startPreview(player, "Clipboard", holder.getClipboard(), holder);
        } catch (Exception e) {
            MessageUtil.send(player, prefix, "&cYour WorldEdit clipboard is empty.");
            return false;
        }
    }

    /**
     * Starts a live ghost preview for a given schematic clipboard (also sets the player's clipboard).
     */
    public boolean startPreview(Player player, String name, Clipboard clipboard) {
        ClipboardHolder holder = new ClipboardHolder(clipboard);
        plugin.getWorldEditHook().getSession(player).setClipboard(holder);
        return startPreview(player, name, clipboard, holder);
    }

    private boolean startPreview(Player player, String name, Clipboard clipboard, ClipboardHolder holder) {
        String prefix = plugin.getConfigManager().getPrefix();
        if (!plugin.getConfigManager().isGhostPreviewEnabled()) {
            MessageUtil.send(player, prefix, "&cLive Ghost Preview is disabled in config.yml.");
            return false;
        }

        // Replace any existing preview first
        clearPreview(player.getUniqueId());

        Location playerLoc = player.getLocation();
        PreviewSession session = new PreviewSession(
                player.getUniqueId(),
                player.getWorld().getUID(),
                name,
                clipboard,
                holder,
                playerLoc.getBlockX(),
                playerLoc.getBlockY(),
                playerLoc.getBlockZ()
        );
        activePreviews.put(player.getUniqueId(), session);

        rebuildPreview(player, session);

        // Now that transformed bounds (minRel/maxRel) are known, place the preview cleanly in front & on ground
        Location anchor = computeFollowAnchor(player, session);
        moveAnchor(player, session, anchor.getBlockX(), anchor.getBlockY(), anchor.getBlockZ());

        if (session.fallbackBoxMode) {
            MessageUtil.send(player, prefix, "&ePreviewing &f" + name + " &e(&f" + String.format("%,d", session.culledCount)
                    + " &eculled blocks > cap &f" + plugin.getConfigManager().getGhostMaxBlocks()
                    + "&e) — using &bbounding-box fallback&e. Use &f/ed preview &efor controls.");
        } else {
            MessageUtil.send(player, prefix, "&aLive Ghost Preview started for &f" + name
                    + " &a(&f" + String.format("%,d", session.displayCount) + " &ablocks). Use &f/ed preview &afor controls.");
        }
        sendHud(player, session);
        return true;
    }

    private void rebuildPreview(Player player, PreviewSession session) {
        long displayGeneration = session.displayGeneration.incrementAndGet();
        removeDisplays(session);

        ConfigManager cfg = plugin.getConfigManager();
        int maxBlocks = cfg.getGhostMaxBlocks();
        int tpDuration = cfg.getGhostTeleportDuration();

        Clipboard clipboard = session.clipboard;
        Region region = clipboard.getRegion();
        BlockVector3 origin = clipboard.getOrigin();

        int rawMinX = Integer.MAX_VALUE, rawMinY = Integer.MAX_VALUE, rawMinZ = Integer.MAX_VALUE;
        int rawMaxX = Integer.MIN_VALUE, rawMaxY = Integer.MIN_VALUE, rawMaxZ = Integer.MIN_VALUE;

        // Pass 1: find transformed bounding box of all non-air blocks so we can ground minY=0 and center X/Z
        for (BlockVector3 vec : region) {
            BlockState state = clipboard.getBlock(vec);
            if (state.getBlockType().getMaterial().isAir()) {
                continue;
            }
            BlockVector3 d = transformOffset(vec.subtract(origin), session.rotationDegrees, session.flipX, session.flipZ);
            if (d.x() < rawMinX) rawMinX = d.x();
            if (d.y() < rawMinY) rawMinY = d.y();
            if (d.z() < rawMinZ) rawMinZ = d.z();
            if (d.x() > rawMaxX) rawMaxX = d.x();
            if (d.y() > rawMaxY) rawMaxY = d.y();
            if (d.z() > rawMaxZ) rawMaxZ = d.z();
        }

        if (rawMinX == Integer.MAX_VALUE) {
            rawMinX = rawMinY = rawMinZ = 0;
            rawMaxX = rawMaxY = rawMaxZ = 0;
        }

        // Shift so bottom rests at anchorY (minRel.y = 0) and footprint is centered on (anchorX, anchorZ)
        int shiftX = -(int) Math.round((rawMinX + rawMaxX) / 2.0);
        int shiftY = -rawMinY;
        int shiftZ = -(int) Math.round((rawMinZ + rawMaxZ) / 2.0);
        session.shift = BlockVector3.at(shiftX, shiftY, shiftZ);

        session.minRel = BlockVector3.at(rawMinX + shiftX, 0, rawMinZ + shiftZ);
        session.maxRel = BlockVector3.at(rawMaxX + shiftX, rawMaxY + shiftY, rawMaxZ + shiftZ);

        List<BlockVector3> relList = new ArrayList<>();
        List<BlockData> dataList = new ArrayList<>();

        int culledTotal = 0;
        boolean exceeded = false;

        // Pass 2: cull interior blocks and collect display transforms
        for (BlockVector3 vec : region) {
            BlockState state = clipboard.getBlock(vec);
            if (state.getBlockType().getMaterial().isAir()) {
                continue;
            }

            // 6-neighbor interior culling
            if (isFullyOccluded(clipboard, vec)) {
                continue;
            }

            culledTotal++;
            if (culledTotal > maxBlocks) {
                exceeded = true;
                continue;
            }

            Material mat = BukkitAdapter.adapt(state.getBlockType());
            if (mat == null || mat.isAir() || !mat.isBlock()) {
                continue;
            }
            BlockData bd;
            try {
                bd = BukkitAdapter.adapt(state);
            } catch (Exception e) {
                bd = mat.createBlockData();
            }
            BlockVector3 d = transformOffset(vec.subtract(origin), session.rotationDegrees, session.flipX, session.flipZ);
            relList.add(d.add(shiftX, shiftY, shiftZ));
            dataList.add(bd);
        }
        session.displayCount = relList.size();

        session.culledCount = culledTotal;
        session.fallbackBoxMode = exceeded;

        if (exceeded) {
            return;
        }

        World world = player.getWorld();
        for (int i = 0; i < relList.size(); i++) {
            BlockVector3 rel = relList.get(i);
            BlockData bd = dataList.get(i);
            Location spawnLoc = new Location(world,
                    session.anchorX + rel.x(),
                    session.anchorY + rel.y(),
                    session.anchorZ + rel.z());
            Runnable spawnDisplay = () -> {
                if (!isCurrentDisplayGeneration(session, displayGeneration)) {
                    return;
                }
                BlockDisplay display = world.spawn(spawnLoc, BlockDisplay.class, entity -> {
                    entity.setBlock(bd);
                    entity.setPersistent(false);
                    entity.setVisibleByDefault(false);
                    entity.setTransformation(GHOST_TRANSFORM);
                    entity.setTeleportDuration(tpDuration);
                    entity.setGravity(false);
                    entity.setInvulnerable(true);
                });
                session.displays.put(display, rel);
                if (!isCurrentDisplayGeneration(session, displayGeneration)) {
                    session.displays.remove(display);
                    removeDisplay(display);
                    return;
                }
                Location target = new Location(world,
                        session.anchorX + rel.x(),
                        session.anchorY + rel.y(),
                        session.anchorZ + rel.z());
                if (target.getBlockX() != spawnLoc.getBlockX()
                        || target.getBlockY() != spawnLoc.getBlockY()
                        || target.getBlockZ() != spawnLoc.getBlockZ()) {
                    SchedulerUtil.runEntity(plugin, display, () -> {
                        if (display.isValid()) {
                            display.teleportAsync(target);
                        }
                    });
                }
                SchedulerUtil.runEntity(plugin, player, () -> {
                    if (player.isOnline()
                            && isCurrentDisplayGeneration(session, displayGeneration)
                            && session.displays.containsKey(display)) {
                        player.showEntity(plugin, display);
                    } else {
                        session.displays.remove(display);
                        removeDisplay(display);
                    }
                });
            };
            if (SchedulerUtil.isFolia()) {
                SchedulerUtil.runRegion(plugin, spawnLoc, spawnDisplay);
            } else {
                spawnDisplay.run();
            }
        }
    }

    private boolean isFullyOccluded(Clipboard clipboard, BlockVector3 vec) {
        BlockState self = clipboard.getBlock(vec);
        if (!isOpaqueSolid(self)) {
            return false;
        }
        return isOpaqueSolid(clipboard.getBlock(vec.add(1, 0, 0)))
                && isOpaqueSolid(clipboard.getBlock(vec.add(-1, 0, 0)))
                && isOpaqueSolid(clipboard.getBlock(vec.add(0, 1, 0)))
                && isOpaqueSolid(clipboard.getBlock(vec.add(0, -1, 0)))
                && isOpaqueSolid(clipboard.getBlock(vec.add(0, 0, 1)))
                && isOpaqueSolid(clipboard.getBlock(vec.add(0, 0, -1)));
    }

    private boolean isOpaqueSolid(BlockState state) {
        if (state == null || state.getBlockType().getMaterial().isAir()) {
            return false;
        }
        Material mat = BukkitAdapter.adapt(state.getBlockType());
        return mat != null && mat.isSolid() && mat.isOccluding();
    }

    private BlockVector3 transformOffset(BlockVector3 v, int rotDegrees, boolean flipX, boolean flipZ) {
        int x = flipX ? -v.x() : v.x();
        int y = v.y();
        int z = flipZ ? -v.z() : v.z();
        return switch (((rotDegrees % 360) + 360) % 360) {
            case 90 -> BlockVector3.at(-z, y, x);
            case 180 -> BlockVector3.at(-x, y, -z);
            case 270 -> BlockVector3.at(z, y, -x);
            default -> BlockVector3.at(x, y, z);
        };
    }

    private Location computeFollowAnchor(Player player, PreviewSession session) {
        int baseDist = plugin.getConfigManager().getGhostFollowDistance();
        Location loc = player.getLocation();
        Vector dir = loc.getDirection().setY(0);
        if (dir.lengthSquared() < 0.001) {
            dir = new Vector(0, 0, 1);
        } else {
            dir.normalize();
        }
        double halfW = Math.max(0.0, (session.maxRel.x() - session.minRel.x()) / 2.0);
        double halfL = Math.max(0.0, (session.maxRel.z() - session.minRel.z()) / 2.0);
        double halfExtent = Math.abs(dir.getX()) * halfW + Math.abs(dir.getZ()) * halfL;
        double dist = baseDist + halfExtent;

        return new Location(
                player.getWorld(),
                Math.floor(loc.getX() + dir.getX() * dist),
                loc.getBlockY(),
                Math.floor(loc.getZ() + dir.getZ() * dist)
        );
    }

    private void tick() {
        for (Map.Entry<UUID, PreviewSession> entry : activePreviews.entrySet()) {
            UUID uuid = entry.getKey();
            PreviewSession session = entry.getValue();
            Player player = Bukkit.getPlayer(uuid);
            if (player == null) {
                clearPreview(uuid);
                continue;
            }
            SchedulerUtil.runEntity(plugin, player, () -> {
                if (!player.isOnline()) {
                    clearPreview(uuid);
                    return;
                }
                if (activePreviews.get(uuid) == session) {
                    tickPlayer(player, session);
                }
            });
        }
    }

    private void tickPlayer(Player player, PreviewSession session) {
        if (!player.isOnline() || !activePreviews.containsKey(player.getUniqueId())) {
            return;
        }
        if (!player.getWorld().getUID().equals(session.worldId)) {
            clearPreview(player.getUniqueId());
            return;
        }

        if (!session.locked) {
            Location target = computeFollowAnchor(player, session);
            if (target.getBlockX() != session.anchorX
                    || target.getBlockY() != session.anchorY
                    || target.getBlockZ() != session.anchorZ) {
                moveAnchor(player, session, target.getBlockX(), target.getBlockY(), target.getBlockZ());
            }
        }

        if (session.fallbackBoxMode) {
            drawFallbackBox(player, session);
        }
        sendHud(player, session);
    }

    private void moveAnchor(Player player, PreviewSession session, int newX, int newY, int newZ) {
        session.anchorX = newX;
        session.anchorY = newY;
        session.anchorZ = newZ;
        World world = player.getWorld();
        for (Map.Entry<BlockDisplay, BlockVector3> entry : session.displays.entrySet()) {
            BlockDisplay display = entry.getKey();
            BlockVector3 rel = entry.getValue();
            Location target = new Location(world, newX + rel.x(), newY + rel.y(), newZ + rel.z());
            SchedulerUtil.runEntity(plugin, display, () -> {
                if (display.isValid()) {
                    if (SchedulerUtil.isFolia()) {
                        display.teleportAsync(target);
                    } else {
                        display.teleport(target);
                    }
                }
            });
        }
    }

    private void drawFallbackBox(Player player, PreviewSession session) {
        double minX = session.anchorX + session.minRel.x();
        double minY = session.anchorY + session.minRel.y();
        double minZ = session.anchorZ + session.minRel.z();
        double maxX = session.anchorX + session.maxRel.x() + 1.0;
        double maxY = session.anchorY + session.maxRel.y() + 1.0;
        double maxZ = session.anchorZ + session.maxRel.z() + 1.0;

        double span = Math.max(maxX - minX, Math.max(maxY - minY, maxZ - minZ));
        double step = Math.max(0.75, span / 32.0);
        Location pLoc = player.getLocation();
        double maxDistSq = 112.0 * 112.0;

        // Edges
        for (double x = minX; x <= maxX; x += step) {
            spawnParticle(player, pLoc, x, minY, minZ, maxDistSq, FLOOR_DUST);
            spawnParticle(player, pLoc, x, minY, maxZ, maxDistSq, FLOOR_DUST);
            spawnParticle(player, pLoc, x, maxY, minZ, maxDistSq, BOX_DUST);
            spawnParticle(player, pLoc, x, maxY, maxZ, maxDistSq, BOX_DUST);
        }
        for (double z = minZ; z <= maxZ; z += step) {
            spawnParticle(player, pLoc, minX, minY, z, maxDistSq, FLOOR_DUST);
            spawnParticle(player, pLoc, maxX, minY, z, maxDistSq, FLOOR_DUST);
            spawnParticle(player, pLoc, minX, maxY, z, maxDistSq, BOX_DUST);
            spawnParticle(player, pLoc, maxX, maxY, z, maxDistSq, BOX_DUST);
        }
        for (double y = minY; y <= maxY; y += step) {
            spawnParticle(player, pLoc, minX, y, minZ, maxDistSq, BOX_DUST);
            spawnParticle(player, pLoc, maxX, y, minZ, maxDistSq, BOX_DUST);
            spawnParticle(player, pLoc, minX, y, maxZ, maxDistSq, BOX_DUST);
            spawnParticle(player, pLoc, maxX, y, maxZ, maxDistSq, BOX_DUST);
        }
    }

    private void spawnParticle(Player player, Location pLoc, double x, double y, double z,
                               double maxDistSq, Particle.DustOptions dust) {
        double dx = x - pLoc.getX();
        double dy = y - pLoc.getY();
        double dz = z - pLoc.getZ();
        if (dx * dx + dy * dy + dz * dz <= maxDistSq) {
            player.spawnParticle(Particle.DUST, x, y, z, 1, 0, 0, 0, 0, dust);
        }
    }

    private void sendHud(Player player, PreviewSession session) {
        String countText = session.fallbackBoxMode
                ? "&eBOX FALLBACK (" + String.format("%,d", session.culledCount) + ")"
                : "&b" + String.format("%,d", session.displayCount) + " blk";
        String mode = session.locked ? "&6LOCKED" : "&aFOLLOW";
        Component bar = MessageUtil.color(
                "&3&lGhost &7» &f" + session.name
                        + " &8| " + countText
                        + " &8| &e" + session.rotationDegrees + "°"
                        + " &8| " + mode
                        + " &8| &7/ed preview"
        );
        player.sendActionBar(bar);
    }

    public boolean toggleLock(Player player) {
        PreviewSession session = activePreviews.get(player.getUniqueId());
        if (session == null) return false;
        session.locked = !session.locked;
        sendHud(player, session);
        return session.locked;
    }

    public void nudge(Player player, String direction, int amount) {
        PreviewSession session = activePreviews.get(player.getUniqueId());
        if (session == null) return;
        session.locked = true;
        int dx = 0, dy = 0, dz = 0;
        switch (direction.toLowerCase()) {
            case "n", "north" -> dz = -amount;
            case "s", "south" -> dz = amount;
            case "e", "east" -> dx = amount;
            case "w", "west" -> dx = -amount;
            case "u", "up" -> dy = amount;
            case "d", "down" -> dy = -amount;
            default -> {
            }
        }
        moveAnchor(player, session, session.anchorX + dx, session.anchorY + dy, session.anchorZ + dz);
        sendHud(player, session);
    }

    public void rotate90(Player player) {
        PreviewSession session = activePreviews.get(player.getUniqueId());
        if (session == null) return;
        session.rotationDegrees = (session.rotationDegrees + 90) % 360;
        AffineTransform transform = new AffineTransform().rotateY(-90);
        session.holder.setTransform(session.holder.getTransform().combine(transform));
        rebuildPreview(player, session);
        sendHud(player, session);
    }

    public void flip(Player player, String axis) {
        PreviewSession session = activePreviews.get(player.getUniqueId());
        if (session == null) return;
        if (axis.equalsIgnoreCase("x")) {
            session.flipX = !session.flipX;
            session.holder.setTransform(session.holder.getTransform().combine(
                    new AffineTransform().scale(com.sk89q.worldedit.math.Vector3.at(-1, 1, 1))));
        } else {
            session.flipZ = !session.flipZ;
            session.holder.setTransform(session.holder.getTransform().combine(
                    new AffineTransform().scale(com.sk89q.worldedit.math.Vector3.at(1, 1, -1))));
        }
        rebuildPreview(player, session);
        sendHud(player, session);
    }

    public boolean confirmPaste(Player player) {
        String prefix = plugin.getConfigManager().getPrefix();
        PreviewSession session = activePreviews.get(player.getUniqueId());
        if (session == null) {
            MessageUtil.send(player, prefix, "&eYou don't have an active ghost preview.");
            return false;
        }

        // Protection check on preview bounding box
        int maxR = Math.max(
                Math.abs(session.maxRel.x() - session.minRel.x()),
                Math.abs(session.maxRel.z() - session.minRel.z())
        );
        if (!plugin.getHookManager().checkCenterAndRadiusAccess(player, maxR)) {
            return false;
        }

        // Survival-Safe check
        if (plugin.getSurvivalBuildService().isActiveFor(player)) {
            plugin.getWorldEditHook().getSession(player).setClipboard(session.holder);
            var req = plugin.getSurvivalBuildService().countClipboardBlocks(player, true);
            if (!plugin.getSurvivalBuildService().checkAndCharge(player, req)) {
                return false;
            }
        }

        try {
            com.sk89q.worldedit.entity.Player wePlayer = plugin.getWorldEditHook().adaptPlayer(player);
            LocalSession weSession = WorldEdit.getInstance().getSessionManager().get(wePlayer);
            weSession.setClipboard(session.holder);
            // Offset paste target by session.shift so pasted blocks match the grounded/centered ghost preview exactly
            BlockVector3 to = BlockVector3.at(
                    session.anchorX + session.shift.x(),
                    session.anchorY + session.shift.y(),
                    session.anchorZ + session.shift.z()
            );
            try (EditSession editSession = WorldEdit.getInstance().newEditSession(wePlayer)) {
                Operations.complete(session.holder.createPaste(editSession)
                        .to(to)
                        .ignoreAirBlocks(true)
                        .build());
                weSession.remember(editSession);
            }
            plugin.getEditHistoryManager().recordManualEdit(player, "ghost-paste:" + session.name, session.culledCount);
            clearPreview(player.getUniqueId());
            MessageUtil.send(player, prefix, "&aPasted &f" + session.name + " &aat (&f"
                    + session.anchorX + ", " + session.anchorY + ", " + session.anchorZ + "&a).");
            return true;
        } catch (Exception e) {
            MessageUtil.send(player, prefix, "&cFailed to paste ghost preview: &f" + e.getMessage());
            return false;
        }
    }

    public void clearPreview(UUID playerId) {
        PreviewSession removed = activePreviews.remove(playerId);
        if (removed == null) return;
        removed.displayGeneration.incrementAndGet();
        removeDisplays(removed);
    }

    private boolean isCurrentDisplayGeneration(PreviewSession session, long generation) {
        return activePreviews.get(session.playerId) == session
                && session.displayGeneration.get() == generation;
    }

    private void removeDisplays(PreviewSession session) {
        for (BlockDisplay display : session.displays.keySet()) {
            session.displays.remove(display);
            removeDisplay(display);
        }
    }

    private void removeDisplay(BlockDisplay display) {
        if (!SchedulerUtil.isFolia()) {
            if (display.isValid()) {
                display.remove();
            }
            return;
        }
        SchedulerUtil.runEntity(plugin, display, () -> {
            if (display.isValid()) {
                display.remove();
            }
        });
    }

    public void clearAll() {
        for (UUID id : new ArrayList<>(activePreviews.keySet())) {
            clearPreview(id);
        }
    }

    public static final class PreviewSession {
        final UUID playerId;
        final UUID worldId;
        public final String name;
        final Clipboard clipboard;
        final ClipboardHolder holder;
        public volatile int anchorX;
        public volatile int anchorY;
        public volatile int anchorZ;
        public boolean locked = false;
        public int rotationDegrees = 0;
        public boolean flipX = false;
        public boolean flipZ = false;
        public boolean fallbackBoxMode = false;
        public int culledCount = 0;
        public volatile int displayCount = 0;
        BlockVector3 minRel = BlockVector3.ZERO;
        BlockVector3 maxRel = BlockVector3.ZERO;
        BlockVector3 shift = BlockVector3.ZERO;
        final Map<BlockDisplay, BlockVector3> displays = new ConcurrentHashMap<>();
        final AtomicLong displayGeneration = new AtomicLong();

        PreviewSession(UUID playerId, UUID worldId, String name, Clipboard clipboard,
                       ClipboardHolder holder, int x, int y, int z) {
            this.playerId = playerId;
            this.worldId = worldId;
            this.name = name;
            this.clipboard = clipboard;
            this.holder = holder;
            this.anchorX = x;
            this.anchorY = y;
            this.anchorZ = z;
        }

        public int getDisplayCount() {
            return displays.size();
        }
    }
}
