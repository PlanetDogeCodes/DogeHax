package dev.dogehax.feature.impl.combat;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.util.BlockUtils;
import dev.dogehax.util.EntityHelper;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;

public class AutoCityFeature extends Feature {

    public static DoubleSetting targetRange = new DoubleSetting("TargetRange", 5.5, 1, 7, 0.25);
    public static dev.dogehax.settings.impl.EntityFilterSetting filter =
            new dev.dogehax.settings.impl.EntityFilterSetting("Filter");
    public static DoubleSetting breakRange = new DoubleSetting("BreakRange", 4.5, 0.5, 6, 0.25);
    public static BooleanSetting support = new BooleanSetting("Support", true);
    public static BooleanSetting rotate = new BooleanSetting("Rotate", true);
    public static BooleanSetting chatInfo = new BooleanSetting("ChatInfo", true);

    private EntityPlayer target;
    private BlockPos cityBlock;
    private boolean mining;
    private boolean placedSupport;
    // the hotbar slot the pick was swapped from, not the pick's own slot
    private int miningSlot = -1;

    public AutoCityFeature() {
        super("AutoCity", Category.Combat, "Mines the block next to your target so crystals can reach them");
        settings.add(targetRange);
        settings.add(filter);
        settings.add(breakRange);
        settings.add(support);
        settings.add(rotate);
        settings.add(chatInfo);
    }

    @Override
    public void onEnable() {
        super.onEnable();
        Minecraft mc = Minecraft.getMinecraft();
        target = null;
        cityBlock = null;
        mining = false;
        placedSupport = false;
        miningSlot = -1;
        if (mc.player == null || mc.world == null) {
            toggle();
            return;
        }

        double best = targetRange.getSettingValue() * targetRange.getSettingValue();
        for (Object o : mc.world.playerEntities) {
            EntityPlayer p = (EntityPlayer) o;
            if (p == mc.player || p.isDead || p.getHealth() <= 0.0F || p.isSpectator()) continue;
            if (EntityHelper.isFriend(p)) continue;
            if (!filter.passes(p)) continue;
            double d = mc.player.getDistanceSqToEntity(p);
            if (d < best) {
                best = d;
                target = p;
            }
        }
        if (target == null) {
            info(mc, "No target found.");
            toggle();
            return;
        }

        BlockPos feet = new BlockPos(target.posX, target.posY, target.posZ);
        double bestCity = breakRange.getSettingValue() * breakRange.getSettingValue();
        for (net.minecraft.util.EnumFacing dir : net.minecraft.util.EnumFacing.HORIZONTALS) {
            BlockPos pos = feet.offset(dir);
            Block block = mc.world.getBlockState(pos).getBlock();
            if (block != Blocks.OBSIDIAN) continue;
            double d = mc.player.getDistanceSq(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
            if (d < bestCity) {
                bestCity = d;
                cityBlock = pos;
            }
        }
        if (cityBlock == null) {
            info(mc, "No city block found near the target.");
            toggle();
            return;
        }
        if (chatInfo.getSettingValue()) {
            info(mc, "Citying " + target.getName() + ".");
        }
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null || mc.playerController == null) return;
        if (mc.currentScreen != null) return;
        // do not pull the hotbar away while AutoEat or AutoSoup is eating
        if (dev.dogehax.feature.impl.player.AutoEatFeature.eatingActive || dev.dogehax.feature.impl.player.AutoSoupFeature.eatingActive) return;

        if (target == null || target.isDead || target.getHealth() <= 0.0F || cityBlock == null) {
            toggle();
            return;
        }
        if (mc.player.getDistanceSqToEntity(target)
                > targetRange.getSettingValue() * targetRange.getSettingValue()) {
            info(mc, "Target out of range.");
            toggle();
            return;
        }
        if (mc.player.getDistanceSq(cityBlock.getX() + 0.5, cityBlock.getY() + 0.5, cityBlock.getZ() + 0.5)
                > breakRange.getSettingValue() * breakRange.getSettingValue()) {
            toggle();
            return;
        }

        Block now = mc.world.getBlockState(cityBlock).getBlock();
        if (now != Blocks.OBSIDIAN) {
            if (miningSlot != -1) {
                dev.dogehax.util.InvUtils.swapBack(miningSlot);
                miningSlot = -1;
            }
            info(mc, "City block broken.");
            toggle();
            return;
        }

        if (support.getSettingValue() && !placedSupport) {
            BlockPos below = cityBlock.down();
            if (BlockUtils.isPlaceablePosition(mc, below)) {
                int obby = BlockUtils.findHotbarBlock(mc, Blocks.OBSIDIAN);
                if (obby != -1) {
                    int prev = dev.dogehax.util.InvUtils.swap(obby);
                    try {
                        if (BlockUtils.place(mc, below, EnumHand.MAIN_HAND, rotate.getSettingValue())) {
                            mc.player.swingArm(EnumHand.MAIN_HAND);
                            placedSupport = true;
                            return;
                        }
                    } finally {
                        dev.dogehax.util.InvUtils.swapBack(prev);
                    }
                }
            } else {
                placedSupport = true;
            }
        }

        // the pick stays held for the whole dig: the server measures break speed from the held item every tick
        int pick = findPickaxe(mc);
        if (pick == -1) {
            info(mc, "No pickaxe in hotbar.");
            toggle();
            return;
        }
        if (miningSlot == -1) {
            miningSlot = dev.dogehax.util.InvUtils.swap(pick);
        } else if (mc.player.inventory.currentItem != pick) {
            // re-assert the pick: AutoTool/AutoWeapon may switch slots mid-dig
            dev.dogehax.util.InvUtils.swap(pick);
        }
        net.minecraft.util.EnumFacing side = net.minecraft.util.EnumFacing.UP;
        if (rotate.getSettingValue()) {
            BlockUtils.aimPacket(mc, new net.minecraft.util.math.Vec3d(
                    cityBlock.getX() + 0.5, cityBlock.getY() + 0.5, cityBlock.getZ() + 0.5));
        }
        if (!mining) {
            mc.playerController.clickBlock(cityBlock, side);
            mc.player.swingArm(EnumHand.MAIN_HAND);
            mining = true;
        } else {
            mc.playerController.onPlayerDamageBlock(cityBlock, side);
            mc.player.swingArm(EnumHand.MAIN_HAND);
        }
    }

