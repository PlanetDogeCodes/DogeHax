package dev.dogehax.feature.impl.render;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.EntityListSetting;
import dev.dogehax.settings.impl.ModeSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityFallingBlock;

public class NoRenderFeature extends Feature {

    public enum Banners { Everything, None }

    public static BooleanSetting portalOverlay = new BooleanSetting("PortalOverlay", false);
    public static BooleanSetting nausea = new BooleanSetting("Nausea", false);
    public static BooleanSetting pumpkinOverlay = new BooleanSetting("PumpkinOverlay", false);
    public static BooleanSetting fireOverlay = new BooleanSetting("FireOverlay", false);
    public static BooleanSetting liquidOverlay = new BooleanSetting("LiquidOverlay", false);
    public static BooleanSetting inWallOverlay = new BooleanSetting("InWallOverlay", false);
    public static BooleanSetting vignette = new BooleanSetting("Vignette", false);
    public static BooleanSetting guiBackground = new BooleanSetting("GuiBackground", false);
    public static BooleanSetting totemAnimation = new BooleanSetting("TotemAnimation", false);
    public static BooleanSetting eatingParticles = new BooleanSetting("EatingParticles", false);
    public static BooleanSetting enchantGlint = new BooleanSetting("EnchantGlint", false);

    public static BooleanSetting bossBar = new BooleanSetting("BossBar", false);
    public static BooleanSetting scoreboard = new BooleanSetting("Scoreboard", false);
    public static BooleanSetting crosshair = new BooleanSetting("Crosshair", false);
    public static BooleanSetting title = new BooleanSetting("Title", false);
    public static BooleanSetting heldItemName = new BooleanSetting("HeldItemName", false);
    public static BooleanSetting obfuscation = new BooleanSetting("Obfuscation", false);
    public static BooleanSetting potionIcons = new BooleanSetting("PotionIcons", false);

    public static BooleanSetting weather = new BooleanSetting("Weather", false);
    public static BooleanSetting worldBorder = new BooleanSetting("WorldBorder", false);
    public static BooleanSetting blindness = new BooleanSetting("Blindness", false);
    public static BooleanSetting fog = new BooleanSetting("Fog", false);
    public static BooleanSetting enchTableBook = new BooleanSetting("EnchTableBook", false);
    public static BooleanSetting signText = new BooleanSetting("SignText", false);
    public static BooleanSetting blockBreakOverlay = new BooleanSetting("BlockBreakOverlay", false);
    public static BooleanSetting beaconBeams = new BooleanSetting("BeaconBeams", false);
    public static BooleanSetting fallingBlocks = new BooleanSetting("FallingBlocks", false);

    // cave culling lives inside compiled chunks, so a change must reload the renderers
    public static BooleanSetting caveCulling = new BooleanSetting("CaveCulling", false) {
        @Override
        public void setSettingValue(Boolean value) {
            Boolean before = getSettingValue();
            super.setSettingValue(value);
            // only a real flip reloads; a config import re-applying the same value must not rebuild chunks
            if (!java.util.Objects.equals(before, value)) {
                onCaveCullingChanged();
            }
        }
    };

    public static BooleanSetting mapMarkers = new BooleanSetting("MapMarkers", false);
    public static BooleanSetting mapContents = new BooleanSetting("MapContents", false);
    public static BooleanSetting fireworkExplosions = new BooleanSetting("FireworkExplosions", false);
    public static ModeSetting<Banners> banners = new ModeSetting<>("Banners", Banners.Everything);

    // matches by class, so a listed type also hides its subclasses
    public static EntityListSetting entities = new EntityListSetting("Entities", "");

    public static BooleanSetting armor = new BooleanSetting("Armor", false);
    public static BooleanSetting invisibility = new BooleanSetting("Invisibility", false);
    public static BooleanSetting spawnerEntities = new BooleanSetting("SpawnerEntities", false);
    public static BooleanSetting deadEntities = new BooleanSetting("DeadEntities", false);
    public static BooleanSetting nametags = new BooleanSetting("Nametags", false);

    private static volatile boolean active = false;

    public NoRenderFeature() {
        super("NoRender", Category.Render, "Stops overlays and other things from rendering");
        settings.add(portalOverlay);
        settings.add(nausea);
        settings.add(pumpkinOverlay);
        settings.add(fireOverlay);
        settings.add(liquidOverlay);
        settings.add(inWallOverlay);
        settings.add(vignette);
        settings.add(guiBackground);
        settings.add(totemAnimation);
        settings.add(eatingParticles);
        settings.add(enchantGlint);
        settings.add(bossBar);
        settings.add(scoreboard);
        settings.add(crosshair);
        settings.add(title);
        settings.add(heldItemName);
        settings.add(obfuscation);
        settings.add(potionIcons);
        settings.add(weather);
        settings.add(worldBorder);
        settings.add(blindness);
        settings.add(fog);
        settings.add(enchTableBook);
        settings.add(signText);
        settings.add(blockBreakOverlay);
        settings.add(beaconBeams);
        settings.add(fallingBlocks);
        settings.add(caveCulling);
        settings.add(mapMarkers);
        settings.add(mapContents);
        settings.add(fireworkExplosions);
        settings.add(banners);
        settings.add(entities);
        settings.add(armor);
        settings.add(invisibility);
        settings.add(spawnerEntities);
        settings.add(deadEntities);
        settings.add(nametags);
    }

