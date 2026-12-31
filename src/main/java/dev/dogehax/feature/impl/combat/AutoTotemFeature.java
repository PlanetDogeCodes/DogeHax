package dev.dogehax.feature.impl.combat;

import dev.dogehax.Category;
import dev.dogehax.event.Event;
import dev.dogehax.event.impl.EventReceivePacket;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.settings.impl.ModeSetting;
import dev.dogehax.util.DamageUtils;
import dev.dogehax.util.InvUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.server.SPacketEntityStatus;

public class AutoTotemFeature extends Feature {

    public enum Mode { Smart, Strict }

    public static BooleanSetting smartDelay = new BooleanSetting("SmartDelay", true);
    public static DoubleSetting smartMin = new DoubleSetting("SmartMin", 2, 0, 20, 1);
    public static DoubleSetting smartMax = new DoubleSetting("SmartMax", 6, 0, 20, 1);

    public static ModeSetting<Mode> mode = new ModeSetting<>("Mode", Mode.Smart);
    public static DoubleSetting delay = new DoubleSetting("Delay", 0, 0, 20, 1);
    public static DoubleSetting health = new DoubleSetting("Health", 10, 0, 36, 1);
    public static BooleanSetting elytra = new BooleanSetting("Elytra", true);
    public static BooleanSetting fall = new BooleanSetting("Fall", true);
    public static BooleanSetting explosion = new BooleanSetting("Explosion", true);

    public static boolean locked;

    private int totems = 0;
    private int ticks = 0;
    private int reactLeft; // game ticks left in the reaction window
    private boolean needFresh = true; // the need was absent last tick

    public AutoTotemFeature() {
        super("AutoTotem", Category.Combat, "Automatically equips a totem in your offhand");
        settings.add(mode);
        settings.add(delay);
        settings.add(health);
        settings.add(smartDelay);
        settings.add(smartMin);
        settings.add(smartMax);
        settings.add(elytra);
        settings.add(fall);
        settings.add(explosion);
    }

    private static boolean cachedLow = false;
    private static int sweepCooldown = 0;

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.playerController == null) return;
        if (mc.player.isSpectator()) return;

        int slot = InvUtils.find(mc, Items.TOTEM_OF_UNDYING);
        totems = slot == -1 ? 0 : 1;

        if (totems <= 0) {
            locked = false;
            reactLeft = 0;
            needFresh = true;
            return;
        }
        if (reactLeft > 0) reactLeft--; // game ticks, so the Delay setting cannot stretch the window

        if (ticks < delay.getSettingValue().intValue()) {
            ticks++;
            return;
        }
        ticks = 0;

        // the damage sweep is costly: reuse its verdict for a couple of ticks unless just hurt
        if (sweepCooldown > 0 && mc.player.hurtTime == 0) {
            sweepCooldown--;
        } else {
            boolean low = mc.player.getHealth() + mc.player.getAbsorptionAmount()
                    - DamageUtils.possibleHealthReductions(
                            explosion.getSettingValue(), fall.getSettingValue())
                    <= health.getSettingValue();
            cachedLow = low;
            sweepCooldown = 2;
        }
        boolean ely = elytra.getSettingValue() && mc.player.isElytraFlying();

        locked = mode.getSettingValue() == Mode.Strict
                || (mode.getSettingValue() == Mode.Smart && (cachedLow || ely));

        boolean needsTotem = locked && mc.player.getHeldItemOffhand().getItem() != Items.TOTEM_OF_UNDYING;

        if (needsTotem) {
            // SmartDelay: a fresh trigger waits out a random reaction window before the swap
            if (smartDelay.getSettingValue()) {
                if (needFresh) {
                    needFresh = false;
                    int min = Math.min(smartMin.getSettingValue().intValue(), smartMax.getSettingValue().intValue());
                    int max = Math.max(smartMin.getSettingValue().intValue(), smartMax.getSettingValue().intValue());
                    reactLeft = min + (int) (Math.random() * (max - min + 1));
                }
                if (reactLeft > 0) return;
            }
            InvUtils.moveToOffhand(slot);
        } else {
            needFresh = true;
        }
    }

    @Override
    public void onEvent(Event event) {
        if (event instanceof EventReceivePacket) {
            Object packet = ((EventReceivePacket) event).getPacket();
            if (packet instanceof SPacketEntityStatus) {
                SPacketEntityStatus status = (SPacketEntityStatus) packet;
                if (status.getOpCode() == 35) { // totem pop opcode
                    Minecraft mc = Minecraft.getMinecraft();
                    if (mc.player != null && mc.world != null) {
                        Entity entity = status.getEntity(mc.world);
                        if (entity == mc.player) ticks = Integer.MAX_VALUE; // above any delay, so the swap runs next tick
                    }
                }
            }
        }
    }

    @Override
    public void onDisable() {
        super.onDisable();
        locked = false;
        ticks = 0;
        sweepCooldown = 0;
        cachedLow = false;
        reactLeft = 0;
        needFresh = true;
    }
}
