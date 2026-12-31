package dev.dogehax.feature.impl.combat;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.settings.impl.PresetSetting;
import dev.dogehax.util.BlockUtils;
import dev.dogehax.util.DamageUtils;
import dev.dogehax.util.EntityHelper;
import dev.dogehax.util.InvUtils;
import net.minecraft.block.BlockBed;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBed;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

public class BedAuraFeature extends Feature {

    public enum Preset { Safe, Balanced, Rage, Custom }

    public static PresetSetting<Preset> preset = new PresetSetting<>("Preset", Preset.Balanced, p -> applyPreset(p));

    public static DoubleSetting delay = new DoubleSetting("Delay", 9, 0, 20, 1);
    public static DoubleSetting targetRange = new DoubleSetting("TargetRange", 4, 1, 5, 0.25);
    public static dev.dogehax.settings.impl.EntityFilterSetting filter =
            new dev.dogehax.settings.impl.EntityFilterSetting("Filter");
    public static DoubleSetting detonateRange = new DoubleSetting("DetonateRange", 5, 1, 6, 0.25);
    public static DoubleSetting placeRange = new DoubleSetting("PlaceRange", 4.5, 1, 6, 0.25);
    public static DoubleSetting minDamage = new DoubleSetting("MinDamage", 7, 0, 36, 0.5);
    public static DoubleSetting maxSelfDamage = new DoubleSetting("MaxSelfDamage", 7, 0, 36, 0.5);
    public static BooleanSetting antiSuicide = new BooleanSetting("AntiSuicide", true);
    public static BooleanSetting strictDirection = new BooleanSetting("StrictDirection", false);
    public static BooleanSetting autoSwitch = new BooleanSetting("AutoSwitch", true);
    public static BooleanSetting pauseOnEat = new BooleanSetting("PauseOnEat", true);

    private int timer = 0;

    public BedAuraFeature() {
        super("BedAura", Category.Combat,
                "Places and detonates beds in the nether (they explode there)");
        settings.add(preset);
        settings.add(delay);
        settings.add(targetRange);
        settings.add(filter);
        settings.add(detonateRange);
        settings.add(placeRange);
        settings.add(minDamage);
        settings.add(maxSelfDamage);
        settings.add(antiSuicide);
        settings.add(strictDirection);
        settings.add(autoSwitch);
        settings.add(pauseOnEat);
    }

    private static void applyPreset(Preset p) {
        switch (p) {
            case Safe:
                delay.setSettingValue(12.0);
                targetRange.setSettingValue(4.0);
                detonateRange.setSettingValue(4.5);
                placeRange.setSettingValue(4.25);
                strictDirection.setSettingValue(true);
                antiSuicide.setSettingValue(true);
                break;
            case Balanced:
                delay.setSettingValue(9.0);
                targetRange.setSettingValue(4.0);
                detonateRange.setSettingValue(5.0);
                placeRange.setSettingValue(4.5);
                strictDirection.setSettingValue(false);
                break;
            case Rage:
                delay.setSettingValue(4.0);
                targetRange.setSettingValue(5.0);
                detonateRange.setSettingValue(5.75);
                placeRange.setSettingValue(5.5);
                strictDirection.setSettingValue(false);
                break;
            case Custom:
            default:
                break;
        }
    }

