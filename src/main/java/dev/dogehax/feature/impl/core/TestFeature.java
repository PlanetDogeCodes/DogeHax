package dev.dogehax.feature.impl.core;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.gui.ClickGuiScreen;
import dev.dogehax.settings.impl.*;
import net.minecraft.client.Minecraft;

public class TestFeature extends Feature {

    public static ColorSetting example = new ColorSetting("Example", -1);
    public static DoubleSetting example1 = new DoubleSetting("Example", 1, 0, 1000, 1);
    public static BooleanSetting example2 = new BooleanSetting("Example", true);
    public static ModeSetting example3 = new ModeSetting("Example",Test.one);

    @Override
    public boolean visible() {return false;}

    public TestFeature() {
        super("TestFeature", Category.Core, "Description");
        settings.add(example);
        settings.add(example1);
        settings.add(example2);
        settings.add(example3);
    }

    public enum Test {
        one,
        two,
        three
    }
}
