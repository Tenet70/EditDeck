package com.editdeck.util;

import com.sk89q.worldedit.EditSession;
import com.sk89q.worldedit.IncompleteRegionException;
import com.sk89q.worldedit.LocalSession;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.command.tool.BrushTool;
import com.sk89q.worldedit.command.tool.brush.Brush;
import com.sk89q.worldedit.command.tool.brush.CylinderBrush;
import com.sk89q.worldedit.command.tool.brush.GravityBrush;
import com.sk89q.worldedit.command.tool.brush.HollowSphereBrush;
import com.sk89q.worldedit.command.tool.brush.SmoothBrush;
import com.sk89q.worldedit.command.tool.brush.SphereBrush;
import com.sk89q.worldedit.extension.input.ParserContext;
import com.sk89q.worldedit.extent.clipboard.BlockArrayClipboard;
import com.sk89q.worldedit.extent.clipboard.Clipboard;
import com.sk89q.worldedit.extent.clipboard.io.ClipboardFormat;
import com.sk89q.worldedit.extent.clipboard.io.ClipboardFormats;
import com.sk89q.worldedit.extent.clipboard.io.ClipboardReader;
import com.sk89q.worldedit.function.mask.Mask;
import com.sk89q.worldedit.function.operation.ForwardExtentCopy;
import com.sk89q.worldedit.function.operation.Operations;
import com.sk89q.worldedit.function.pattern.Pattern;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.math.Vector3;
import com.sk89q.worldedit.math.transform.AffineTransform;
import com.sk89q.worldedit.regions.Region;
import com.sk89q.worldedit.regions.RegionSelector;
import com.sk89q.worldedit.regions.selector.CuboidRegionSelector;
import com.sk89q.worldedit.regions.selector.CylinderRegionSelector;
import com.sk89q.worldedit.regions.selector.Polygonal2DRegionSelector;
import com.sk89q.worldedit.regions.selector.SphereRegionSelector;
import com.sk89q.worldedit.session.ClipboardHolder;
import com.sk89q.worldedit.world.biome.BiomeType;
import com.sk89q.worldedit.world.block.BlockTypes;
import com.sk89q.worldedit.world.item.ItemType;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Biome;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.FileInputStream;
import java.nio.file.Path;
import java.util.Optional;

/**
 * Safe bridge for WorldEdit and FastAsyncWorldEdit (FAWE) operations.
 */
public class WorldEditHook {

    private final boolean fawePresent;

    public WorldEditHook() {
        this.fawePresent = Bukkit.getPluginManager().getPlugin("FastAsyncWorldEdit") != null;
    }

    public boolean isFawePresent() {
        return fawePresent;
    }

    public com.sk89q.worldedit.entity.Player adaptPlayer(Player player) {
        return BukkitAdapter.adapt(player);
    }

    public LocalSession getSession(Player player) {
        return WorldEdit.getInstance().getSessionManager().get(adaptPlayer(player));
    }

    public Optional<Region> getSelection(Player player) {
        try {
            com.sk89q.worldedit.entity.Player wePlayer = adaptPlayer(player);
            LocalSession session = WorldEdit.getInstance().getSessionManager().get(wePlayer);
            Region region = session.getSelection(wePlayer.getWorld());
            return Optional.ofNullable(region);
        } catch (IncompleteRegionException e) {
            return Optional.empty();
        }
    }

    /**
     * Executes //set &lt;pattern&gt; through WorldEdit's EditSession and records undo history.
     */
    public int applySetPattern(Player player, String patternInput) throws Exception {
        com.sk89q.worldedit.entity.Player wePlayer = adaptPlayer(player);
        LocalSession session = WorldEdit.getInstance().getSessionManager().get(wePlayer);
        Region region = session.getSelection(wePlayer.getWorld());

        ParserContext context = new ParserContext();
        context.setActor(wePlayer);
        context.setWorld(wePlayer.getWorld());
        context.setSession(session);

        Pattern pattern = WorldEdit.getInstance().getPatternFactory().parseFromInput(patternInput, context);
        int affected;
        try (EditSession editSession = WorldEdit.getInstance().newEditSession(wePlayer)) {
            affected = editSession.setBlocks(region, pattern);
            session.remember(editSession);
        }
        return affected;
    }

