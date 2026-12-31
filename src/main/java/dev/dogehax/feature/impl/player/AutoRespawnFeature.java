package dev.dogehax.feature.impl.player;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.DoubleSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGameOver;

public class AutoRespawnFeature extends Feature {

    public static DoubleSetting delay = new DoubleSetting("Delay", 0, 0, 5, 0.5);

    private int retryCooldown = 0;
    private int waitTicks = -1; // -1 = not currently on the death screen

    public AutoRespawnFeature() {
        super("AutoRespawn", Category.Player, "Respawns automatically after death");
        settings.add(delay);
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null) return;
        if (!(mc.currentScreen instanceof GuiGameOver)) {
            retryCooldown = 0;
            waitTicks = -1;
            return;
        }

        if (waitTicks < 0) {
            waitTicks = (int) Math.round(delay.getSettingValue() * 20.0D); // seconds -> ticks
        }
        if (waitTicks > 0) {
            waitTicks--;
            return;
        }

        if (retryCooldown > 0) { // one request per second: the server needs a beat to answer
            retryCooldown--;
            return;
        }

        mc.player.respawnPlayer();
        retryCooldown = 20;
        if (mc.currentScreen instanceof GuiGameOver) {
            mc.displayGuiScreen(null);
        }
    }
}
