package dev.dogehax.feature.impl.render;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import net.minecraft.client.Minecraft;

public class NoWeatherFeature extends Feature {

    public static BooleanSetting noRain = new BooleanSetting("NoRain", true);
    public static BooleanSetting noThunder = new BooleanSetting("NoThunder", true);

    private float prevRain = 0.0F, prevThunder = 0.0F;
    private boolean captured = false;
    private Object lastWorld = null;

    // WeatherChanger reads our capture instead of the zeroed live values
    public static boolean overriding() {
        NoWeatherFeature self = self();
        return self != null && self.captured && isEnabled0(self);
    }

    private static NoWeatherFeature self() {
        if (dev.dogehax.DogeHax.featureManager == null) return null;
        return dev.dogehax.DogeHax.featureManager.getFeature(NoWeatherFeature.class);
    }

    private static boolean isEnabled0(NoWeatherFeature f) {
        return f.isEnabled();
    }

    public static float trueRain() {
        NoWeatherFeature self = self();
        return self == null ? 0.0F : self.prevRain;
    }

    public static float trueThunder() {
        NoWeatherFeature self = self();
        return self == null ? 0.0F : self.prevThunder;
    }

    public NoWeatherFeature() {
        super("NoWeather", Category.Render, "No rain or thunder");
        settings.add(noRain);
        settings.add(noThunder);
    }

    @Override
    public void onEnable() {
        super.onEnable();
        captured = false;
    }

    @Override
    public void onDisable() {
        Minecraft mc = Minecraft.getMinecraft();
        captured = false;
        if (mc.world == null || lastWorld != mc.world) return; // a stale capture belongs to another world
        // the server only re-sends weather on the next change, so restore the real values here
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
            if (WeatherChangerFeature.overriding()) {
                // WeatherChanger may have zeroed the sky already; only its capture holds the real weather
                prevRain = WeatherChangerFeature.trueRain();
                prevThunder = WeatherChangerFeature.trueThunder();
            } else {
                prevRain = mc.world.getRainStrength(1.0F);
                prevThunder = mc.world.getThunderStrength(1.0F);
            }
            captured = true;
        }

        if (noRain.getSettingValue()) {
            mc.world.setRainStrength(0.0F);
        }
        if (noThunder.getSettingValue()) {
            mc.world.setThunderStrength(0.0F);
        }
    }

    @Override
    public void onWorldUnload() {
        lastWorld = null;
    }
}