    /**
     * Executes //replace &lt;mask&gt; &lt;pattern&gt; through WorldEdit's EditSession and records undo history.
     */
    public int applyReplacePattern(Player player, String maskInput, String patternInput) throws Exception {
        com.sk89q.worldedit.entity.Player wePlayer = adaptPlayer(player);
        LocalSession session = WorldEdit.getInstance().getSessionManager().get(wePlayer);
        Region region = session.getSelection(wePlayer.getWorld());

        ParserContext context = new ParserContext();
        context.setActor(wePlayer);
        context.setWorld(wePlayer.getWorld());
        context.setSession(session);

        Mask mask = WorldEdit.getInstance().getMaskFactory().parseFromInput(maskInput, context);
        Pattern pattern = WorldEdit.getInstance().getPatternFactory().parseFromInput(patternInput, context);
        int affected;
        try (EditSession editSession = WorldEdit.getInstance().newEditSession(wePlayer)) {
            affected = editSession.replaceBlocks(region, mask, pattern);
            session.remember(editSession);
        }
        return affected;
    }

    /**
     * Triggers WorldEdit's native LocalSession#undo.
     */
    public boolean undo(Player player) {
        com.sk89q.worldedit.entity.Player wePlayer = adaptPlayer(player);
        LocalSession session = WorldEdit.getInstance().getSessionManager().get(wePlayer);
        EditSession undone = session.undo(session.getBlockBag(wePlayer), wePlayer);
        return undone != null;
    }

    /**
     * Triggers WorldEdit's native LocalSession#redo.
     */
    public boolean redo(Player player) {
        com.sk89q.worldedit.entity.Player wePlayer = adaptPlayer(player);
        LocalSession session = WorldEdit.getInstance().getSessionManager().get(wePlayer);
        EditSession redone = session.redo(session.getBlockBag(wePlayer), wePlayer);
        return redone != null;
    }

    /**
     * Returns WorldEdit's configured schematics directory.
     */
    public File getSchematicsDirectory(String customDirectory) {
        if (customDirectory != null && !customDirectory.isBlank()) {
            return new File(customDirectory);
        }
        WorldEdit we = WorldEdit.getInstance();
        Path dir = we.getWorkingDirectoryPath(we.getConfiguration().saveDir);
        return dir.toFile();
    }

    /**
     * Reads a schematic file into a Clipboard (safe to call asynchronously).
     */
    public Clipboard readClipboard(File file) throws Exception {
        ClipboardFormat format = ClipboardFormats.findByFile(file);
        if (format == null) {
            throw new IllegalArgumentException("Unsupported schematic format: " + file.getName());
        }
        try (FileInputStream fis = new FileInputStream(file);
             ClipboardReader reader = format.getReader(fis)) {
            return reader.read();
        }
    }

    /**
     * Sets the player's WorldEdit clipboard on the main thread.
     */
    public void setPlayerClipboard(Player player, Clipboard clipboard) {
        LocalSession session = getSession(player);
        session.setClipboard(new ClipboardHolder(clipboard));
    }

    public static String formatBounds(Region region) {
        BlockVector3 min = region.getMinimumPoint();
        BlockVector3 max = region.getMaximumPoint();
        return String.format("(%d, %d, %d) -> (%d, %d, %d)",
                min.x(), min.y(), min.z(), max.x(), max.y(), max.z());
    }

    private ParserContext createParserContext(com.sk89q.worldedit.entity.Player wePlayer, LocalSession session) {
        ParserContext context = new ParserContext();
        context.setActor(wePlayer);
        context.setWorld(wePlayer.getWorld());
        context.setSession(session);
        return context;
    }

