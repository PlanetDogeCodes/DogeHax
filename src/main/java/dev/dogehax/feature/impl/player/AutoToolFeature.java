package dev.dogehax.feature.impl.player;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.settings.impl.ModeSetting;
import net.lax1dude.eaglercraft.EaglercraftRandom;
import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.BlockCrops;
import net.minecraft.block.BlockOre;
import net.minecraft.block.BlockPane;
import net.minecraft.block.BlockRedstoneOre;
import net.minecraft.block.BlockWeb;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.init.Enchantments;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.RayTraceResult;

public class AutoToolFeature extends Feature {

    public enum PreferMode { Fortune, SilkTouch, None }

    public static BooleanSetting ignoreUse = new BooleanSetting("IgnoreWhenUsing", true);
    public static BooleanSetting antiBreak = new BooleanSetting("AntiBreak", false);
    public static DoubleSetting antiBreakPct = new DoubleSetting("AntiBreak%", 10, 1, 100, 1);
    public static BooleanSetting switchBack = new BooleanSetting("SwitchBack", false);
    public static BooleanSetting requireHarvest = new BooleanSetting("RequireHarvest", true);

    public static dev.dogehax.settings.impl.ItemFilterSetting filter =
            new dev.dogehax.settings.impl.ItemFilterSetting("Filter");
    public static ModeSetting<PreferMode> prefer = new ModeSetting<>("Prefer", PreferMode.None);
    public static DoubleSetting switchDelay = new DoubleSetting("SwitchDelay", 0, 0, 10, 1);

    private int prevSlot = -1;
    private int switchCooldown = 0;
    private static final EaglercraftRandom SILK_RAND = new EaglercraftRandom();

    public AutoToolFeature() {
        super("AutoTool", Category.Player, "Holds the best tool for the block you look at");
        settings.add(ignoreUse);
        settings.add(antiBreak);
        settings.add(antiBreakPct);
        settings.add(switchBack);
        settings.add(requireHarvest);
        settings.add(filter);
        settings.add(prefer);
        settings.add(switchDelay);
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null) return;
        if (mc.currentScreen != null) return;
        if (ignoreUse.getSettingValue() && mc.player.isHandActive()) return;

        if (switchCooldown > 0) switchCooldown--;

        boolean released = !mc.gameSettings.keyBindAttack.isKeyDown();
        if ((mc.objectMouseOver == null || mc.objectMouseOver.typeOfHit != RayTraceResult.Type.BLOCK
                || mc.objectMouseOver.getBlockPos() == null || released)) {
            if (switchBack.getSettingValue() && prevSlot != -1) {
                mc.player.inventory.currentItem = prevSlot;
                prevSlot = -1;
            }
            return;
        }

        IBlockState state = mc.world.getBlockState(mc.objectMouseOver.getBlockPos());
        int fp = fingerprint(mc, state);
        if (cacheFp != fp) {
            int bestSlot = -1;
            float bestSpeed = -1.0F;
            for (int slot = 0; slot < 9; slot++) {
                ItemStack stack = mc.player.inventory.getStackInSlot(slot);
                if (stack.func_190926_b()) continue;
                if (!filter.passes(stack)) continue;
                if (antiBreak.getSettingValue() && stack.isItemStackDamageable()
                        && durabilityPct(stack) <= antiBreakPct.getSettingValue()) {
                    continue;
                }
                float speed = scoreStack(stack, state);
                if (speed > bestSpeed) {
                    bestSpeed = speed;
                    bestSlot = slot;
                }
            }
            cachedBestSlot = bestSlot;
            cachedBestSpeed = bestSpeed;
            cacheFp = fp;
        }
        int bestSlot = cachedBestSlot;
        float bestSpeed = cachedBestSpeed;

