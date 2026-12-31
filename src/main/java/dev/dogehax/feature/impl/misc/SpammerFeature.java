package dev.dogehax.feature.impl.misc;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.settings.impl.ModeSetting;
import dev.dogehax.util.StopWatch;

import java.util.Random;

enum SpammerMessage {
    DogeDogeDoge, Gg, Ez, HiThere, DogeHaxV1
}

public class SpammerFeature extends Feature {

    public static DoubleSetting delay = new DoubleSetting("Delay", 1, 1, 60, 0.5);
    public static DoubleSetting delayJitter = new DoubleSetting("DelayJitter", 0.1, 0, 0.5, 0.05); // +/- fraction of the delay
    public static BooleanSetting disableOnDisconnect = new BooleanSetting("DisableOnDisconnect", true);
    public static ModeSetting<SpammerMessage> message =
            new ModeSetting<>("Message", SpammerMessage.DogeDogeDoge);
    public static BooleanSetting random = new BooleanSetting("Random", false);
    public static BooleanSetting bypass = new BooleanSetting("Bypass", false);

    private static final char[] BYPASS_CHARS = "abcdefghijklmnopqrstuvwxyz0123456789".toCharArray();

    private final StopWatch timer = new StopWatch();
    private long currentWindowMs = -1;
    private final Random rng = new Random();
    private SpammerMessage lastSent = null;

    public SpammerFeature() {
        super("Spammer", Category.Miscellaneous, "Sends chat messages on a timer");
        settings.add(delay);
        settings.add(delayJitter);
        settings.add(disableOnDisconnect);
        settings.add(message);
        settings.add(random);
        settings.add(bypass);
    }

    @Override
    public void onEnable() {
        super.onEnable();
        // the StopWatch ages since client boot, so reset or the first message fires at once
        timer.reset();
    }

    @Override
    public void onDisable() {
        super.onDisable();
        timer.reset();
    }

    @Override
    public void onUpdate() {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft();
        if (mc.currentScreen != null) {
            return;
        }

        // the window is drawn once per message (-1 = draw now); re-rolling every tick biased the wait short
        if (currentWindowMs < 0) {
            double d = delay.getSettingValue();
            double jt = delayJitter.getSettingValue();
            if (jt > 0.0) d *= 1.0 + (Math.random() * 2.0 - 1.0) * jt;
            currentWindowMs = (long) (d * 1000.0);
        }
        if (!timer.passed(currentWindowMs)) return;
        timer.reset();
        currentWindowMs = -1;

        SpammerMessage pick = message.getSettingValue();
        if (random.getSettingValue()) {
            SpammerMessage[] values = SpammerMessage.values();
            do {
                pick = values[rng.nextInt(values.length)];
            } while (values.length > 1 && pick == lastSent);
        }
        lastSent = pick;

        String text = textOf(pick);
        if (bypass.getSettingValue()) {
            // a random suffix defeats chat filters that mute repeated messages
            text = text + " " + BYPASS_CHARS[rng.nextInt(BYPASS_CHARS.length)]
                    + BYPASS_CHARS[rng.nextInt(BYPASS_CHARS.length)];
        }
        mc.player.sendChatMessage(text);
    }

    private static String textOf(SpammerMessage m) {
        switch (m) {
            case Gg: return "gg";
            case Ez: return "ez doge";
            case HiThere: return "hi doges";
            case DogeHaxV1: return "dogehax v1!";
            default: return "doge doge doge";
        }
    }

    @Override
    public void onEvent(dev.dogehax.event.Event e) {
        // the module tick stops once the player is gone, so watch for the disconnect packet
        if (disableOnDisconnect.getSettingValue()
                && e instanceof dev.dogehax.event.impl.EventReceivePacket) {
            Object packet = ((dev.dogehax.event.impl.EventReceivePacket) e).getPacket();
            if (packet instanceof net.minecraft.network.play.server.SPacketDisconnect && isEnabled()) {
                toggle();
            }
        }
    }
}
