package dev.dogehax.feature.impl.player;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.settings.impl.ModeSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerControllerMP;
import net.minecraft.init.MobEffects;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.math.BlockPos;

public class FastBreakFeature extends Feature {

    public enum FastBreakMode { Normal, Haste, Damage }

    public static ModeSetting<FastBreakMode> mode = new ModeSetting<>("Mode", FastBreakMode.Normal);
    public static DoubleSetting modifier = new DoubleSetting("Modifier", 1.4, 0.1, 3.0, 0.1);
    public static DoubleSetting hasteAmplifier = new DoubleSetting("HasteAmplifier", 2, 1, 5, 1);
    public static BooleanSetting instamine = new BooleanSetting("Instamine", true);

    private static final int HASTE_REFRESH_TICKS = 200; // we re-add before it can run out

    private boolean ownHaste = false;

    public FastBreakFeature() {
        super("FastBreak", Category.Player, "Quickly mines blocks: Normal / Haste / Damage modes");
        settings.add(mode);
        settings.add(modifier);
        settings.add(hasteAmplifier);
        settings.add(instamine);
    }

    private static float currentPerTick(Minecraft mc, PlayerControllerMP controller) {
        BlockPos pos = controller.getCurrentBlock();
        if (pos == null) return 0.0F;
        return mc.world.getBlockState(pos).getPlayerRelativeBlockHardness(mc.player, mc.world, pos);
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.playerController == null || mc.world == null) return;
        PlayerControllerMP controller = mc.playerController;

        switch (mode.getSettingValue()) {
            case Haste: {
                // only our own short effect is ever replaced; real potions last far longer
                int amplifier = Math.max(1, hasteAmplifier.getSettingValue().intValue()) - 1;
                PotionEffect haste = mc.player.getActivePotionEffect(MobEffects.HASTE);
                boolean ours = haste != null && haste.getDuration() <= HASTE_REFRESH_TICKS + 20;
                boolean weakerOurs = ours && haste.getAmplifier() < amplifier;
                if (haste == null || weakerOurs || (ours && haste.getDuration() <= HASTE_REFRESH_TICKS)) {
                    mc.player.addPotionEffect(new PotionEffect(MobEffects.HASTE,
                            HASTE_REFRESH_TICKS + 20, amplifier, false, true));
                    ownHaste = true;
                }
                break;
            }
            case Damage: {
                removeOwnHaste();
                // snap when the next tick would cross vanilla's 0.7 break threshold
                if (controller.curBlockDamageMP > 0.0F && instamine.getSettingValue()) {
                    float perTick = currentPerTick(mc, controller);
                    if (controller.curBlockDamageMP + perTick >= 0.7F) {
                        controller.curBlockDamageMP = 1.0F;
                    }
                }
                break;
            }
            default: {
                removeOwnHaste();
                if (controller.curBlockDamageMP > 0.0F && modifier.getSettingValue() > 1.0) {
                    float perTick = currentPerTick(mc, controller);
                    if (perTick > 0.0F) {
                        float extra = perTick * (modifier.getSettingValue().floatValue() - 1.0F);
                        controller.curBlockDamageMP = Math.min(1.0F, controller.curBlockDamageMP + extra);
                    }
                }
                break;
            }
        }

        controller.blockHitDelay = 0;
    }

    @Override
    public void onDisable() {
        super.onDisable();
        removeOwnHaste();
    }

    private void removeOwnHaste() {
        if (!ownHaste) return;
        ownHaste = false;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null) return;
        PotionEffect haste = mc.player.getActivePotionEffect(MobEffects.HASTE);
        // remove only the one we are still refreshing (short duration)
        if (haste != null && haste.getDuration() <= HASTE_REFRESH_TICKS + 20) {
            mc.player.removePotionEffect(MobEffects.HASTE);
        }
    }
}