        ItemStack held = mc.player.inventory.getCurrentItem();
        // AntiBreak applies to the held tool too
        if (antiBreak.getSettingValue() && !held.func_190926_b() && held.isItemStackDamageable()
                && durabilityPct(held) <= antiBreakPct.getSettingValue()) {
            // never force-release a key the user is physically holding
            int atkKey = mc.gameSettings.keyBindAttack.getKeyCode();
            if (!dev.dogehax.util.UseKeyManager.physicallyDown(atkKey)) {
                net.minecraft.client.settings.KeyBinding.setKeyBindState(atkKey, false);
            }
            if (switchBack.getSettingValue() && prevSlot != -1) {
                mc.player.inventory.currentItem = prevSlot;
                prevSlot = -1;
            }
            return;
        }
        float heldSpeed = held.func_190926_b() ? 1.0F : scoreStack(held, state);
        if (bestSlot != -1 && bestSpeed > heldSpeed && switchCooldown == 0) {
            if (prevSlot == -1) prevSlot = mc.player.inventory.currentItem;
            mc.player.inventory.currentItem = bestSlot;
            switchCooldown = (int) switchDelay.getSettingValue().doubleValue();
        }
    }

    private static float scoreStack(ItemStack stack, IBlockState state) {
        float speed = stack.getStrVsBlock(state);
        switch (prefer.getSettingValue()) {
            case Fortune:
                if (fortuneAffected(state)) {
                    speed += 1000.0F * EnchantmentHelper.getEnchantmentLevel(Enchantments.FORTUNE, stack);
                }
                break;
            case SilkTouch:
                if (silkAffected(state)) {
                    speed += 1000.0F * EnchantmentHelper.getEnchantmentLevel(Enchantments.SILK_TOUCH, stack);
                }
                break;
            default:
                break;
        }
        // a tool that cannot harvest the block scores bare-hand speed, which also wipes the enchant bonus
        if (requireHarvest.getSettingValue() && !stack.canHarvestBlock(state)) {
            speed = 1.0F;
        }
        return speed;
    }

    private static boolean fortuneAffected(IBlockState state) {
        Block block = state.getBlock();
        return block instanceof BlockOre || block instanceof BlockRedstoneOre
                || block instanceof BlockCrops;
    }

    // mirrors Block.canSilkHarvest(), which is protected in 1.12
    private static boolean silkAffected(IBlockState state) {
        Block block = state.getBlock();
        if (block instanceof BlockContainer) return false;
        if (!(block instanceof BlockPane || block instanceof BlockWeb) && !block.isFullCube(state)) return false;
        return block.getItemDropped(state, SILK_RAND, 0) != Item.getItemFromBlock(block);
    }

    private static double durabilityPct(ItemStack stack) {
        return (stack.getMaxDamage() - stack.getItemDamage()) * 100.0D / stack.getMaxDamage();
    }

    @Override
    public void onDisable() {
        super.onDisable();
        if (switchBack.getSettingValue() && prevSlot >= 0 && prevSlot <= 8) {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc.player != null) {
                mc.player.inventory.currentItem = prevSlot;
            }
        }
        prevSlot = -1;
        switchCooldown = 0;
    }

    private int cacheFp = Integer.MIN_VALUE;
    private int cachedBestSlot = -1;
    private float cachedBestSpeed = -1.0F;

    // fingerprint of every input the scoring reads
    private static int fingerprint(Minecraft mc, IBlockState state) {
        int h = System.identityHashCode(state) * 31;
        // the settings are included, so changing one triggers a rescore
        h = h * 31 + prefer.getSettingValue().ordinal();
        h = h * 31 + (antiBreak.getSettingValue() ? 1 : 0);
        h = h * 31 + (int) antiBreakPct.getSettingValue().doubleValue();
        h = h * 31 + (requireHarvest.getSettingValue() ? 1 : 0);
        h = h * 31 + filter.version();
        for (int i = 0; i < 9; i++) {
            ItemStack st = mc.player.inventory.getStackInSlot(i);
            if (st.func_190926_b()) {
                h = h * 31;
                continue;
            }
            h = h * 31 + net.minecraft.item.Item.getIdFromItem(st.getItem());
            h = h * 31 + st.getItemDamage();
            // enchantments live in NBT, so an anvil visit must count as a change
            h = h * 31 + (st.getTagCompound() == null ? 0 : st.getTagCompound().hashCode());
        }
        return h;
    }

}
