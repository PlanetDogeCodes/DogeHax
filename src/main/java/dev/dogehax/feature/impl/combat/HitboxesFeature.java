package dev.dogehax.feature.impl.combat;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;

public class HitboxesFeature extends Feature {

    public static DoubleSetting expand = new DoubleSetting("Expand", 0.5, 0, 2, 0.1);
    public static BooleanSetting players = new BooleanSetting("Players", true);
    public static BooleanSetting monsters = new BooleanSetting("Monsters", true);
    public static BooleanSetting animals = new BooleanSetting("Animals", false);

    public static dev.dogehax.settings.impl.EntityFilterSetting filter =
            new dev.dogehax.settings.impl.EntityFilterSetting("Filter");

    private static boolean active;

    public HitboxesFeature() {
        super("Hitboxes", Category.Combat, "Expands entity hitboxes so your attacks land");
        settings.add(expand);
        settings.add(players);
        settings.add(monsters);
        settings.add(animals);
        settings.add(filter);
    }

    public static float getExpand(Entity entity) {
        if (!active || entity == null) return 0.0F;
        try {
            // the integrated server shares this Entity class and must keep vanilla boxes
            if (entity.world == null || !entity.world.isRemote) return 0.0F;
            Minecraft mc = Minecraft.getMinecraft();
            if (mc == null || mc.player == null || entity == mc.player) return 0.0F;
            float value = expand.getSettingValue().floatValue();
            if (value <= 0.0F) return 0.0F;
            if (!filter.filter().isOff()) {
                return filter.passes(entity) ? value : 0.0F;
            }
            if (entity instanceof net.minecraft.entity.player.EntityPlayer) {
                return players.getSettingValue() ? value : 0.0F;
            }
            if (entity instanceof net.minecraft.entity.monster.IMob) {
                return monsters.getSettingValue() ? value : 0.0F;
            }
            if (entity instanceof net.minecraft.entity.passive.EntityAnimal) {
                return animals.getSettingValue() ? value : 0.0F;
            }
            return 0.0F;
        } catch (Throwable ignored) {
            return 0.0F;
        }
    }

    @Override
    public void onEnable() {
        super.onEnable();
        active = true;
    }

    @Override
    public void onDisable() {
        super.onDisable();
        active = false;
    }
}
