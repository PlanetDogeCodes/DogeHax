package dev.dogehax.feature.impl.player;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.util.UseKeyManager;
import net.minecraft.client.Minecraft;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.PotionUtils;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

public class AutoPotFeature extends Feature {

    public static DoubleSetting health = new DoubleSetting("Health", 10, 1, 19, 1);
    public static DoubleSetting delay = new DoubleSetting("Delay", 3, 0, 20, 1);
    public static BooleanSetting preferStrong = new BooleanSetting("PreferStrong", true);

    private int cooldown;
    private int prevSlot = -1;
    private boolean throwing;
    private boolean aimed;
    private boolean pitchSet;
    private float savedPitch;

    public AutoPotFeature() {
        super("AutoPot", Category.Player,
                "Throws a splash healing potion at your feet when your health runs low");
        settings.add(health);
        settings.add(delay);
        settings.add(preferStrong);
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.playerController == null) {
            prevSlot = -1;
            throwing = false;
            aimed = false;
            pitchSet = false;
            cooldown = 0;
            return;
        }
        if (mc.currentScreen != null || mc.player.isSpectator()) {
            stopThrowing(mc);
            return;
        }

        int pot = findPotion(mc);
        boolean need = mc.player.getHealth() + mc.player.getAbsorptionAmount() <= health.getSettingValue();
        if (!need || pot == -1) {
            stopThrowing(mc);
        }
        if (cooldown > 0) {
            cooldown--;
            return;
        }

        if (need && pot != -1) {
            // KillAura owns the camera this tick, so leave the hotbar alone until it lets go
            if (dev.dogehax.feature.impl.combat.KillAuraFeature.steeringNow()) {
                aimed = false; // it moved the camera, so aim again before the next throw
                return;
            }
            if (!throwing) {
                prevSlot = mc.player.inventory.currentItem;
                throwing = true;
                aimed = false;
            }
            if (mc.player.inventory.currentItem != pot) {
                mc.player.inventory.currentItem = pot;
            }
            // the pitch is set again on the throw tick: KillAura may have steered it back in between
            if (!aimed) {
                savedPitch = mc.player.rotationPitch;
                pitchSet = true;
                aimed = true;
                mc.player.rotationPitch = 90.0F;
                return;
            }
            mc.player.rotationPitch = 90.0F;
            // a plain right click could open a chest or door underfoot, so the item is used directly
            mc.playerController.processRightClick(mc.player, mc.world, EnumHand.MAIN_HAND);
            cooldown = Math.max(1, delay.getSettingValue().intValue());
            aimed = false;
            return;
        }

        stopThrowing(mc);
    }

    private int findPotion(Minecraft mc) {
        int normal = -1;
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = mc.player.inventory.getStackInSlot(slot);
            if (stack.func_190926_b() || stack.getItem() != Items.SPLASH_POTION) continue;
            String name = net.minecraft.potion.PotionType.REGISTRY
                    .getNameForObject(PotionUtils.getPotionFromItem(stack)).getResourcePath();
            if (name == null) continue;
            boolean strong = name.equals("strong_healing");
            if (!name.equals("healing") && !strong) continue;
            if (strong) {
                if (preferStrong.getSettingValue()) return slot;
                if (normal == -1) normal = slot;
                continue;
            }
            if (normal == -1) normal = slot;
        }
        return normal;
    }

    private void stopThrowing(Minecraft mc) {
        if (throwing && prevSlot >= 0 && mc.player != null) {
            mc.player.inventory.currentItem = prevSlot;
        }
        if (pitchSet && mc.player != null && mc.player.rotationPitch == 90.0F) {
            mc.player.rotationPitch = savedPitch;
        }
        prevSlot = -1;
        throwing = false;
        aimed = false;
        pitchSet = false;
    }

    @Override
    public void onDisable() {
        super.onDisable();
        stopThrowing(Minecraft.getMinecraft());
        cooldown = 0;
    }

    @Override
    public void onWorldUnload() {
        prevSlot = -1;
        throwing = false;
        aimed = false;
        pitchSet = false;
        cooldown = 0;
    }
}
