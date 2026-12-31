package dev.dogehax.feature.impl.player;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.util.StopWatch;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.util.text.TextComponentString;

public class AutoLogFeature extends Feature {

    public static DoubleSetting health = new DoubleSetting("Health", 6, 0, 19, 1);
    public static BooleanSetting smart = new BooleanSetting("Smart", true);
    public static BooleanSetting warn = new BooleanSetting("Warn5s", true);
    public static BooleanSetting toggleOff = new BooleanSetting("ToggleOff", true);
    public static DoubleSetting totemPops = new DoubleSetting("TotemPops", 0, 0, 10, 1);

    private final StopWatch warnTimer = new StopWatch();
    private boolean warning = false;
    private int pops = 0;
    private Object lastWorld = null;

    public AutoLogFeature() {
        super("AutoLog", Category.Player, "Logs you out when your health is critical");
        settings.add(health);
        settings.add(smart);
        settings.add(warn);
        settings.add(toggleOff);
        settings.add(totemPops);
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null) return;
        if (lastWorld != mc.world) {
            lastWorld = mc.world;
            pops = 0;
            warning = false;
        }
        // no screen gate on purpose: chat is exactly when you cannot react manually

        double hp = mc.player.getHealth();
        double threshold = health.getSettingValue();
        boolean critical = hp <= threshold;
        boolean smartCritical = smart.getSettingValue() && hp <= threshold + 2 && mc.player.hurtTime > 0;
        boolean popCritical = totemPops.getSettingValue() > 0 && pops >= totemPops.getSettingValue().intValue();

        if (!critical && !smartCritical && !popCritical) {
            if (warning) {
                warning = false;
                warnTimer.reset();
            }
            return;
        }

        if (warn.getSettingValue() && !warning) {
            warning = true;
            warnTimer.reset();
            chat(mc, "[AutoLog] Health is " + (int) hp + ", logging out in 5s!");
            return;
        }

        if (warning && !warnTimer.passed(5000)) return;

        if (critical || smartCritical) {
            chat(mc, "[AutoLog] Logged out with " + (int) hp + " health.");
        } else {
            chat(mc, "[AutoLog] Logged out after " + pops + " totem pops.");
        }
        // the vanilla quit sequence; skipping shutdownIntegratedServer leaks the singleplayer server
        if (mc.world != null) {
            mc.world.sendQuittingDisconnectingPacket();
        }
        mc.loadWorld(null);
        mc.shutdownIntegratedServer(new GuiMainMenu());

        if (toggleOff.getSettingValue()) {
            warning = false;
            toggle();
        }
    }

    @Override
    public void onEvent(dev.dogehax.event.Event e) {
        // entity status 35 = own totem pop
        if (!(e instanceof dev.dogehax.event.impl.EventReceivePacket)) return;
        Object packet = ((dev.dogehax.event.impl.EventReceivePacket) e).getPacket();
        if (packet instanceof net.minecraft.network.play.server.SPacketEntityStatus) {
            net.minecraft.network.play.server.SPacketEntityStatus status =
                    (net.minecraft.network.play.server.SPacketEntityStatus) packet;
            Minecraft mc = Minecraft.getMinecraft();
            if (status.getOpCode() == 35 && mc.player != null && mc.world != null
                    && status.getEntity(mc.world) == mc.player) {
                pops++;
            }
        }
    }

    private static void chat(Minecraft mc, String message) {
        if (mc.player != null) {
            mc.player.addChatMessage(new TextComponentString(message));
        }
    }

    @Override
    public void onDisable() {
        super.onDisable();
        warning = false;
        pops = 0;
    }

    @Override
    public void onWorldUnload() {
        lastWorld = null;
    }
}
