package dev.dogehax.feature.impl.render;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.ModeSetting;
import net.minecraft.client.Minecraft;

public class WeatherChangerFeature extends Feature {

    public enum WeatherMode {
        Clear,
        Rain,
        Thunder
    }

    public static ModeSetting<WeatherMode> mode = new ModeSetting<>("Mode", WeatherMode.Clear);
    public static dev.dogehax.settings.impl.DoubleSetting strength =
            new dev.dogehax.settings.impl.DoubleSetting("Strength", 1.0, 0.1, 1.0, 0.05);

    private float prevRain = 0.0F;
    private float prevThunder = 0.0F;
    // captured on the first tick with a world; enabling from the menu would capture 0.0
    private boolean captured = false;
    private Object lastWorld = null;

    // NoWeather reads our capture instead of the overridden live values
    public static boolean overriding() {
        WeatherChangerFeature self = self();
        return self != null && self.captured && self.isEnabled();
    }

    private static WeatherChangerFeature self() {
        if (dev.dogehax.DogeHax.featureManager == null) return null;
        return dev.dogehax.DogeHax.featureManager.getFeature(WeatherChangerFeature.class);
    }

    public static float trueRain() {
        WeatherChangerFeature self = self();
        return self == null ? 0.0F : self.prevRain;
    }

    public static float trueThunder() {
        WeatherChangerFeature self = self();
        return self == null ? 0.0F : self.prevThunder;
    }

    public WeatherChangerFeature() {
        super("WeatherChanger", Category.Render, "Overrides the client-side weather");
        settings.add(mode);
        settings.add(strength);
    }

    @Override
    public void onEnable() {
        captured = false;
    }

    @Override
    public void onDisable() {
        Minecraft mc = Minecraft.getMinecraft();
        captured = false;
        if (mc.world == null || lastWorld != mc.world) return; // a stale capture belongs to another world
        mc.world.setRainStrength(prevRain);
        mc.world.setThunderStrength(prevThunder);
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.world == null) return;

        if (lastWorld != mc.world) {
            lastWorld = mc.world;
            captured = false;
        }

        if (!captured) {
            if (NoWeatherFeature.overriding()) {
                // NoWeather may have zeroed the sky already; only its capture holds the real weather
                prevRain = NoWeatherFeature.trueRain();
                prevThunder = NoWeatherFeature.trueThunder();
            } else {
                prevRain = mc.world.getRainStrength(1.0F);
                prevThunder = mc.world.getThunderStrength(1.0F);
            }
            captured = true;
        }

        switch (mode.getSettingValue()) {
            case Clear -> {
                mc.world.setRainStrength(0.0F);
                mc.world.setThunderStrength(0.0F);
            }
            case Rain -> {
                mc.world.setRainStrength(strength.getSettingValue().floatValue());
                mc.world.setThunderStrength(0.0F);
            }
            case Thunder -> {
                mc.world.setRainStrength(strength.getSettingValue().floatValue());
                mc.world.setThunderStrength(strength.getSettingValue().floatValue());
            }
        }
    }

    @Override
    public void onEvent(dev.dogehax.event.Event e) {
        // game state ids 1, 2, 7 and 8 carry the server's weather
        if (!(e instanceof dev.dogehax.event.impl.EventReceivePacket)) return;
        Object packet = ((dev.dogehax.event.impl.EventReceivePacket) e).getPacket();
        if (packet instanceof net.minecraft.network.play.server.SPacketChangeGameState) {
            net.minecraft.network.play.server.SPacketChangeGameState state =
                    (net.minecraft.network.play.server.SPacketChangeGameState) packet;
            int id = state.getGameState();
            if (id == 1 || id == 2 || id == 7 || id == 8) {
                e.setCancelled(true);
            }
        }
    }

    @Override
    public void onWorldUnload() {
        lastWorld = null;
    }
}
