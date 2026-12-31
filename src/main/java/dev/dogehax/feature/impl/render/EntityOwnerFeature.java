package dev.dogehax.feature.impl.render;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.ColorSetting;
import dev.dogehax.util.StopWatch;
import dev.dogehax.util.WorldRenderUtil;
import net.lax1dude.eaglercraft.EaglercraftUUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.entity.Entity;
import net.minecraft.entity.passive.EntityTameable;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.item.EntityEnderPearl;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;

public class EntityOwnerFeature extends Feature {

    public static ColorSetting color = new ColorSetting("Color", 0xFF3FC7FF);
    public static BooleanSetting showPearls = new BooleanSetting("ShowPearls", true);

    public static dev.dogehax.settings.impl.EntityFilterSetting filter =
            new dev.dogehax.settings.impl.EntityFilterSetting("Filter");

    private final StopWatch timer = new StopWatch();

    // rebuilt once per tick; rendering walks this cache every frame
    private final java.util.List<Entity> owned = new java.util.ArrayList<>();

    public EntityOwnerFeature() {
        super("EntityOwner", Category.Render, "Shows who owns the tamed animal you look at");
        settings.add(color);
        settings.add(showPearls);
        settings.add(filter);
    }

    @Override
    public void onDisable() {
        timer.reset();
        owned.clear();
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null) {
            owned.clear();
            return;
        }

        owned.clear();
        for (Entity entity : mc.world.loadedEntityList) {
            if (entity.isDead) continue;
            if (!filter.passes(entity)) continue;

            if (entity instanceof EntityTameable) {
                if (((EntityTameable) entity).getOwnerId() == null) continue;
                owned.add(entity);
            } else if (showPearls.getSettingValue() && entity instanceof EntityEnderPearl) {
                if (((EntityEnderPearl) entity).getThrower() == null) continue;
                owned.add(entity);
            }
        }

        if (mc.objectMouseOver != null
                && mc.objectMouseOver.typeOfHit == RayTraceResult.Type.ENTITY
                && mc.objectMouseOver.entityHit instanceof EntityTameable) {

            EntityTameable tameable = (EntityTameable) mc.objectMouseOver.entityHit;
            EaglercraftUUID ownerId = tameable.getOwnerId();

            if (ownerId != null && mc.player.getDistanceSqToEntity(tameable) <= 4.0 * 4.0
                    && timer.passed(3000)) {
                timer.reset();

                if (mc.ingameGUI != null) {
                    mc.ingameGUI.getChatGUI().printChatMessage(new TextComponentString(TextFormatting.GRAY
                            + "[EntityOwner] " + TextFormatting.WHITE + resolveOwnerName(mc, ownerId)));
                }
            }
        }
    }

    private static String resolveOwnerName(Minecraft mc, EaglercraftUUID ownerId) {
        EntityPlayer player = mc.world.getPlayerEntityByUUID(ownerId);
        if (player != null && player.getName() != null) return player.getName();

        if (mc.getConnection() != null) {
            NetworkPlayerInfo info = mc.getConnection().getPlayerInfo(ownerId);
            if (info != null && info.getGameProfile() != null && info.getGameProfile().getName() != null) {
                return info.getGameProfile().getName();
            }
        }
        return "Unknown";
    }

    private final java.util.List<AxisAlignedBB> batch = new java.util.ArrayList<>();

    @Override
    public void onRender3D(float partialTicks) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null || owned.isEmpty()) return;
        // stale viewerPos window right after a world load
        if (!WorldRenderUtil.overlaysReady()) return;

        int argb = color.getSettingValue();
        java.util.List<AxisAlignedBB> batch = this.batch;
        batch.clear();
        for (Entity entity : owned) {
            if (entity.isDead) continue;
            batch.add(dev.dogehax.feature.impl.render.ESPFeature.interpolate(
                    entity.getEntityBoundingBox(), entity, partialTicks));
        }
        WorldRenderUtil.drawBoxes(batch, argb, true);
    }
}
