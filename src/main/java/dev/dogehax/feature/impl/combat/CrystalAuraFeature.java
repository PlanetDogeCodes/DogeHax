package dev.dogehax.feature.impl.combat;

import dev.dogehax.Category;
import dev.dogehax.event.Event;
import dev.dogehax.event.impl.EventReceivePacket;
import dev.dogehax.feature.Feature;
import dev.dogehax.feature.impl.player.AutoEatFeature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.settings.impl.ModeSetting;
import dev.dogehax.settings.impl.PresetSetting;
import dev.dogehax.util.BlockUtils;
import dev.dogehax.util.DamageUtils;
import dev.dogehax.util.EntityHelper;
import dev.dogehax.util.InvUtils;
import dev.dogehax.util.WorldRenderUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.item.EntityEnderCrystal;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.CPacketAnimation;
import net.minecraft.network.play.client.CPacketUseEntity;
import net.minecraft.network.play.server.SPacketSpawnObject;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class CrystalAuraFeature extends Feature {

    public enum SwitchMode { Normal, Silent, None }

    public enum Preset { Safe, Balanced, Rage, Custom }

    public static PresetSetting<Preset> preset = new PresetSetting<>("Preset", Preset.Balanced, p -> applyPreset(p));

    public static DoubleSetting targetRange = new DoubleSetting("TargetRange", 10, 1, 16, 0.5);

    public static dev.dogehax.settings.impl.EntityFilterSetting filter =
            new dev.dogehax.settings.impl.EntityFilterSetting("Filter");
    public static DoubleSetting minDamage = new DoubleSetting("MinDamage", 6, 0, 36, 0.5);
    public static DoubleSetting maxSelfDamage = new DoubleSetting("MaxSelfDamage", 6, 0, 36, 0.5);
    public static BooleanSetting antiSuicide = new BooleanSetting("AntiSuicide", true);
    public static BooleanSetting ignoreNakeds = new BooleanSetting("IgnoreNakeds", false);
    public static BooleanSetting predictMovement = new BooleanSetting("PredictMovement", true);
    public static DoubleSetting predictTicks = new DoubleSetting("PredictTicks", 2, 1, 5, 1);
    public static BooleanSetting rotate = new BooleanSetting("Rotate", true);
    public static DoubleSetting pauseHealth = new DoubleSetting("PauseHealth", 5, 0, 36, 1);
    public static ModeSetting<SwitchMode> switchMode = new ModeSetting<>("SwitchMode", SwitchMode.Normal);
    public static BooleanSetting noGapSwitch = new BooleanSetting("NoGapSwitch", true);
    public static BooleanSetting noBowSwitch = new BooleanSetting("NoBowSwitch", true);
    public static DoubleSetting switchDelay = new DoubleSetting("SwitchDelay", 0, 0, 20, 1);
    public static BooleanSetting place = new BooleanSetting("Place", true);
    public static DoubleSetting placeRange = new DoubleSetting("PlaceRange", 4.5, 0.5, 6, 0.25);
    public static DoubleSetting placeWallsRange = new DoubleSetting("PlaceWallsRange", 6, 0, 6, 0.25);
    public static DoubleSetting placeDelay = new DoubleSetting("PlaceDelay", 0, 0, 20, 1);
    public static BooleanSetting multiPlace = new BooleanSetting("MultiPlace", true);
    public static DoubleSetting multiPlaceLimit = new DoubleSetting("MultiPlaceLimit", 2, 1, 4, 1);
    public static BooleanSetting support = new BooleanSetting("Support", false);
    public static BooleanSetting renderPlace = new BooleanSetting("RenderPlace", true);
    public static BooleanSetting breakCrystals = new BooleanSetting("Break", true);
    public static DoubleSetting breakRange = new DoubleSetting("BreakRange", 4.5, 0.5, 6, 0.25);
    // vanilla drops a blind attack past 3 blocks; the aura swings anyway, within this range
    public static DoubleSetting breakWallsRange = new DoubleSetting("BreakWallsRange", 6, 0, 6, 0.25);
    public static DoubleSetting breakDelay = new DoubleSetting("BreakDelay", 0, 0, 20, 1);
    public static BooleanSetting multiBreak = new BooleanSetting("MultiBreak", true);
    public static DoubleSetting multiBreakLimit = new DoubleSetting("MultiBreakLimit", 4, 1, 8, 1);
    public static BooleanSetting smartDelay = new BooleanSetting("SmartDelay", false);
    public static BooleanSetting onlyBreakOwn = new BooleanSetting("OnlyBreakOwn", false);
    public static DoubleSetting ticksExisted = new DoubleSetting("TicksExisted", 0, 0, 10, 1);
    public static BooleanSetting facePlace = new BooleanSetting("FacePlace", true);
    public static DoubleSetting facePlaceHealth = new DoubleSetting("FacePlaceHealth", 8, 1, 36, 1);
    public static BooleanSetting facePlaceMissingArmor = new BooleanSetting("FacePlaceMissingArmor", false);
    public static DoubleSetting facePlaceDurability = new DoubleSetting("FacePlaceDurability", 2, 1, 100, 1);
    public static BooleanSetting pauseOnEat = new BooleanSetting("PauseOnEat", true);

    private int placeTimer = 0;
    private int breakTimer = 0;
    private int supportCooldown = 0;
    private int switchTimer = 0;
    private Object lastWorld;

    private final List<BlockPos> ownPlacements = new ArrayList<>();
    // (x, y, z, expiry ms) per placement marker
    private final List<long[]> renderMarkers = new ArrayList<>();
    // crystals seen spawning (SPacketSpawnObject 51): these break first
    private final Set<Integer> freshCrystalIds = new HashSet<>();
    private final Map<BlockPos, Long> recentPlaceClicks = new HashMap<>();
    // base -> (expiry << 1 | valid): the blocks of a base, cached briefly; the entity check runs live
    private final Map<BlockPos, Long> baseCache = new HashMap<>();

    public CrystalAuraFeature() {
        super("CrystalAura", Category.Combat,
                "Places and detonates ender crystals around your target");
        settings.add(preset);
        settings.add(targetRange);
        settings.add(filter);
        settings.add(minDamage);
        settings.add(maxSelfDamage);
        settings.add(antiSuicide);
        settings.add(ignoreNakeds);
        settings.add(predictMovement);
        settings.add(predictTicks);
        settings.add(rotate);
        settings.add(pauseHealth);
        settings.add(switchMode);
        settings.add(noGapSwitch);
        settings.add(noBowSwitch);
        settings.add(switchDelay);
        settings.add(place);
        settings.add(placeRange);
        settings.add(placeWallsRange);
        settings.add(placeDelay);
        settings.add(multiPlace);
        settings.add(multiPlaceLimit);
        settings.add(support);
        settings.add(renderPlace);
        settings.add(breakCrystals);
        settings.add(breakRange);
        settings.add(breakWallsRange);
        settings.add(breakDelay);
        settings.add(multiBreak);
        settings.add(multiBreakLimit);
        settings.add(smartDelay);
        settings.add(onlyBreakOwn);
        settings.add(ticksExisted);
        settings.add(facePlace);
        settings.add(facePlaceHealth);
        settings.add(facePlaceMissingArmor);
        settings.add(facePlaceDurability);
        settings.add(pauseOnEat);
    }

    private static void applyPreset(Preset p) {
        switch (p) {
            case Safe:
                placeRange.setSettingValue(4.25);
                placeWallsRange.setSettingValue(3.0);
                placeDelay.setSettingValue(2.0);
                breakRange.setSettingValue(4.4);
                breakWallsRange.setSettingValue(3.0);
                breakDelay.setSettingValue(2.0);
                switchDelay.setSettingValue(2.0);
                multiPlace.setSettingValue(false);
                multiPlaceLimit.setSettingValue(1.0);
                multiBreak.setSettingValue(false);
                multiBreakLimit.setSettingValue(2.0);
                support.setSettingValue(false);
                smartDelay.setSettingValue(true);
                antiSuicide.setSettingValue(true);
                rotate.setSettingValue(true);
                pauseOnEat.setSettingValue(true);
                break;
            case Balanced:
                placeRange.setSettingValue(4.5);
                placeWallsRange.setSettingValue(6.0);
                placeDelay.setSettingValue(0.0);
                breakRange.setSettingValue(4.5);
                breakWallsRange.setSettingValue(6.0);
                breakDelay.setSettingValue(0.0);
                switchDelay.setSettingValue(0.0);
                multiPlace.setSettingValue(true);
                multiPlaceLimit.setSettingValue(2.0);
                multiBreak.setSettingValue(true);
                multiBreakLimit.setSettingValue(4.0);
                smartDelay.setSettingValue(false);
                break;
            case Rage:
                placeRange.setSettingValue(5.75);
                placeWallsRange.setSettingValue(6.0);
                placeDelay.setSettingValue(0.0);
                breakRange.setSettingValue(5.75);
                breakWallsRange.setSettingValue(6.0);
                breakDelay.setSettingValue(0.0);
                switchDelay.setSettingValue(0.0);
                multiPlace.setSettingValue(true);
                multiPlaceLimit.setSettingValue(3.0);
                multiBreak.setSettingValue(true);
                multiBreakLimit.setSettingValue(6.0);
                smartDelay.setSettingValue(false);
                break;
            case Custom:
            default:
                break;
        }
    }

    @Override
    public void onUpdate() {
        if (AutoEatFeature.pauseAuras.getSettingValue() && AutoEatFeature.isEating()) return;

        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null || mc.playerController == null) return;
        if (mc.player.isSpectator()) return;
        // no screen pause: the aura keeps working behind an open gui

        if (lastWorld != mc.world) {
            lastWorld = mc.world;
            ownPlacements.clear();
            renderMarkers.clear();
            freshCrystalIds.clear();
            recentPlaceClicks.clear();
            baseCache.clear();
        }
        if (pauseOnEat.getSettingValue() && mc.player.isHandActive()) return;
        if (mc.player.getHealth() + mc.player.getAbsorptionAmount() <= pauseHealth.getSettingValue()) return;

        if (placeTimer > 0) placeTimer--;
        if (breakTimer > 0) breakTimer--;
        if (supportCooldown > 0) supportCooldown--;
        if (switchTimer > 0) switchTimer--;

        long now = System.currentTimeMillis();
        Iterator<long[]> markerIt = renderMarkers.iterator();
        while (markerIt.hasNext()) {
            if (markerIt.next()[3] < now) markerIt.remove();
        }
        if (ownPlacements.size() > 64) ownPlacements.subList(0, ownPlacements.size() - 64).clear();
        Iterator<Map.Entry<BlockPos, Long>> thrashIt = recentPlaceClicks.entrySet().iterator();
        while (thrashIt.hasNext()) {
            if (thrashIt.next().getValue() < now - 350L) thrashIt.remove();
        }

        try {
            List<EntityPlayer> targets = findTargets(mc);
            if (targets.isEmpty()) return;
            boolean facePlacing = shouldFacePlace(mc, targets);

            // break before place
            if (breakCrystals.getSettingValue() && breakTimer == 0 && switchTimer == 0) {
                if (doBreak(mc, targets, facePlacing)) breakTimer = breakDelay.getSettingValue().intValue();
            }
            if (place.getSettingValue() && placeTimer == 0) {
                if (doPlace(mc, targets, facePlacing)) placeTimer = placeDelay.getSettingValue().intValue();
            }
        } finally {
            // cleared at the end: spawn packets arrive after this update, so doBreak must see them first
            freshCrystalIds.clear();
        }
    }

    // the event fires before the entity joins the world, so only the id is recorded
    @Override
    public void onEvent(Event e) {
        if (!(e instanceof EventReceivePacket recv)) return;
        Packet<?> p = recv.getPacket();
        if (p instanceof SPacketSpawnObject spawn && spawn.getType() == 51) {
            if (freshCrystalIds.size() < 256) freshCrystalIds.add(spawn.getEntityID());
            return;
        }
        // a changed block can make or break a base: drop its cached check
        if (p instanceof net.minecraft.network.play.server.SPacketBlockChange change) {
            forgetBase(change.getBlockPosition());
        } else if (p instanceof net.minecraft.network.play.server.SPacketMultiBlockChange multi) {
            for (net.minecraft.network.play.server.SPacketMultiBlockChange.BlockUpdateData u : multi.getChangedBlocks()) {
                forgetBase(u.getPos());
            }
        } else if (p instanceof net.minecraft.network.play.server.SPacketExplosion boom) {
            for (BlockPos b : boom.getAffectedBlockPositions()) {
                forgetBase(b);
            }
        }
    }

    private void forgetBase(BlockPos pos) {
        baseCache.remove(pos);
        baseCache.remove(pos.down());
        baseCache.remove(pos.down(2));
    }

    @Override
    public void onDisable() {
        super.onDisable();
        placeTimer = 0;
        breakTimer = 0;
        supportCooldown = 0;
        switchTimer = 0;
        renderMarkers.clear();
        ownPlacements.clear();
        freshCrystalIds.clear();
        recentPlaceClicks.clear();
        baseCache.clear();
    }

    @Override
    public void onRender3D(float partialTicks) {
        if (renderMarkers.isEmpty()) return;
        if (!WorldRenderUtil.overlaysReady()) return;
        long now = System.currentTimeMillis();
        List<AxisAlignedBB> batch = new ArrayList<>(renderMarkers.size());
        for (long[] m : renderMarkers) {
            if (m[3] < now) continue;
            batch.add(new AxisAlignedBB(m[0], m[1], m[2], m[0] + 1.0, m[1] + 1.0, m[2] + 1.0));
        }
        WorldRenderUtil.drawBoxes(batch, 0x8000FFC8, true);
    }

    private static List<EntityPlayer> findTargets(Minecraft mc) {
        List<EntityPlayer> list = new ArrayList<>();
        double rangeSq = targetRange.getSettingValue() * targetRange.getSettingValue();
        for (Object o : mc.world.playerEntities) {
            EntityPlayer p = (EntityPlayer) o;
            if (p == mc.player || p.isDead || p.getHealth() <= 0.0F) continue;
            if (p.isSpectator()) continue;
            if (EntityHelper.isFriend(p)) continue;
            if (mc.player.getDistanceSqToEntity(p) > rangeSq) continue;
            if (ignoreNakeds.getSettingValue() && isNaked(p)) continue;
            if (!filter.passes(p)) continue;
            list.add(p);
        }
        return list;
    }

    private static boolean isNaked(EntityPlayer p) {
        if (!p.getHeldItemMainhand().func_190926_b()) return false;
        if (!p.getHeldItemOffhand().func_190926_b()) return false;
        for (int i = 0; i < 4; i++) {
            if (!p.inventory.armorInventory.get(i).func_190926_b()) return false;
        }
        return true;
    }

    private static boolean shouldFacePlace(Minecraft mc, List<EntityPlayer> targets) {
        if (!facePlace.getSettingValue()) return false;
        for (EntityPlayer t : targets) {
            if (t.getHealth() + t.getAbsorptionAmount() <= facePlaceHealth.getSettingValue()) return true;
            if (facePlaceMissingArmor.getSettingValue() && hasMissingArmor(t)) return true;
            if (hasWornArmor(t)) return true; // nearly-broken armor check inside
        }
        return false;
    }

    private static boolean hasMissingArmor(EntityPlayer p) {
        for (int i = 0; i < 4; i++) {
            if (p.inventory.armorInventory.get(i).func_190926_b()) return true;
        }
        return false;
    }

    private static boolean hasWornArmor(EntityPlayer p) {
        double threshold = facePlaceDurability.getSettingValue();
        for (int i = 0; i < 4; i++) {
            ItemStack s = p.inventory.armorInventory.get(i);
            if (s.func_190926_b() || s.getMaxDamage() <= 0) continue;
            double pct = (s.getMaxDamage() - s.getItemDamage()) * 100.0D / s.getMaxDamage();
            if (pct <= threshold) return true;
        }
        return false;
    }

    // face placing lowers the floor to 1.5
    private double effectiveMinDamage(boolean facePlacing) {
        double min = minDamage.getSettingValue();
        return facePlacing ? Math.min(min, 1.5) : min;
    }

    private static Vec3d aimPoint(EntityPlayer t) {
        if (predictMovement.getSettingValue()) {
            return EntityHelper.predict(t, Math.max(1, predictTicks.getSettingValue().intValue()));
        }
        return new Vec3d(t.posX, t.posY, t.posZ);
    }

    // raw CPacketUseEntity attacks, freshest spawn first, up to MultiBreakLimit per tick
    private boolean doBreak(Minecraft mc, List<EntityPlayer> targets, boolean facePlacing) {
        Vec3d[] aims = aimPoints(targets);
        double rangeSq = breakRange.getSettingValue() * breakRange.getSettingValue();
        double wallsSq = breakWallsRange.getSettingValue() * breakWallsRange.getSettingValue();
        int limit = multiBreak.getSettingValue()
                ? Math.max(1, multiBreakLimit.getSettingValue().intValue()) : 1;

        final class Scored {
            final EntityEnderCrystal c;
            final double dmg;
            final double self; // the burst's AntiSuicide budget adds these up
            final boolean fresh;
            final boolean reaches; // the server only acts on a visible or close target

            Scored(EntityEnderCrystal c, double dmg, double self, boolean fresh, boolean reaches) {
                this.c = c;
                this.dmg = dmg;
                this.self = self;
                this.fresh = fresh;
                this.reaches = reaches;
            }
        }
        List<Scored> queue = new ArrayList<>();

        for (Object o : mc.world.loadedEntityList) {
            if (!(o instanceof EntityEnderCrystal)) continue;
            EntityEnderCrystal c = (EntityEnderCrystal) o;
            if (c.isDead || c.ticksExisted < ticksExisted.getSettingValue().intValue()) continue;
            double distSq = mc.player.getDistanceSqToEntity(c);
            if (distSq > rangeSq) continue;
            boolean seen = mc.player.canEntityBeSeen(c);
            if (!seen && distSq > wallsSq) continue;
            if (onlyBreakOwn.getSettingValue() && !isOwnPlacement(c)) continue;

            Vec3d center = new Vec3d(c.posX, c.posY, c.posZ);
            double self = DamageUtils.crystalDamage(mc.player, center);
            if (self > maxSelfDamage.getSettingValue()) continue;
            if (antiSuicide.getSettingValue()
                    && self >= mc.player.getHealth() + mc.player.getAbsorptionAmount()) continue;

            double dmg = damageToBestTarget(targets, aims, center, smartDelay.getSettingValue());
            if (dmg >= effectiveMinDamage(facePlacing)) {
                queue.add(new Scored(c, dmg, self, freshCrystalIds.contains(c.getEntityId()), seen || distSq <= 9.0D));
            }
        }

        if (queue.isEmpty()) return false;

        queue.sort((a, b) -> {
            if (a.fresh != b.fresh) return a.fresh ? -1 : 1; // fresh spawns sort first
            return Double.compare(b.dmg, a.dmg); // then raw damage
        });

        int swung = 0;
        boolean reset = false;
        // hurt resistance makes a burst cost its worst crystal, not the sum of all of them
        double queuedSelf = 0.0D;
        for (Scored s : queue) {
            if (swung >= limit) break;
            if (antiSuicide.getSettingValue()
                    && Math.max(queuedSelf, s.self) >= mc.player.getHealth() + mc.player.getAbsorptionAmount()) {
                continue; // over the health budget: skip just this crystal
            }
            // the aim packet goes out before the attacks: a camera write alone only reaches the wire at end of tick
            if (swung == 0 && rotate.getSettingValue()) {
                BlockUtils.aimPacket(mc, new Vec3d(s.c.posX, s.c.posY + 0.5, s.c.posZ));
            }
            if (MaceKillFeature.preAttackPacket(s.c)) {
                mc.player.connection.sendPacket(new CPacketUseEntity(s.c));
                swung++;
                queuedSelf = Math.max(queuedSelf, s.self);
                reset |= s.reaches;
            }
        }

        if (swung > 0) {
            mc.player.swingArm(EnumHand.MAIN_HAND);
            // the server drops attacks it cannot see or reach, so only real hits reset the cooldown
            if (reset) {
                mc.player.resetCooldown();
                dev.dogehax.util.RotationUtil.noteSwing();
            }
        }
        return swung > 0;
    }

    // aims[i] is the predicted position of targets[i]
    private static double damageToBestTarget(List<EntityPlayer> targets, Vec3d[] aims, Vec3d center, boolean smart) {
        double best = 0.0D;
        for (int i = 0; i < targets.size(); i++) {
            if (smart && targets.get(i).hurtTime > 0) continue; // the damage would be cancelled anyway
            double d = DamageUtils.crystalDamage(targets.get(i), center, aims[i]);
            if (d > best) best = d;
        }
        return best;
    }

    private static Vec3d[] aimPoints(List<EntityPlayer> targets) {
        Vec3d[] aims = new Vec3d[targets.size()];
        for (int i = 0; i < aims.length; i++) aims[i] = aimPoint(targets.get(i));
        return aims;
    }

    private boolean isOwnPlacement(EntityEnderCrystal c) {
        // a crystal sits on base.up(), so its base is one block below
        BlockPos crystalBase = new BlockPos(c.posX, c.posY - 1.0D, c.posZ);
        for (BlockPos p : ownPlacements) {
            if (p.equals(crystalBase)) return true;
        }
        return false;
    }

    private boolean doPlace(Minecraft mc, List<EntityPlayer> targets, boolean facePlacing) {
        Vec3d[] aims = aimPoints(targets);
        // a reachable crystal that already passes the break gates covers the job: nothing to place
        double rangeSq = placeRange.getSettingValue() * placeRange.getSettingValue();
        double breakRangeSq = breakRange.getSettingValue() * breakRange.getSettingValue();
        double wallsSq = breakWallsRange.getSettingValue() * breakWallsRange.getSettingValue();
        for (Object o : mc.world.loadedEntityList) {
            if (!(o instanceof EntityEnderCrystal)) continue;
            EntityEnderCrystal c = (EntityEnderCrystal) o;
            if (c.isDead) continue;
            double distSq = mc.player.getDistanceSqToEntity(c);
            if (distSq > breakRangeSq) continue;
            boolean seen = mc.player.canEntityBeSeen(c);
            if (!seen && distSq > wallsSq) {
                continue;
            }
            if (c.ticksExisted < ticksExisted.getSettingValue().intValue()) continue;
            if (onlyBreakOwn.getSettingValue() && !isOwnPlacement(c)) continue;
            Vec3d center = new Vec3d(c.posX, c.posY, c.posZ);
            if (selfDamageOk(mc, center)
                    && damageToBestTarget(targets, aims, center, smartDelay.getSettingValue())
                    >= effectiveMinDamage(facePlacing)) {
                return false;
            }
        }

        int crystalSlot = resolveCrystalSlot(mc);
        if (crystalSlot == -1) return false;

        ItemStack heldNow = mc.player.getHeldItemMainhand();
        if (!heldNow.func_190926_b()) {
            if (noGapSwitch.getSettingValue() && heldNow.getItem() == Items.GOLDEN_APPLE) return false;
            if (noBowSwitch.getSettingValue() && heldNow.getItem() == net.minecraft.init.Items.BOW) return false;
        }
        // -2 means the crystal is already in the offhand
        boolean fromOffhand = crystalSlot == -2;

        int r = (int) Math.ceil(placeRange.getSettingValue());
        double placeWallsSq = placeWallsRange.getSettingValue() * placeWallsRange.getSettingValue();
        List<BlockPos> candidates = new ArrayList<>();
        BlockPos playerPos = mc.player.getPosition();
        Vec3d eye = new Vec3d(mc.player.posX, mc.player.posY + mc.player.getEyeHeight(), mc.player.posZ);
        long now = System.currentTimeMillis();
        // the crystal sits one block above its base, so only bases whose crystal can reach the player count
        int reach = (int) Math.floor(placeRange.getSettingValue());
        int yMin = Math.max(-r, -reach - 1), yMax = Math.min(r, reach);
        for (int x = -r; x <= r; x++) {
            for (int z = -r; z <= r; z++) {
                for (int y = yMin; y <= yMax; y++) {
                    int px = playerPos.getX() + x, py = playerPos.getY() + y, pz = playerPos.getZ() + z;
                    double bx = px + 0.5, by = py + 1.0, bz = pz + 0.5;
                    double distSq = mc.player.getDistanceSq(bx, by, bz);
                    if (distSq > rangeSq) continue;
                    if (!nearAnyTarget(aims, bx, by, bz)) continue;
                    if (distSq > placeWallsSq) {
                        Vec3d target = new Vec3d(bx, by, bz);
                        RayTraceResult hit = mc.world.rayTraceBlocks(eye, target, false, true, false);
                        if (hit != null && hit.typeOfHit == RayTraceResult.Type.BLOCK
                                && (hit.getBlockPos().getX() != px || hit.getBlockPos().getY() != py
                                    || hit.getBlockPos().getZ() != pz)) continue;
                    }
                    BlockPos base = new BlockPos(px, py, pz);
                    if (canPlaceCached(mc, base, now)) candidates.add(base);
                }
            }
        }

        // rank cheaply first, then verify the best few with the full exposure math
        BlockPos bestBase = null;
        double bestDamage = effectiveMinDamage(facePlacing);
        List<BlockPos> ranked = new ArrayList<>(candidates);
        final boolean fp = facePlacing;
        java.util.HashMap<BlockPos, Double> scoreCache = new java.util.HashMap<>(ranked.size() * 2);
        for (BlockPos base : ranked) {
            scoreCache.put(base, rankScore(aims, base, fp));
        }
        ranked.sort((a, b) -> Double.compare(scoreCache.get(b), scoreCache.get(a)));
        int checked = 0;
        List<BlockPos> verified = new ArrayList<>();
        for (BlockPos base : ranked) {
            if (checked++ >= 16) break; // exposure math is the expensive part
            Vec3d center = DamageUtils.crystalCenterOf(base);
            if (!selfDamageOk(mc, center)) continue;
            double dmg = damageToBestTarget(targets, aims, center, false);
            if (dmg >= bestDamage) {
                bestDamage = dmg;
                bestBase = base;
            }
            if (dmg >= effectiveMinDamage(fp)) {
                verified.add(base);
            }
        }

        if (bestBase == null) {
            // support: place obsidian now so the next tick has a base
            if (support.getSettingValue() && supportCooldown == 0) {
                BlockPos supportPos = findSupportPos(mc, targets, facePlacing, r);
                if (supportPos != null) {
                    int obbySlot = BlockUtils.findHotbarBlock(mc, Blocks.OBSIDIAN);
                    if (obbySlot == -1) return false;
                    // None mode may not switch, so the hotbar must already hold the obsidian
                    if (switchMode.getSettingValue() == SwitchMode.None
                            && mc.player.inventory.currentItem != obbySlot) {
                        return false;
                    }
                    int obbyPrev = switchToSlot(mc, obbySlot);
                    if (obbyPrev == -3) {
                        return false;
                    }
                    boolean ok;
                    try {
                        ok = BlockUtils.place(mc, supportPos, EnumHand.MAIN_HAND, rotate.getSettingValue());
                        if (ok) {
                            mc.player.swingArm(EnumHand.MAIN_HAND);
                            supportCooldown = 2;
                            forgetBase(supportPos);
                        }
                    } finally {
                        switchBack(mc, obbyPrev);
                    }
                    return ok;
                }
            }
            return false;
        }

        int limit = multiPlace.getSettingValue()
                ? Math.max(1, multiPlaceLimit.getSettingValue().intValue()) : 1;
        if (verified.isEmpty()) verified.add(bestBase);

        int prevSlot = switchToSlot(mc, crystalSlot);
        if (prevSlot == -3) {
            return false;
        }
        EnumHand hand = fromOffhand ? EnumHand.OFF_HAND : EnumHand.MAIN_HAND;
        now = System.currentTimeMillis();
        int placed = 0;
        BlockPos lastPlaced = null;
        int remaining = verified.size();
        try {
            for (BlockPos base : verified) {
                if (placed >= limit) break;
                remaining--;
                // anti-thrash: skip a base clicked in the last 350 ms, unless it is the last candidate
                Long lastClick = recentPlaceClicks.get(base);
                if (lastClick != null && lastClick > now - 350L && remaining > 0) {
                    continue;
                }
                if (rotate.getSettingValue()) {
                    BlockUtils.aimPacket(mc, new Vec3d(base.getX() + 0.5, base.getY() + 1.0, base.getZ() + 0.5));
                }
                Vec3d hitVec = new Vec3d(base.getX() + 0.5, base.getY() + 1.0, base.getZ() + 0.5);
                EnumActionResult result = mc.playerController.processRightClickBlock(
                        mc.player, mc.world, base, EnumFacing.UP, hitVec, hand);
                if (result == EnumActionResult.SUCCESS) {
                    mc.player.swingArm(hand);
                    ownPlacements.add(base);
                    recentPlaceClicks.put(base, now);
                    placed++;
                    lastPlaced = base;
                    if (renderPlace.getSettingValue()) {
                        renderMarkers.add(new long[] { base.getX(), base.getY() + 1, base.getZ(),
                                System.currentTimeMillis() + 600 });
                    }
                }
            }
        } finally {
            switchBack(mc, prevSlot);
        }
        return placed > 0;
    }

    // predicted damage, plus a bonus for the cells around the target's predicted feet when face placing
    private static double rankScore(Vec3d[] aims, BlockPos base, boolean facePlacing) {
        Vec3d center = DamageUtils.crystalCenterOf(base);
        double dmg = rawTargetDamage(aims, center);
        if (facePlacing) {
            for (Vec3d aim : aims) {
                double dx = base.getX() + 0.5 - aim.xCoord;
                double dy = base.getY() + 1.0 - (aim.yCoord + 1.0);
                double dz = base.getZ() + 0.5 - aim.zCoord;
                double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
                if (d <= 1.5) {
                    dmg += 48.0; // the target's own cell
                } else if (d <= 2.6) {
                    dmg += 24.0; // the cell next to it
                }
            }
        }
        return dmg;
    }

    private static boolean selfDamageOk(Minecraft mc, Vec3d center) {
        double self = DamageUtils.crystalDamage(mc.player, center);
        if (self > maxSelfDamage.getSettingValue()) return false;
        if (antiSuicide.getSettingValue()
                && self >= mc.player.getHealth() + mc.player.getAbsorptionAmount()) return false;
        return true;
    }

    // distance-only estimate for cheap ranking
    private static double rawTargetDamage(Vec3d[] aims, Vec3d center) {
        double best = 0.0D;
        for (Vec3d aim : aims) {
            double d = Math.sqrt(center.squareDistanceTo(aim.xCoord, aim.yCoord + 0.9, aim.zCoord));
            if (d < 12.0D) {
                double impact = 1.0D - d / 12.0D;
                best = Math.max(best, (impact * impact + impact) / 2.0D * 84.0D + 1.0D);
            }
        }
        return best;
    }

    private BlockPos findSupportPos(Minecraft mc, List<EntityPlayer> targets, boolean facePlacing, int r) {
        BlockPos playerPos = mc.player.getPosition();
        double rangeSq = placeRange.getSettingValue() * placeRange.getSettingValue();
        Vec3d[] aims = aimPoints(targets);
        BlockPos best = null;
        double bestDamage = effectiveMinDamage(facePlacing);
        // the crystal sits one block above its base, so only bases whose crystal can reach the player count
        int reach = (int) Math.floor(placeRange.getSettingValue());
        int yMin = Math.max(-r, -reach - 1), yMax = Math.min(r, reach);
        for (int x = -r; x <= r; x++) {
            for (int z = -r; z <= r; z++) {
                for (int y = yMin; y <= yMax; y++) {
                    BlockPos pos = playerPos.add(x, y, z);
                    if (mc.player.getDistanceSq(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > rangeSq) continue;
                    if (!nearAnyTarget(aims, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5)) continue;
                    if (!BlockUtils.isPlaceablePosition(mc, pos)) continue;
                    // the crystal on top needs this headroom
                    if (!BlockUtils.isPlaceablePosition(mc, pos.up())) continue;
                    if (!BlockUtils.isPlaceablePosition(mc, pos.up(2))) continue;
                    Vec3d center = new Vec3d(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
                    boolean inside = false;
                    for (EntityPlayer t : targets) {
                        if (t.getEntityBoundingBox().isVecInside(center)) inside = true;
                    }
                    if (inside) continue;
                    // the crystal standing on the support needs a clear 1x2x1 entity box as well
                    net.minecraft.util.math.AxisAlignedBB crystalBox =
                            new net.minecraft.util.math.AxisAlignedBB(
                                    pos.getX(), pos.getY() + 1, pos.getZ(),
                                    pos.getX() + 1.0D, pos.getY() + 3.0D, pos.getZ() + 1.0D);
                    if (!mc.world.getEntitiesWithinAABB(net.minecraft.entity.Entity.class, crystalBox).isEmpty()) {
                        continue;
                    }
                    Vec3d crystalCenter = DamageUtils.crystalCenterOf(pos);
                    if (!selfDamageOk(mc, crystalCenter)) continue;
                    double dmg = damageToBestTarget(targets, aims, crystalCenter, false);
                    if (dmg >= bestDamage) {
                        bestDamage = dmg;
                        best = pos;
                    }
                }
            }
        }
        return best;
    }

    // a crystal reaches 12 blocks, measured from the target's feet
    private static boolean nearAnyTarget(Vec3d[] aims, double x, double y, double z) {
        for (Vec3d a : aims) {
            double dx = x - a.xCoord, dy = y - a.yCoord, dz = z - a.zCoord;
            if (dx * dx + dy * dy + dz * dz <= 12.0 * 12.0) return true;
        }
        return false;
    }

    private static boolean baseBlocksOk(Minecraft mc, BlockPos base) {
        net.minecraft.block.state.IBlockState state = mc.world.getBlockState(base);
        if (!BlockUtils.isCrystalBase(state.getBlock())) return false;
        BlockPos up = base.up();
        net.minecraft.block.state.IBlockState s1 = mc.world.getBlockState(up);
        if (s1.getMaterial() != net.minecraft.block.material.Material.AIR && !s1.getBlock().isReplaceable(mc.world, up)) return false;
        BlockPos up2 = up.up();
        net.minecraft.block.state.IBlockState s2 = mc.world.getBlockState(up2);
        return s2.getMaterial() == net.minecraft.block.material.Material.AIR || s2.getBlock().isReplaceable(mc.world, up2);
    }

    private boolean canPlaceCached(Minecraft mc, BlockPos base, long now) {
        Long cached = baseCache.get(base);
        boolean ok;
        if (cached == null || (cached >>> 1) < now) {
            ok = baseBlocksOk(mc, base);
            if (baseCache.size() > 4096) baseCache.clear();
            baseCache.put(base, ((now + 250L) << 1) | (ok ? 1L : 0L));
        } else {
            ok = (cached & 1L) == 1L;
        }
        if (!ok) return false;
        net.minecraft.util.math.AxisAlignedBB box = new net.minecraft.util.math.AxisAlignedBB(
                base.getX(), base.getY() + 1.0, base.getZ(), base.getX() + 1.0, base.getY() + 3.0, base.getZ() + 1.0);
        return mc.world.getEntitiesWithinAABB(net.minecraft.entity.Entity.class, box).isEmpty();
    }

    private static int resolveCrystalSlot(Minecraft mc) {
        if (switchMode.getSettingValue() == SwitchMode.None) {
            if (mc.player.getHeldItemOffhand().getItem() == Items.END_CRYSTAL) return -2;
            ItemStack held = mc.player.getHeldItemMainhand();
            if (!held.func_190926_b() && held.getItem() == Items.END_CRYSTAL) return mc.player.inventory.currentItem;
            return -1;
        }
        int idx = InvUtils.findInHotbar(mc, Items.END_CRYSTAL);
        if (idx != -1) return idx;
        ItemStack off = mc.player.getHeldItemOffhand();
        if (!off.func_190926_b() && off.getItem() == Items.END_CRYSTAL) return -2;
        return -1;
    }

    // -1: no switch needed; -3: blocked by SwitchDelay, so do not click
    private int switchToSlot(Minecraft mc, int slot) {
        if (slot < 0 || slot > 8) return -1;
        if (mc.player.inventory.currentItem == slot) return -1;
        if (switchTimer > 0) return -3;
        if (switchDelay.getSettingValue() > 0) {
            switchTimer = switchDelay.getSettingValue().intValue();
        }
        return InvUtils.swap(slot);
    }

    private void switchBack(Minecraft mc, int prevSlot) {
        if (switchMode.getSettingValue() == SwitchMode.Silent && prevSlot >= 0 && prevSlot <= 8) {
            InvUtils.swapBack(prevSlot);
        }
    }

    @Override
    public void onWorldUnload() {
        lastWorld = null;
    }
}
