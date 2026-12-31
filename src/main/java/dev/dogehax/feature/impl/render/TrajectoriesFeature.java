package dev.dogehax.feature.impl.render;

import java.util.ArrayList;
import java.util.List;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.ColorSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.settings.impl.ModeSetting;
import dev.dogehax.util.WorldRenderUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityEnderPearl;
import net.minecraft.entity.item.EntityExpBottle;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.entity.projectile.EntityEgg;
import net.minecraft.entity.projectile.EntityFishHook;
import net.minecraft.entity.projectile.EntityPotion;
import net.minecraft.entity.projectile.EntitySnowball;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBow;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;

public class TrajectoriesFeature extends Feature {

    public static ColorSetting color = new ColorSetting("Color", 0xFFFF9600);
    public static DoubleSetting lineWidth = new DoubleSetting("LineWidth", 1.5, 1.0, 4.0, 0.5);
    public static BooleanSetting fade = new BooleanSetting("Fade", true);
    public enum Landing { None, Cross, Box, Both }
    public static ModeSetting<Landing> landing = new ModeSetting<>("Landing", Landing.Both);
    public static ColorSetting landingColor = new ColorSetting("LandingColor", 0xFFFFFFFF);
    public static DoubleSetting ignoreFirstTicks = new DoubleSetting("IgnoreFirstTicks", 0, 0, 10, 1);
    public static BooleanSetting otherPlayers = new BooleanSetting("OtherPlayers", false);
    public static BooleanSetting firedProjectiles = new BooleanSetting("FiredProjectiles", false);

    // 0.25-block steps: few enough raytraces per arc, smooth enough to read
    private static final double STEP = 0.25;
    private static final int MAX_STEPS = 520;
    private static final double MAX_DISTANCE = 128.0;
    private static final double OTHER_RANGE_SQ = 32.0 * 32.0;

    private static class Arc {
        final List<Vec3d> points = new ArrayList<>();
        // tickStamps run parallel to points: one step is not a fixed fraction of a tick
        final List<Double> tickStamps = new ArrayList<>();
        Vec3d landing;
        int fromIndex;
    }

    private final List<Arc> arcs = new ArrayList<>();

    public TrajectoriesFeature() {
        super("Trajectories", Category.Render, "Predicts the trajectory of the held projectile");
        settings.add(color);
        settings.add(lineWidth);
        settings.add(fade);
        settings.add(landing);
        settings.add(landingColor);
        settings.add(ignoreFirstTicks);
        settings.add(otherPlayers);
        settings.add(firedProjectiles);
    }

    @Override
    public void onDisable() {
        arcs.clear();
    }

    @Override
    public void onUpdate() {
        arcs.clear();

        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null) return;
        if (mc.currentScreen != null) return;
        // stale viewerPos window right after a world load
        if (!WorldRenderUtil.overlaysReady()) return;

        ItemStack held = mc.player.inventory.getCurrentItem();
        if (held == null || held.func_190926_b() || launchFor(mc.player, held) == null) {
            ItemStack off = mc.player.getHeldItemOffhand();
            if (off != null && !off.func_190926_b()) held = off;
        }
        if (held != null && !held.func_190926_b()) {
            double[] launch = launchFor(mc.player, held);
            if (launch != null) {
                Arc own = new Arc();
                simulate(mc, own, mc.player.getPositionEyes(1.0F),
                        velocity(mc.player.rotationYaw, mc.player.rotationPitch - (float) launch[2], launch[0]),
                        launch[1]);
                int ticks = Math.max(0, ignoreFirstTicks.getSettingValue().intValue());
                boolean trimmed = false;
                for (int i = 0; i < own.tickStamps.size(); i++) {
                    if (own.tickStamps.get(i) >= ticks) {
                        own.fromIndex = i;
                        trimmed = true;
                        break;
                    }
                }
                if (!trimmed) {
                    // the whole arc is inside the ignored window: show nothing
                    own.fromIndex = own.tickStamps.size();
                }
                if (!own.points.isEmpty() || own.landing != null) arcs.add(own);
            }
        }

        if (otherPlayers.getSettingValue()) {
            for (EntityPlayer p : mc.world.playerEntities) {
                if (p == null || p == mc.player) continue;
                if (p.getDistanceSq(mc.player.posX, mc.player.posY, mc.player.posZ) > OTHER_RANGE_SQ) continue;
                ItemStack ph = p.getHeldItemMainhand();
                if (ph == null || ph.func_190926_b()) ph = p.getHeldItemOffhand();
                if (ph == null || ph.func_190926_b()) continue;
                double[] pl = launchFor(p, ph);
                if (pl == null) continue;
                Arc a = new Arc();
                simulate(mc, a, p.getPositionEyes(1.0F),
                        velocity(p.rotationYaw, p.rotationPitch - (float) pl[2], pl[0]), pl[1]);
                if (!a.points.isEmpty() || a.landing != null) arcs.add(a);
            }
        }

