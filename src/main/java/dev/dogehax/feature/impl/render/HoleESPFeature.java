package dev.dogehax.feature.impl.render;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.ColorSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.util.WorldRenderUtil;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.List;

public class HoleESPFeature extends Feature {

    public static DoubleSetting range = new DoubleSetting("Range", 10, 1, 12, 1);
    public static DoubleSetting verticalRadius = new DoubleSetting("VerticalRadius", 3, 1, 12, 1);
    public static DoubleSetting minHeight = new DoubleSetting("MinHeight", 1, 1, 3, 1);
    public static BooleanSetting doubles = new BooleanSetting("Doubles", false);
    public static BooleanSetting ignoreOwn = new BooleanSetting("IgnoreOwn", false);
    public static BooleanSetting webs = new BooleanSetting("Webs", false);
    public static DoubleSetting height = new DoubleSetting("Height", 1.0, 0.1, 1.0, 0.05);
    public static ColorSetting safeColor = new ColorSetting("Safe", 0xFF3FBF6F);
    public static ColorSetting unsafeColor = new ColorSetting("Unsafe", 0xFFB03F3F);
    public static ColorSetting mixedColor = new ColorSetting("Mixed", 0xFFFF7F00);
    public static BooleanSetting showSafe = new BooleanSetting("ShowSafe", true);
    public static BooleanSetting showMixed = new BooleanSetting("ShowMixed", true);
    public static BooleanSetting showUnsafe = new BooleanSetting("ShowUnsafe", true);

    private static class Hole {
        final BlockPos pos;
        final BlockPos second;
        final boolean safe;
        final boolean mixed;

        Hole(BlockPos pos, BlockPos second, boolean safe, boolean mixed) {
            this.pos = pos;
            this.second = second;
            this.safe = safe;
            this.mixed = mixed;
        }
    }

    private final List<Hole> holes = new ArrayList<>(); // the last complete scan
    private final List<Hole> scanList = new ArrayList<>(); // the scan in progress
    private int lastX = Integer.MIN_VALUE, lastY = Integer.MIN_VALUE, lastZ = Integer.MIN_VALUE;
    private int rescanTimer; // counts down to a rescan while the player stands still
    // scan cursor: ring, cell and dy
    private int scanRing, scanCell, scanDy;
    private boolean scanning;
    // the scan stays centred on where it started; drifting more than 2 blocks queues a fresh one
    private int scanOriginX = Integer.MIN_VALUE, scanOriginY, scanOriginZ;
    private boolean restartPending;
    // positions checked per tick while scanning
    private static final int SCAN_SLICE = 2000;
    // ring cell tables for radius 0..12, walked innermost first
    private static final int[][][] RING_CELLS = buildRingCells();

