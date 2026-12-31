package dev.dogehax.feature.impl.render;

import dev.dogehax.Category;
import dev.dogehax.event.Event;
import dev.dogehax.event.impl.EventReceivePacket;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.settings.impl.ModeSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.play.server.SPacketTimeUpdate;

public class TimeChangerFeature extends Feature {

    public enum TimeMode {
        Morning(0),
        Noon(6000),
        Evening(12000),
        Night(18000),
        Custom(-1);

        final long worldTime;

        TimeMode(long worldTime) {
            this.worldTime = worldTime;
        }

        public long getWorldTime() {
            return worldTime;
        }
    }

    public static ModeSetting<TimeMode> mode = new ModeSetting<>("Mode", TimeMode.Morning);
    public static DoubleSetting time = new DoubleSetting("Time", 0, 0, 24000, 100);

    public TimeChangerFeature() {
        super("TimeChanger", Category.Render, "Changes the world time client-side");
        settings.add(mode);
        settings.add(time);
    }

    @Override
    public void onDisable() {
        // nothing to restore: the server re-sends its own time
    }

    @Override
    public void onEvent(Event e) {
        // the server time sync lands after our per-tick set, so cancel it or the time flickers back
        if (e instanceof EventReceivePacket && ((EventReceivePacket) e).packet instanceof SPacketTimeUpdate) {
            e.setCancelled(true);
        }
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.world == null) return;
        long worldTime = mode.getSettingValue() == TimeMode.Custom
                ? Math.round(time.getSettingValue())
                : mode.getSettingValue().getWorldTime();
        mc.world.setWorldTime(worldTime);
    }
}
