package dev.dogehax.feature.impl.combat;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.DoubleSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityFallingBlock;
import net.minecraft.init.Blocks;

public class AntiAnvilFeature extends Feature {

    public static DoubleSetting speed = new DoubleSetting("DodgeSpeed", 0.5, 0.1, 2.0, 0.1);
    public static DoubleSetting height = new DoubleSetting("CheckHeight", 3.0, 1.0, 8.0, 1.0);
    public static DoubleSetting radius = new DoubleSetting("HorizontalRadius", 1.5, 0.5, 5.0, 0.25);

    public AntiAnvilFeature() {
        super("AntiAnvil", Category.Combat, "Sidesteps anvils falling on your head");
        settings.add(speed);
        settings.add(height);
        settings.add(radius);
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null) return;
        if (mc.currentScreen != null) return;

        double h = height.getSettingValue();
        double r = radius.getSettingValue();

        for (Entity o : mc.world.loadedEntityList) {
            if (!(o instanceof EntityFallingBlock)) continue;
            EntityFallingBlock falling = (EntityFallingBlock) o;
            if (falling.isDead) continue;
            if (falling.getBlock() == null || falling.getBlock().getBlock() != Blocks.ANVIL) continue;

            if (falling.posY < mc.player.posY || falling.posY - mc.player.posY > h) continue;

            double dx = mc.player.posX - falling.posX;
            double dz = mc.player.posZ - falling.posZ;
            double distSq = dx * dx + dz * dz;
            if (distSq > r * r) continue;

            double len = Math.sqrt(distSq);
            if (len < 0.05) {
                // directly under it: fixed direction, the normalisation below would divide by zero
                dx = 1.0;
                dz = 0.0;
                len = 1.0;
            }
            mc.player.motionX += (dx / len) * speed.getSettingValue();
            mc.player.motionZ += (dz / len) * speed.getSettingValue();
            return;
        }
    }
}