    private static int[][][] buildRingCells() {
        int[][][] rings = new int[13][][];
        for (int ring = 0; ring <= 12; ring++) {
            int side = 2 * ring + 1;
            int count = ring == 0 ? 1 : side * side - (2 * ring - 1) * (2 * ring - 1);
            int[][] cells = new int[count][];
            int i = 0;
            for (int dx = -ring; dx <= ring; dx++) {
                for (int dz = -ring; dz <= ring; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) == ring) {
                        cells[i++] = new int[] { dx, dz };
                    }
                }
            }
            rings[ring] = cells;
        }
        return rings;
    }
    private Object lastWorld = null;

    public HoleESPFeature() {
        super("HoleESP", Category.Render, "Outlines safe and unsafe holes around you");
        settings.add(range);
        settings.add(verticalRadius);
        settings.add(minHeight);
        settings.add(doubles);
        settings.add(ignoreOwn);
        settings.add(webs);
        settings.add(height);
        settings.add(safeColor);
        settings.add(unsafeColor);
        settings.add(mixedColor);
        settings.add(showSafe);
        settings.add(showMixed);
        settings.add(showUnsafe);
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null) {
            holes.clear();
            holesGeneration++;
            return;
        }

        int floorX = (int) Math.floor(mc.player.posX);
        int floorY = (int) Math.floor(mc.player.posY);
        int floorZ = (int) Math.floor(mc.player.posZ);
        if (lastWorld != mc.world) {
            // coordinates repeat between worlds, so the last position must not carry over
            lastWorld = mc.world;
            lastX = lastY = lastZ = Integer.MIN_VALUE;
            holes.clear();
            holesGeneration++;
            scanning = false;
        }

        boolean moved = floorX != lastX || floorY != lastY || floorZ != lastZ;
        if (moved) {
            lastX = floorX;
            lastY = floorY;
            lastZ = floorZ;
            // a scan in progress keeps running while the player stays within 2 blocks of its origin
            int drift = Math.max(Math.abs(floorX - scanOriginX),
                    Math.max(Math.abs(floorY - scanOriginY), Math.abs(floorZ - scanOriginZ)));
            if (!scanning) {
                startScan(floorX, floorY, floorZ);
            } else if (drift > 2) {
                restartPending = true;
            }
        } else if (!scanning && --rescanTimer <= 0) {
            // blocks can change while the player stands still: revalidate every two seconds
            startScan(floorX, floorY, floorZ);
        }

        if (scanning) {
            stepScan(mc, floorX, floorY, floorZ);
        }
    }

    private void startScan(int originX, int originY, int originZ) {
        scanning = true;
        restartPending = false;
        scanOriginX = originX;
        scanOriginY = originY;
        scanOriginZ = originZ;
        scanRing = 0;
        scanCell = 0;
        scanDy = -Math.max(1, verticalRadius.getSettingValue().intValue());
        scanList.clear();
    }

    private void stepScan(Minecraft mc, int floorX, int floorY, int floorZ) {
        int r = Math.max(1, Math.min(12, range.getSettingValue().intValue()));
        int vr = Math.max(1, verticalRadius.getSettingValue().intValue());
        int headroom = Math.max(1, minHeight.getSettingValue().intValue());
        int budget = SCAN_SLICE;

        while (scanRing <= r && budget > 0) {
            int[][] cells = RING_CELLS[scanRing];
            while (scanCell < cells.length) {
                int dx = cells[scanCell][0];
                int dz = cells[scanCell][1];
                while (scanDy <= vr) {
                    budget--; // every inspected column costs one, hit or miss
                    BlockPos pos = new BlockPos(scanOriginX + dx, scanOriginY + scanDy, scanOriginZ + dz);
                    scanDy++;
                    if (!insideOk(mc, pos)) continue;
                    if (ignoreOwn.getSettingValue() && pos.getX() == floorX
                            && pos.getY() == floorY && pos.getZ() == floorZ) continue;
                    if (!hasHeadroom(mc, pos, headroom)) continue;
                    if (isHole(mc, pos)) {
                        // safe: every wall and the floor is blast-proof; mixed: some of them
                        boolean allBlast = blastProof(mc, pos.down());
                        boolean anyBlast = allBlast;
                        for (net.minecraft.util.EnumFacing dir : net.minecraft.util.EnumFacing.HORIZONTALS) {
                            boolean blast = blastProof(mc, pos.offset(dir));
                            allBlast &= blast;
                            anyBlast |= blast;
                        }
                        boolean safe = allBlast;
                        boolean mixed = !allBlast && anyBlast;
                        scanList.add(new Hole(pos, null, safe, mixed));
                        continue;
                    }
                    if (!doubles.getSettingValue()) continue;
                    // only east and south are checked so every pair is emitted once
                    Hole dbl = doubleHole(mc, pos, net.minecraft.util.EnumFacing.EAST, floorX, floorY, floorZ, headroom);
                    if (dbl == null) {
                        dbl = doubleHole(mc, pos, net.minecraft.util.EnumFacing.SOUTH, floorX, floorY, floorZ, headroom);
                    }
                    if (dbl != null) scanList.add(dbl);
                }
                scanCell++;
                scanDy = -vr;
                if (budget <= 0) return;
            }
            scanRing++;
            scanCell = 0;
        }
        // scan complete: move the results into holes
        scanning = false;
        holes.clear();
        holes.addAll(scanList);
        scanList.clear();
        holesGeneration++;
        rescanTimer = 40; // two seconds until the next rescan while standing still
        if (restartPending) {
            int px = (int) Math.floor(mc.player.posX);
            int py = (int) Math.floor(mc.player.posY);
            int pz = (int) Math.floor(mc.player.posZ);
            startScan(px, py, pz);
            stepScan(mc, px, py, pz);
        }
    }

    @Override
    public void onRender3D(float partialTicks) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null) return;
        // stale viewerPos window right after a world load
        if (!WorldRenderUtil.overlaysReady()) return;

        double boxHeight = Math.max(0.1, height.getSettingValue());
        boolean rebuild = boxedForHeight != boxHeight || boxedForGeneration != holesGeneration;
        if (rebuild) {
            boxedForHeight = boxHeight;
            boxedForGeneration = holesGeneration;
            boxedHoles.clear();
            for (Hole hole : holes) {
                BlockPos pos = hole.pos;
                double x1 = pos.getX(), z1 = pos.getZ(), x2 = pos.getX() + 1.0, z2 = pos.getZ() + 1.0;
                if (hole.second != null) {
                    x1 = Math.min(pos.getX(), hole.second.getX());
                    z1 = Math.min(pos.getZ(), hole.second.getZ());
                    x2 = Math.max(pos.getX(), hole.second.getX()) + 1.0;
                    z2 = Math.max(pos.getZ(), hole.second.getZ()) + 1.0;
                }
                AxisAlignedBB bb = new AxisAlignedBB(x1, pos.getY(), z1, x2, pos.getY() + boxHeight, z2);
                java.util.List<AxisAlignedBB> bucket = boxedHoles.get(boxKey(hole));
                if (bucket == null) {
                    bucket = new java.util.ArrayList<>();
                    boxedHoles.put(boxKey(hole), bucket);
                }
                bucket.add(bb);
            }
        }
        WorldRenderUtil.drawBoxes(showUnsafe.getSettingValue() ? boxedHoles.get(KEY_UNSAFE) : java.util.Collections.emptyList(),
                unsafeColor.getSettingValue(), true);
        WorldRenderUtil.drawBoxes(showMixed.getSettingValue() ? boxedHoles.get(KEY_MIXED) : java.util.Collections.emptyList(),
                mixedColor.getSettingValue(), true);
        WorldRenderUtil.drawBoxes(showSafe.getSettingValue() ? boxedHoles.get(KEY_SAFE) : java.util.Collections.emptyList(),
                safeColor.getSettingValue(), true);
    }

    private static final Integer KEY_SAFE = Integer.valueOf(0), KEY_MIXED = Integer.valueOf(1), KEY_UNSAFE = Integer.valueOf(2);

    private static Integer boxKey(Hole hole) {
        return hole.safe ? KEY_SAFE : hole.mixed ? KEY_MIXED : KEY_UNSAFE;
    }

    private static final java.util.Map<Integer, java.util.List<AxisAlignedBB>> boxedHoles =
                    new java.util.HashMap<>();
    private static double boxedForHeight = -1;
    private static int boxedForGeneration;
    // bumped on every change to holes; the render cache is keyed on it
    private static int holesGeneration = 1;

    @Override
    public void onDisable() {
        super.onDisable();
        holes.clear();
        scanList.clear();
        scanning = false;
        holesGeneration++;
        lastX = lastY = lastZ = Integer.MIN_VALUE;
    }

    private static boolean isHole(Minecraft mc, BlockPos pos) {
        if (!isSolid(mc, pos.down())) return false;
        return isSolid(mc, pos.north()) && isSolid(mc, pos.south())
                && isSolid(mc, pos.east()) && isSolid(mc, pos.west());
    }

    private boolean insideOk(Minecraft mc, BlockPos pos) {
        if (mc.world.isAirBlock(pos)) return true;
        return webs.getSettingValue() && mc.world.getBlockState(pos).getBlock() == Blocks.WEB;
    }

    // the standing block counts as the first, so only the h-1 blocks above it are checked
    private static boolean hasHeadroom(Minecraft mc, BlockPos pos, int h) {
        for (int i = 1; i < h; i++) {
            if (!mc.world.isAirBlock(pos.up(i))) return false;
        }
        return true;
    }

    private Hole doubleHole(Minecraft mc, BlockPos pos, net.minecraft.util.EnumFacing dir,
            int playerX, int playerY, int playerZ, int headroom) {
        // pos may have no floor (isHole already failed), so both columns need their own floor check
        if (!isSolid(mc, pos.down())) return null;
        BlockPos n = pos.offset(dir);
        if (!insideOk(mc, n)) return null;
        if (!hasHeadroom(mc, n, headroom)) return null;
        if (!isSolid(mc, n.down())) return null;
        for (net.minecraft.util.EnumFacing f : net.minecraft.util.EnumFacing.HORIZONTALS) {
            // the shared side between the two columns is air by design
            if (f != dir && !isSolid(mc, pos.offset(f))) return null;
            if (f != dir.getOpposite() && !isSolid(mc, n.offset(f))) return null;
        }
        if (ignoreOwn.getSettingValue() && n.getX() == playerX
                && n.getY() == playerY && n.getZ() == playerZ) return null;
        boolean allBlast = blastProof(mc, pos.down()) && blastProof(mc, n.down());
        boolean anyBlast = allBlast;
        for (net.minecraft.util.EnumFacing f : net.minecraft.util.EnumFacing.HORIZONTALS) {
            if (f != dir) {
                boolean blast = blastProof(mc, pos.offset(f));
                allBlast &= blast;
                anyBlast |= blast;
            }
            if (f != dir.getOpposite()) {
                boolean blast = blastProof(mc, n.offset(f));
                allBlast &= blast;
                anyBlast |= blast;
            }
        }
        return new Hole(pos, n, allBlast, !allBlast && anyBlast);
    }

    private static boolean isSolid(Minecraft mc, BlockPos pos) {
        IBlockState state = mc.world.getBlockState(pos);
        if (state.getMaterial() == net.minecraft.block.material.Material.AIR) return false;
        return state.getBlock().isOpaqueCube(state);
    }

    private static boolean blastProof(Minecraft mc, BlockPos pos) {
        IBlockState state = mc.world.getBlockState(pos);
        return state.getBlock() == Blocks.OBSIDIAN || state.getBlock() == Blocks.BEDROCK;
    }

    @Override
    public void onWorldUnload() {
        lastWorld = null;
    }
}