        if (firedProjectiles.getSettingValue()) {
            for (Entity e : mc.world.loadedEntityList) {
                if (e == null || e == mc.player) continue;
                if (!isPredictableProjectile(e)) continue;
                if (e.getDistanceSq(mc.player.posX, mc.player.posY, mc.player.posZ) > OTHER_RANGE_SQ) continue;
                Arc a = new Arc();
                double gravity = e instanceof EntityArrow ? 0.05 : 0.03;
                simulate(mc, a, new Vec3d(e.posX, e.posY, e.posZ),
                        new Vec3d(e.motionX, e.motionY, e.motionZ), gravity);
                if (!a.points.isEmpty() || a.landing != null) arcs.add(a);
            }
        }
    }

    @Override
    public void onRender3D(float partialTicks) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null) return;

        int argb = color.getSettingValue();
        // the arc starts at 15% alpha and reaches full alpha at the landing
        int startColor = argb;
        if (fade.getSettingValue()) {
            int a = argb >>> 24;
            startColor = (Math.round(a * 0.15F) << 24) | (argb & 0x00FFFFFF);
        }
        float width = Math.max(1.0F, lineWidth.getSettingValue().floatValue());

        Landing mark = landing.getSettingValue();
        List<AxisAlignedBB> markers = new ArrayList<>();
        List<double[]> crosses = new ArrayList<>();
        for (Arc a : arcs) {
            List<Vec3d> visible = a.points.subList(a.fromIndex, a.points.size());
            if (visible.size() >= 2) {
                WorldRenderUtil.drawPolyline(visible, startColor, argb, true, width);
            }
            if (a.landing != null && mark != Landing.None) {
                double lx = a.landing.xCoord, ly = a.landing.yCoord, lz = a.landing.zCoord;
                if (mark == Landing.Box || mark == Landing.Both) {
                    markers.add(new AxisAlignedBB(
                            lx - 0.125, ly - 0.125, lz - 0.125,
                            lx + 0.125, ly + 0.125, lz + 0.125));
                }
                if (mark == Landing.Cross || mark == Landing.Both) {
                    double r = 0.25;
                    crosses.add(new double[] { lx - r, ly, lz - r, lx + r, ly, lz + r });
                    crosses.add(new double[] { lx - r, ly, lz + r, lx + r, ly, lz - r });
                }
            }
        }
        if (!markers.isEmpty()) {
            WorldRenderUtil.drawBoxes(markers, landingColor.getSettingValue(), true);
        }
        if (!crosses.isEmpty()) {
            WorldRenderUtil.drawLines(crosses, landingColor.getSettingValue(), true, width);
        }
    }

    // returns {speed, gravity, pitchOffset} with the vanilla 1.12 launch values
    private static double[] launchFor(EntityPlayer player, ItemStack held) {
        Item item = held.getItem();
        if (item == Items.BOW) {
            // charge is not synced for other players, so assume a full draw
            int charge = player.isHandActive() ? player.getItemInUseMaxCount() : 20;
            return new double[] { 3.0 * ItemBow.getArrowVelocity(Math.max(1, charge)), 0.05, 0.0 };
        }
        if (item == Items.SNOWBALL || item == Items.EGG || item == Items.ENDER_PEARL) {
            return new double[] { 1.5, 0.03, 0.0 };
        }
        if (item == Items.SPLASH_POTION) {
            return new double[] { 0.5, 0.03, 20.0 };
        }
        if (item == Items.EXPERIENCE_BOTTLE) {
            return new double[] { 0.7, 0.03, 20.0 };
        }
        if (item == Items.FISHING_ROD) {
            return new double[] { 1.1, 0.03, 0.0 };
        }
        return null;
    }

    private static Vec3d velocity(float yaw, float pitch, double speed) {
        double dx = -MathHelper.sin(yaw * 0.017453292F) * MathHelper.cos(pitch * 0.017453292F);
        double dy = -MathHelper.sin(pitch * 0.017453292F);
        double dz = MathHelper.cos(yaw * 0.017453292F) * MathHelper.cos(pitch * 0.017453292F);
        return new Vec3d(dx, dy, dz).normalize().scale(speed);
    }

    private static void simulate(Minecraft mc, Arc out, Vec3d pos, Vec3d vel, double gravity) {
        for (int i = 0; i < MAX_STEPS; i++) {
            double velLen = vel.lengthVector();
            if (velLen < 1.0E-4) break;

            // dt is clamped: a tiny speed would give a huge dt and flip the drag term negative
            double dt = Math.min(STEP / velLen, 1.0);

            Vec3d next = pos.addVector(vel.xCoord * dt, vel.yCoord * dt, vel.zCoord * dt);

            RayTraceResult hit = mc.world.rayTraceBlocks(pos, next);
            if (hit != null && hit.hitVec != null) {
                out.landing = hit.hitVec;
                return;
            }

            if (distanceSq(pos, mc.player) > MAX_DISTANCE * MAX_DISTANCE) break;
            if (next.yCoord < 0.0 && pos.yCoord < 0.0) break;

            out.points.add(next);
            out.tickStamps.add(out.tickStamps.isEmpty() ? dt : out.tickStamps.get(out.tickStamps.size() - 1) + dt);

            double drag = 1.0 - 0.01 * dt;
            vel = new Vec3d(vel.xCoord * drag, vel.yCoord * drag - gravity * dt, vel.zCoord * drag);

            pos = next;
        }
    }

    private static boolean isPredictableProjectile(Entity e) {
        return e instanceof EntityArrow
                || e instanceof EntitySnowball
                || e instanceof EntityEgg
                || e instanceof EntityEnderPearl
                || e instanceof EntityPotion
                || e instanceof EntityExpBottle
                || e instanceof EntityFishHook;
    }

    private static double distanceSq(Vec3d pos, net.minecraft.entity.player.EntityPlayer player) {
        double dx = pos.xCoord - player.posX;
        double dy = pos.yCoord - player.posY;
        double dz = pos.zCoord - player.posZ;
        return dx * dx + dy * dy + dz * dz;
    }
}