    @Override
    public void onDisable() {
        super.onDisable();
        Minecraft mc = Minecraft.getMinecraft();
        if (mc != null && mc.playerController != null && mining) {
            mc.playerController.resetBlockRemoving();
        }
        if (miningSlot != -1) {
            dev.dogehax.util.InvUtils.swapBack(miningSlot);
            miningSlot = -1;
        }
        mining = false;
        target = null;
        cityBlock = null;
    }

    private int findPickaxe(Minecraft mc) {
        int best = -1;
        float bestSpeed = 1.0F;
        net.minecraft.block.state.IBlockState target = mc.world.getBlockState(cityBlock);
        for (int i = 0; i < 9; i++) {
            net.minecraft.item.ItemStack s = mc.player.inventory.getStackInSlot(i);
            if (s.func_190926_b() || !(s.getItem() instanceof net.minecraft.item.ItemPickaxe)) continue;
            float speed = s.getStrVsBlock(target);
            if (speed > bestSpeed) {
                bestSpeed = speed;
                best = i;
            }
        }
        return best;
    }

    private static void info(Minecraft mc, String msg) {
        // local chat only, nothing goes to the server
        if (mc.player != null && chatInfo.getSettingValue()) {
            mc.ingameGUI.getChatGUI().printChatMessage(
                    new net.minecraft.util.text.TextComponentString("[DogeHax] " + msg));
        }
    }
}