    /**
     * Binds a WorldEdit brush to the player's held item type.
     */
    public void bindBrush(Player player, Material heldMaterial, String brushType,
                          String patternInput, double radius, String maskInput) throws Exception {
        com.sk89q.worldedit.entity.Player wePlayer = adaptPlayer(player);
        LocalSession session = WorldEdit.getInstance().getSessionManager().get(wePlayer);
        ItemType itemType = BukkitAdapter.asItemType(heldMaterial);
        if (itemType == null) {
            throw new IllegalArgumentException("Hold a tool or non-air item in your main hand.");
        }

        ParserContext ctx = createParserContext(wePlayer, session);
        Pattern pattern = WorldEdit.getInstance().getPatternFactory().parseFromInput(patternInput, ctx);
        Mask mask = (maskInput != null && !maskInput.isBlank())
                ? WorldEdit.getInstance().getMaskFactory().parseFromInput(maskInput, ctx)
                : null;

        Brush brush = switch (brushType.toLowerCase()) {
            case "cylinder" -> new CylinderBrush((int) Math.max(1, radius));
            case "smooth" -> new SmoothBrush(2);
            case "gravity" -> new GravityBrush(null);
            case "hollow_sphere" -> new HollowSphereBrush();
            default -> new SphereBrush();
        };

        BrushTool tool = session.getBrushTool(itemType);
        tool.setBrush(brush, "worldedit.brush." + brushType.toLowerCase());
        tool.setFill(pattern);
        tool.setSize(radius);
        tool.setMask(mask);
    }

    /**
     * Parses a WorldEdit Mask string and applies it as the player's global mask (//gmask).
     */
    public void applyGlobalMask(Player player, String maskInput) throws Exception {
        com.sk89q.worldedit.entity.Player wePlayer = adaptPlayer(player);
        LocalSession session = WorldEdit.getInstance().getSessionManager().get(wePlayer);
        if (maskInput == null || maskInput.isBlank()) {
            session.setMask(null);
            return;
        }
        ParserContext ctx = createParserContext(wePlayer, session);
        Mask mask = WorldEdit.getInstance().getMaskFactory().parseFromInput(maskInput, ctx);
        session.setMask(mask);
    }

    /**
     * Parses a WorldEdit Mask string and applies it to the BrushTool on the player's held item (//mask).
     */
    public void applyBrushMask(Player player, Material heldMaterial, String maskInput) throws Exception {
        ItemType itemType = BukkitAdapter.asItemType(heldMaterial);
        if (itemType == null) {
            throw new IllegalArgumentException("Hold a brush tool item in your main hand.");
        }
        com.sk89q.worldedit.entity.Player wePlayer = adaptPlayer(player);
        LocalSession session = WorldEdit.getInstance().getSessionManager().get(wePlayer);
        BrushTool tool = session.getBrushTool(itemType);
        if (maskInput == null || maskInput.isBlank()) {
            tool.setMask(null);
            return;
        }
        ParserContext ctx = createParserContext(wePlayer, session);
        Mask mask = WorldEdit.getInstance().getMaskFactory().parseFromInput(maskInput, ctx);
        tool.setMask(mask);
    }

    /**
     * Clears both the player's global mask and held brush mask (if holding a non-air item).
     */
    public void clearMasks(Player player) {
        com.sk89q.worldedit.entity.Player wePlayer = adaptPlayer(player);
        LocalSession session = WorldEdit.getInstance().getSessionManager().get(wePlayer);
        session.setMask(null);
        Material held = player.getInventory().getItemInMainHand().getType();
        if (!held.isAir()) {
            ItemType itemType = BukkitAdapter.asItemType(held);
            if (itemType != null) {
                try {
                    session.getBrushTool(itemType).setMask(null);
                } catch (Exception ignored) {
                }
            }
        }
    }

    /**
     * Copies or cuts the player's active selection into their WorldEdit clipboard.
     */
    public long copySelection(Player player, boolean cut) throws Exception {
        com.sk89q.worldedit.entity.Player wePlayer = adaptPlayer(player);
        LocalSession session = WorldEdit.getInstance().getSessionManager().get(wePlayer);
        Region region = session.getSelection(wePlayer.getWorld());

        BlockArrayClipboard clipboard = new BlockArrayClipboard(region);
        Location loc = player.getLocation();
        clipboard.setOrigin(BlockVector3.at(loc.getBlockX(), loc.getBlockY(), loc.getBlockZ()));

        try (EditSession editSession = WorldEdit.getInstance().newEditSession(wePlayer)) {
            ForwardExtentCopy copy = new ForwardExtentCopy(editSession, region, clipboard, region.getMinimumPoint());
            copy.setCopyingEntities(true);
            copy.setCopyingBiomes(true);
            if (cut) {
                copy.setRemovingEntities(true);
            }
            Operations.complete(copy);
            if (cut && BlockTypes.AIR != null) {
                editSession.setBlocks(region, BlockTypes.AIR.getDefaultState());
            }
            session.remember(editSession);
        }

        session.setClipboard(new ClipboardHolder(clipboard));
        return region.getVolume();
    }