    @Override
    public void onEnable() {
        super.onEnable();
        active = true;
        if (caveCulling.getSettingValue()) {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc != null && mc.renderGlobal != null && mc.world != null) {
                mc.renderGlobal.loadRenderers();
            }
        }
    }

    @Override
    public void onDisable() {
        super.onDisable();
        active = false;
        if (caveCulling.getSettingValue()) {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc != null && mc.renderGlobal != null && mc.world != null) {
                mc.renderGlobal.loadRenderers();
            }
        }
    }

    public static void onCaveCullingChanged() {
        if (!active) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc != null && mc.renderGlobal != null && mc.world != null) {
            mc.renderGlobal.loadRenderers();
        }
    }

    private static boolean on() {
        return active;
    }

    public static boolean noPortalOverlay() { return on() && portalOverlay.getSettingValue(); }
    public static boolean noNausea() { return on() && nausea.getSettingValue(); }
    public static boolean noPumpkinOverlay() { return on() && pumpkinOverlay.getSettingValue(); }
    public static boolean noFireOverlay() { return on() && fireOverlay.getSettingValue(); }
    public static boolean noLiquidOverlay() { return on() && liquidOverlay.getSettingValue(); }
    public static boolean noInWallOverlay() { return on() && inWallOverlay.getSettingValue(); }
    public static boolean noVignette() { return on() && vignette.getSettingValue(); }
    public static boolean noGuiBackground() { return on() && guiBackground.getSettingValue(); }
    public static boolean noTotemAnimation() { return on() && totemAnimation.getSettingValue(); }
    public static boolean noEatingParticles() { return on() && eatingParticles.getSettingValue(); }
    public static boolean noEnchantGlint() { return on() && enchantGlint.getSettingValue(); }

    public static boolean noBossBar() { return on() && bossBar.getSettingValue(); }
    public static boolean noScoreboard() { return on() && scoreboard.getSettingValue(); }
    public static boolean noCrosshair() { return on() && crosshair.getSettingValue(); }
    public static boolean noTitle() { return on() && title.getSettingValue(); }
    public static boolean noHeldItemName() { return on() && heldItemName.getSettingValue(); }
    public static boolean noObfuscation() { return on() && obfuscation.getSettingValue(); }
    public static boolean noPotionIcons() { return on() && potionIcons.getSettingValue(); }

    public static boolean noWeather() { return on() && weather.getSettingValue(); }
    public static boolean noWorldBorder() { return on() && worldBorder.getSettingValue(); }
    public static boolean noBlindness() { return on() && blindness.getSettingValue(); }
    public static boolean noFog() { return on() && fog.getSettingValue(); }
    public static boolean noEnchTableBook() { return on() && enchTableBook.getSettingValue(); }
    public static boolean noSignText() { return on() && signText.getSettingValue(); }
    public static boolean noBlockBreakOverlay() { return on() && blockBreakOverlay.getSettingValue(); }
    public static boolean noBeaconBeams() { return on() && beaconBeams.getSettingValue(); }
    public static boolean noCaveCulling() { return on() && caveCulling.getSettingValue(); }
    public static boolean noMapMarkers() { return on() && mapMarkers.getSettingValue(); }
    public static boolean noMapContents() { return on() && mapContents.getSettingValue(); }
    public static boolean noFireworkExplosions() { return on() && fireworkExplosions.getSettingValue(); }
    public static boolean noBanners() { return on() && banners.getSettingValue() == Banners.None; }

    // called from RenderManager
    public static boolean hidesEntity(Entity entity) {
        if (!on() || entity == null) return false;
        if (fallingBlocks.getSettingValue() && entity instanceof EntityFallingBlock) return true;
        if (deadEntities.getSettingValue() && entity instanceof EntityLivingBase
                        && ((EntityLivingBase) entity).getHealth() <= 0.0F) return true;
        java.util.Set<Class<? extends Entity>> hidden = entities.getClasses();
        if (!hidden.isEmpty()) {
            for (Class<? extends Entity> cls : hidden) {
                if (cls != null && cls.isInstance(entity)) return true;
            }
        }
        return false;
    }

    public static boolean noArmor() { return on() && armor.getSettingValue(); }

    // invisible entities render as translucent ghosts rather than vanishing
    public static boolean noInvisibility() { return on() && invisibility.getSettingValue(); }

    public static boolean noSpawnerEntities() { return on() && spawnerEntities.getSettingValue(); }
    public static boolean noNametags() { return on() && nametags.getSettingValue(); }
}
