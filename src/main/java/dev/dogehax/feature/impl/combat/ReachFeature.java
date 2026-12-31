package dev.dogehax.feature.impl.combat;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.DoubleSetting;
import net.minecraft.client.multiplayer.PlayerControllerMP;

public class ReachFeature extends Feature {

    public static DoubleSetting extraBlock = new DoubleSetting("ExtraBlockReach", 0, 0, 1, 0.1);
    public static DoubleSetting extraEntity = new DoubleSetting("ExtraEntityReach", 0, 0, 1, 0.1);

    public ReachFeature() {
        super("Reach", Category.Combat, "Gives you super long arms: extra block reach and a separate extra entity reach");
        settings.add(extraBlock);
        settings.add(extraEntity);
    }

    @Override
    public void onUpdate() {
        PlayerControllerMP.extraReach = extraBlock.getSettingValue().floatValue();
        PlayerControllerMP.extraEntityReach = extraEntity.getSettingValue().floatValue();
    }

    @Override
    public void onDisable() {
        super.onDisable();
        PlayerControllerMP.extraReach = 0.0F;
        PlayerControllerMP.extraEntityReach = 0.0F;
    }
}