    public void rotateClipboard(Player player, int degrees) throws Exception {
        LocalSession session = getSession(player);
        ClipboardHolder holder = session.getClipboard();
        AffineTransform transform = new AffineTransform().rotateY(-degrees);
        holder.setTransform(holder.getTransform().combine(transform));
    }

    public void flipClipboard(Player player, String axis) throws Exception {
        LocalSession session = getSession(player);
        ClipboardHolder holder = session.getClipboard();
        Vector3 scale = switch (axis.toLowerCase()) {
            case "x" -> Vector3.at(-1, 1, 1);
            case "y" -> Vector3.at(1, -1, 1);
            default -> Vector3.at(1, 1, -1);
        };
        AffineTransform transform = new AffineTransform().scale(scale);
        holder.setTransform(holder.getTransform().combine(transform));
    }

    public void pasteClipboard(Player player, boolean ignoreAir) throws Exception {
        com.sk89q.worldedit.entity.Player wePlayer = adaptPlayer(player);
        LocalSession session = WorldEdit.getInstance().getSessionManager().get(wePlayer);
        ClipboardHolder holder = session.getClipboard();
        Location loc = player.getLocation();
        BlockVector3 to = BlockVector3.at(loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());

        try (EditSession editSession = WorldEdit.getInstance().newEditSession(wePlayer)) {
            Operations.complete(holder.createPaste(editSession)
                    .to(to)
                    .ignoreAirBlocks(ignoreAir)
                    .build());
            session.remember(editSession);
        }
    }

