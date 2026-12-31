package dev.dogehax.feature.impl.player;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.ModeSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;

public class NoFallFeature extends Feature {

    public enum Mode { Packet, NoGround }

    public static ModeSetting<Mode> mode = new ModeSetting<>("Mode", Mode.Packet);

    private boolean armed = false;

    public NoFallFeature() {
        super("NoFall", Category.Player, "Takes no fall damage");
        settings.add(mode);
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null) return;
        if (mode.getSettingValue() == Mode.NoGround) {
            EntityPlayerSP.dogehaxNoFall = 2; // force airborne in every packet
        } else {
            // claim only after a ground tick: a mid-fall claim applies the accumulated distance at once
            if (mc.player.onGround) {
                armed = true;
            }
            // at -0.5 vertical speed only ~2.1 blocks have fallen, under the server's 3-block threshold
            boolean falling = mc.player.motionY <= -0.5D && !mc.player.isElytraFlying();
            EntityPlayerSP.dogehaxNoFall = (armed && falling) ? 1 : 0;
        }
        mc.player.fallDistance = 0.0F;
    }

    @Override
    public void onEnable() {
        super.onEnable();
        armed = false;
        EntityPlayerSP.dogehaxNoFall = (mode.getSettingValue() == Mode.NoGround) ? 2 : 0;
    }

    @Override
    public void onDisable() {
        super.onDisable();
        armed = false;
        EntityPlayerSP.dogehaxNoFall = 0;
    }
}
