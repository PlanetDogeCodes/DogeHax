package dev.dogehax.feature.impl.render;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.network.play.client.CPacketUseEntity;

public class TargetHUDFeature extends Feature {

    // defaults sit clear of the HUD column and the chat band
    public static DoubleSetting posX = new DoubleSetting("X", 140, 0, 2000, 1);
    public static DoubleSetting posY = new DoubleSetting("Y", 250, 0, 2000, 1);
    public static DoubleSetting holdTime = new DoubleSetting("HoldTicks", 60, 20, 200, 5);
    public static BooleanSetting showArmor = new BooleanSetting("Armor", true);
    public static BooleanSetting playersOnly = new BooleanSetting("PlayersOnly", true);

    private static EntityLivingBase target;
    private static int lastHitTick = Integer.MIN_VALUE;

    public TargetHUDFeature() {
        super("TargetHUD", Category.Render, "Shows the name, health and armor of the entity you are fighting");
        settings.add(posX);
        settings.add(posY);
        settings.add(holdTime);
        settings.add(showArmor);
        settings.add(playersOnly);
    }

    @Override
    public void onDisable() {
        super.onDisable();
        target = null;
    }

    @Override
    public void onEvent(dev.dogehax.event.Event e) {
        if (!(e instanceof dev.dogehax.event.impl.EventSendPacket)) return;
        if (e.isCancelled()) return; // a module ate this packet: it never landed
        Object packet = ((dev.dogehax.event.impl.EventSendPacket) e).getPacket();
        if (!(packet instanceof CPacketUseEntity)) return;
        CPacketUseEntity use = (CPacketUseEntity) packet;
        Minecraft mc = Minecraft.getMinecraft();
        try {
            if (use.getAction() != CPacketUseEntity.Action.ATTACK) return;
            if (mc.player == null || mc.world == null) return;
            net.minecraft.entity.Entity hit = use.getEntityFromWorld(mc.world);
            if (!(hit instanceof EntityLivingBase)) return;
            EntityLivingBase living = (EntityLivingBase) hit;
            if (playersOnly.getSettingValue() && !(living instanceof net.minecraft.entity.player.EntityPlayer)) {
                return;
            }
            target = living;
            lastHitTick = mc.player.ticksExisted;
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null) { target = null; return; }
        if (target == null) return;
        // a target from another world would never time out: the tick clock restarted
        if (target.world != mc.world) {
            target = null;
            return;
        }
        boolean expired = mc.player.ticksExisted - lastHitTick > holdTime.getSettingValue().intValue();
        if (expired || target.isDead || !target.isEntityAlive()) {
            target = null;
        }
    }

    @Override
    public void onRender2D() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.fontRendererObj == null || target == null) return;
        if (mc.currentScreen != null) return;
        try {
            drawCard(mc, target);
        } catch (Throwable ignored) {
        }
    }

    private static void drawCard(Minecraft mc, EntityLivingBase t) {
        int x = posX.getSettingValue().intValue();
        int y = posY.getSettingValue().intValue();
        int w = 130;

        String name = t.getName();
        float hp = Math.max(t.getHealth(), 0.0F);
        float max = Math.max(t.getMaxHealth(), 1.0F);
        double ratio = Math.max(0.0D, Math.min(1.0D, hp / max));

        Gui.drawRect(x, y, x + w, y + 44, 0x90101418);
        Gui.drawRect(x, y, x + w, y + 1,
                0xFF000000 | (0x00FFFFFF & dev.dogehax.feature.impl.core.ClickGuiFeature.enabledColor.getSettingValue()));

        // the name and the row strings are cached; they only change at tick rate
        if (shownName == null || shownNameFor == null || !shownNameFor.equals(name) || shownWidth != w) {
            shownNameFor = name;
            shownWidth = w;
            String shown = name;
            while (shown.length() > 1 && mc.fontRendererObj.getStringWidth(shown) > w - 8) {
                shown = shown.substring(0, shown.length() - 1);
            }
            shownName = shown;
        }
        mc.fontRendererObj.drawStringWithShadow(shownName, x + 4, y + 4, 0xFFE8E8E8);

        int hpKey = (int) Math.ceil(hp);
        int maxKey = (int) Math.ceil(max);
        int armorKey = showArmor.getSettingValue() ? t.getTotalArmorValue() : -1;
        if (hpText == null || hpKey != hpTextHp || maxKey != hpTextMax || armorKey != hpTextArmor) {
            hpTextHp = hpKey;
            hpTextMax = maxKey;
            hpTextArmor = armorKey;
            hpText = hpKey + " / " + maxKey + " hp";
            if (armorKey >= 0) {
                hpText = hpText + "  (" + armorKey + " armor)";
            }
        }
        mc.fontRendererObj.drawStringWithShadow(hpText, x + 4, y + 15, 0xFFC8C8C8);

        int barY = y + 30;
        Gui.drawRect(x + 4, barY, x + w - 4, barY + 8, 0xFF000000);
        int barW = (int) Math.round((w - 8) * ratio);
        if (barW > 0) {
            int green = (int) (ratio * 255.0D);
            int red = (int) ((1.0D - ratio) * 255.0D);
            Gui.drawRect(x + 4, barY, x + 4 + barW, barY + 8, 0xFF000000 | (red << 16) | (green << 8));
        }
        if (t.hurtTime > 0) {
            Gui.drawRect(x + 4, barY, x + w - 4, barY + 8, 0x40FFFFFF);
        }
    }

    private static String shownName, shownNameFor;
    private static int shownWidth = -1;
    private static String hpText;
    private static int hpTextHp, hpTextMax, hpTextArmor = -1;

}