    @Override
    public void onEnable() {
        super.onEnable();
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player != null && mc.world != null && !DamageUtils.bedsExplodeHere(mc)) {
            mc.ingameGUI.getChatGUI().printChatMessage(
                    new net.minecraft.util.text.TextComponentString(
                            "[DogeHax] Beds don't explode in this dimension."));
            toggle();
        }
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null || mc.playerController == null) return;
        if (mc.currentScreen != null) return;
        if (mc.player.isSpectator()) return;
        if (pauseOnEat.getSettingValue() && mc.player.isHandActive()) return;
        if (!DamageUtils.bedsExplodeHere(mc)) {
            toggle();
            return;
        }

        if (timer > 0) {
            timer--;
            return;
        }

        if (detonate(mc)) {
            timer = delay.getSettingValue().intValue();
            return;
        }

        EntityPlayer target = findTarget(mc);
        if (target == null) return;
        place(mc, target);
    }

    @Override
    public void onDisable() {
        super.onDisable();
        timer = 0;
    }

    private static EntityPlayer findTarget(Minecraft mc) {
        EntityPlayer best = null;
        double bestScore = -1.0D;
        double rangeSq = targetRange.getSettingValue() * targetRange.getSettingValue();
        for (Object o : mc.world.playerEntities) {
            EntityPlayer p = (EntityPlayer) o;
            if (p == mc.player || p.isDead || p.getHealth() <= 0.0F || p.isSpectator()) continue;
            if (EntityHelper.isFriend(p)) continue;
            if (!filter.passes(p)) continue;
            if (mc.player.getDistanceSqToEntity(p) > rangeSq) continue;
            double score = -p.getHealth() - p.getAbsorptionAmount();
            if (score > bestScore) {
                bestScore = score;
                best = p;
            }
        }
        return best;
    }

    private boolean detonate(Minecraft mc) {
        BlockPos feet = mc.player.getPosition();
        double detonateSq = detonateRange.getSettingValue() * detonateRange.getSettingValue();
        int r = (int) Math.ceil(detonateRange.getSettingValue()) + 1;
        int yMin = -r, yMax = r; // beds can be placed up to target range away in any direction
        for (int x = -r; x <= r; x++) {
            for (int y = yMin; y <= yMax; y++) {
                for (int z = -r; z <= r; z++) {
                    int sx = feet.getX() + x, sy = feet.getY() + y, sz = feet.getZ() + z;
                    if (mc.player.getDistanceSq(sx + 0.5, sy + 0.5, sz + 0.5) > detonateSq) continue;
                    BlockPos scanned = new BlockPos(sx, sy, sz);
                    IBlockState state = mc.world.getBlockState(scanned);
                    if (!(state.getBlock() instanceof BlockBed)) continue;

                    // the explosion always comes from the HEAD half, whichever half is clicked
                    BlockPos pos = scanned;
                    if (state.getValue(BlockBed.PART) == BlockBed.EnumPartType.FOOT) {
                        pos = scanned.offset((net.minecraft.util.EnumFacing) state.getValue(BlockBed.FACING));
                    }
                    Vec3d center = new Vec3d(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
                    if (mc.player.getDistanceSq(center.xCoord, center.yCoord, center.zCoord) > detonateSq) continue;

                    double self = DamageUtils.bedDamage(mc.player, center);
                    if (self > maxSelfDamage.getSettingValue()) continue;
                    if (antiSuicide.getSettingValue()
                            && self >= mc.player.getHealth() + mc.player.getAbsorptionAmount()) continue;

                    EntityPlayer target = findTarget(mc);
                    if (target == null) return false;
                    double dmg = DamageUtils.bedDamage(target, center);
                    if (dmg < minDamage.getSettingValue()) continue;

                    if (BlockUtils.interact(mc, scanned, EnumHand.OFF_HAND, true)) {
                        mc.player.swingArm(EnumHand.OFF_HAND);
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private void place(Minecraft mc, EntityPlayer target) {
        // Blink would swallow the steering rotation packet, so the bed lands sideways
        if (dev.dogehax.feature.impl.movement.BlinkFeature.active) return;

        int bedSlot = findBedInHotbar(mc);
        if (bedSlot == -1) {
            if (!autoSwitch.getSettingValue()) return;
            bedSlot = stageBedFromInventory(mc);
            if (bedSlot == -1) return;
        }

        BlockPos tPos = new BlockPos(target.posX, target.posY, target.posZ);
        net.minecraft.util.EnumFacing playerFacing = mc.player.getHorizontalFacing();

        // try head height first, then feet, then above
        int[] heights = { 1, 0, 2 };
        for (int h : heights) {
            for (net.minecraft.util.EnumFacing dir : net.minecraft.util.EnumFacing.HORIZONTALS) {
                if (strictDirection.getSettingValue()
                        && dir != playerFacing && dir != playerFacing.getOpposite()) {
                    continue;
                }
                // vanilla puts the HEAD one block along the player's facing from the FOOT, so foot = head - dir
                BlockPos head = tPos.up(h);
                BlockPos foot = head.offset(dir.getOpposite());
                if (head.equals(foot)) continue;

                if (!isBedSpace(mc, head) || !isBedSpace(mc, foot)) continue;
                if (!isOpaqueGround(mc, head.down()) || !isOpaqueGround(mc, foot.down())) continue;

                BlockPos click = foot.down();
                Vec3d explosionCenter = new Vec3d(head.getX() + 0.5, head.getY() + 0.5, head.getZ() + 0.5);

                double dmg = DamageUtils.bedDamage(target, explosionCenter);
                if (dmg < minDamage.getSettingValue()) continue;
                double self = DamageUtils.bedDamage(mc.player, explosionCenter);
                if (self > maxSelfDamage.getSettingValue()) continue;
                if (antiSuicide.getSettingValue()
                        && self >= mc.player.getHealth() + mc.player.getAbsorptionAmount()) continue;
                if (mc.player.getDistanceSq(click.getX() + 0.5, click.getY() + 0.5, click.getZ() + 0.5)
                        > placeRange.getSettingValue() * placeRange.getSettingValue()) continue;

                // the server reads yaw only from the last move packet, so the rotation goes out before the click
                float prevYaw = mc.player.rotationYaw;
                mc.player.rotationYaw = dir.getHorizontalAngle();
                if (mc.getConnection() != null) {
                    mc.getConnection().sendPacket(new net.minecraft.network.play.client.CPacketPlayer.Rotation(
                            mc.player.rotationYaw, mc.player.rotationPitch, mc.player.onGround));
                }

                int prev = InvUtils.swap(bedSlot);
                boolean ok = false;
                try {
                    Vec3d hitVec = new Vec3d(click.getX() + 0.5, click.getY() + 1.0, click.getZ() + 0.5);
                    ok = mc.playerController.processRightClickBlock(
                            mc.player, mc.world, click, net.minecraft.util.EnumFacing.UP,
                            hitVec, EnumHand.MAIN_HAND) == net.minecraft.util.EnumActionResult.SUCCESS;
                    if (ok) mc.player.swingArm(EnumHand.MAIN_HAND);
                } finally {
                    InvUtils.swapBack(prev);
                    mc.player.rotationYaw = prevYaw;
                }
                if (ok) timer = delay.getSettingValue().intValue();
                return;
            }
        }
    }

    private static boolean isBedSpace(Minecraft mc, BlockPos pos) {
        IBlockState state = mc.world.getBlockState(pos);
        return state.getMaterial() == net.minecraft.block.material.Material.AIR || state.getBlock().isReplaceable(mc.world, pos);
    }

    private static boolean isOpaqueGround(Minecraft mc, BlockPos pos) {
        return mc.world.getBlockState(pos).isFullyOpaque();
    }

    private static int findBedInHotbar(Minecraft mc) {
        for (int i = 0; i < 9; i++) {
            net.minecraft.item.ItemStack s = mc.player.inventory.getStackInSlot(i);
            if (!s.func_190926_b() && s.getItem() instanceof ItemBed) return i;
        }
        return -1;
    }

    private static int stageBedFromInventory(Minecraft mc) {
        for (int i = 9; i < 36; i++) {
            net.minecraft.item.ItemStack s = mc.player.inventory.getStackInSlot(i);
            if (s.func_190926_b() || !(s.getItem() instanceof ItemBed)) continue;
            for (int h = 0; h < 9; h++) {
                net.minecraft.item.ItemStack hot = mc.player.inventory.getStackInSlot(h);
                if (hot.func_190926_b()) {
                    if (InvUtils.moveToHotbar(mc, i, h)) return h;
                    return -1;
                }
            }
            return -1;
        }
        return -1;
    }
}