    public Optional<BlockVector3> getClipboardDimensions(Player player) {
        try {
            ClipboardHolder holder = getSession(player).getClipboard();
            return Optional.of(holder.getClipboard().getDimensions());
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    public int setSelectionBiome(Player player, Biome biome) throws Exception {
        com.sk89q.worldedit.entity.Player wePlayer = adaptPlayer(player);
        LocalSession session = WorldEdit.getInstance().getSessionManager().get(wePlayer);
        Region region = session.getSelection(wePlayer.getWorld());
        BiomeType biomeType = BukkitAdapter.adapt(biome);

        int count = 0;
        try (EditSession editSession = WorldEdit.getInstance().newEditSession(wePlayer)) {
            for (BlockVector3 vec : region) {
                editSession.setBiome(vec, biomeType);
                count++;
            }
            session.remember(editSession);
        }
        return count;
    }

    public void expandSelectionVert(Player player) throws Exception {
        com.sk89q.worldedit.entity.Player wePlayer = adaptPlayer(player);
        LocalSession session = WorldEdit.getInstance().getSessionManager().get(wePlayer);
        Region region = session.getSelection(wePlayer.getWorld());
        int minY = player.getWorld().getMinHeight();
        int maxY = player.getWorld().getMaxHeight() - 1;
        region.expand(
                BlockVector3.at(0, maxY - region.getMaximumPoint().y(), 0),
                BlockVector3.at(0, minY - region.getMinimumPoint().y(), 0)
        );
        session.getRegionSelector(wePlayer.getWorld()).learnChanges();
    }

    public void expandSelection(Player player, int amount, String direction) throws Exception {
        com.sk89q.worldedit.entity.Player wePlayer = adaptPlayer(player);
        LocalSession session = WorldEdit.getInstance().getSessionManager().get(wePlayer);
        Region region = session.getSelection(wePlayer.getWorld());
        BlockVector3 delta = directionVector(player, direction).multiply(amount);
        region.expand(delta);
        session.getRegionSelector(wePlayer.getWorld()).learnChanges();
    }

    public void contractSelection(Player player, int amount, String direction) throws Exception {
        com.sk89q.worldedit.entity.Player wePlayer = adaptPlayer(player);
        LocalSession session = WorldEdit.getInstance().getSessionManager().get(wePlayer);
        Region region = session.getSelection(wePlayer.getWorld());
        BlockVector3 delta = directionVector(player, direction).multiply(amount);
        region.contract(delta);
        session.getRegionSelector(wePlayer.getWorld()).learnChanges();
    }

    public void shiftSelection(Player player, int amount, String direction) throws Exception {
        com.sk89q.worldedit.entity.Player wePlayer = adaptPlayer(player);
        LocalSession session = WorldEdit.getInstance().getSessionManager().get(wePlayer);
        Region region = session.getSelection(wePlayer.getWorld());
        BlockVector3 delta = directionVector(player, direction).multiply(amount);
        region.shift(delta);
        session.getRegionSelector(wePlayer.getWorld()).learnChanges();
    }

    public void setSelectionMode(Player player, String mode) {
        com.sk89q.worldedit.entity.Player wePlayer = adaptPlayer(player);
        LocalSession session = WorldEdit.getInstance().getSessionManager().get(wePlayer);
        com.sk89q.worldedit.world.World weWorld = wePlayer.getWorld();
        RegionSelector current = session.getRegionSelector(weWorld);
        RegionSelector next = switch (mode.toLowerCase()) {
            case "sphere" -> new SphereRegionSelector(current);
            case "cyl" -> new CylinderRegionSelector(current);
            case "poly" -> new Polygonal2DRegionSelector(current);
            default -> new CuboidRegionSelector(current);
        };
        session.setRegionSelector(weWorld, next);
    }

    public void selectCuboid(Player player, org.bukkit.World world, BlockVector3 pos1, BlockVector3 pos2) {
        com.sk89q.worldedit.entity.Player wePlayer = adaptPlayer(player);
        LocalSession session = WorldEdit.getInstance().getSessionManager().get(wePlayer);
        com.sk89q.worldedit.world.World weWorld = BukkitAdapter.adapt(world);
        CuboidRegionSelector selector = new CuboidRegionSelector(weWorld, pos1, pos2);
        session.setRegionSelector(weWorld, selector);
    }

    public int generateShape(Player player, String shape, String patternInput,
                             double radius, int height, boolean filled) throws Exception {
        com.sk89q.worldedit.entity.Player wePlayer = adaptPlayer(player);
        LocalSession session = WorldEdit.getInstance().getSessionManager().get(wePlayer);
        ParserContext ctx = createParserContext(wePlayer, session);
        Pattern pattern = WorldEdit.getInstance().getPatternFactory().parseFromInput(patternInput, ctx);
        Location loc = player.getLocation();
        BlockVector3 center = BlockVector3.at(loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());

        int affected;
        try (EditSession editSession = WorldEdit.getInstance().newEditSession(wePlayer)) {
            switch (shape.toLowerCase()) {
                case "sphere" -> affected = editSession.makeSphere(center, pattern, radius, radius, radius, filled);
                case "cylinder" -> affected = editSession.makeCylinder(center, pattern, radius, radius, height, filled);
                case "pyramid" -> affected = editSession.makePyramid(center, pattern, (int) Math.max(1, radius), filled);
                case "walls" -> {
                    Region region = session.getSelection(wePlayer.getWorld());
                    affected = editSession.makeWalls(region, pattern);
                }
                case "faces" -> {
                    Region region = session.getSelection(wePlayer.getWorld());
                    affected = editSession.makeFaces(region, pattern);
                }
                default -> throw new IllegalArgumentException("Unknown shape: " + shape);
            }
            session.remember(editSession);
        }
        return affected;
    }

    private BlockVector3 directionVector(Player player, String direction) {
        if (direction.equalsIgnoreCase("up")) return BlockVector3.at(0, 1, 0);
        if (direction.equalsIgnoreCase("down")) return BlockVector3.at(0, -1, 0);
        if (direction.equalsIgnoreCase("north")) return BlockVector3.at(0, 0, -1);
        if (direction.equalsIgnoreCase("south")) return BlockVector3.at(0, 0, 1);
        if (direction.equalsIgnoreCase("east")) return BlockVector3.at(1, 0, 0);
        if (direction.equalsIgnoreCase("west")) return BlockVector3.at(-1, 0, 0);

        // "facing"
        float pitch = player.getLocation().getPitch();
        if (pitch < -45) return BlockVector3.at(0, 1, 0);
        if (pitch > 45) return BlockVector3.at(0, -1, 0);
        float yaw = (player.getLocation().getYaw() % 360 + 360) % 360;
        if (yaw >= 315 || yaw < 45) return BlockVector3.at(0, 0, 1);
        if (yaw < 135) return BlockVector3.at(-1, 0, 0);
        if (yaw < 225) return BlockVector3.at(0, 0, -1);
        return BlockVector3.at(1, 0, 0);
    }
}
