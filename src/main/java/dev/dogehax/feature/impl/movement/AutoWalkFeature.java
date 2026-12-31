package dev.dogehax.feature.impl.movement;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.ModeSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;

public class AutoWalkFeature extends Feature {

    public enum Direction { Forwards, Backwards, Left, Right }

    public static ModeSetting<Direction> direction = new ModeSetting<>("Direction", Direction.Forwards);
    public static BooleanSetting disableOnInput = new BooleanSetting("DisableOnInput", false);

    private boolean holding = false;
    private int heldKeyCode = 0;

    public AutoWalkFeature() {
        super("AutoWalk", Category.Movement, "Holds the walk key for you");
        settings.add(direction);
        settings.add(disableOnInput);
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.gameSettings == null) return;

        int keyCode = keyFor(mc, direction.getSettingValue());

        if (disableOnInput.getSettingValue() && mc.player != null && mc.currentScreen == null) {
            if (userPressingOther(mc, keyCode)) {
                releaseIfNotHeld(mc, keyCode);
                holding = false;
                heldKeyCode = 0;
                toggle();
                return;
            }
        }

        boolean shouldHold = mc.player != null && mc.currentScreen == null;

        if (shouldHold) {
            if (holding && heldKeyCode != 0 && heldKeyCode != keyCode) {
                releaseIfNotHeld(mc, heldKeyCode);
            }
            KeyBinding.setKeyBindState(keyCode, true);
            heldKeyCode = keyCode;
            holding = true;
        } else if (holding) {
            releaseIfNotHeld(mc, heldKeyCode != 0 ? heldKeyCode : keyCode);
            heldKeyCode = 0;
            holding = false;
        }
    }

    private static int keyFor(Minecraft mc, Direction dir) {
        switch (dir) {
            case Backwards: return mc.gameSettings.keyBindBack.getKeyCode();
            case Left: return mc.gameSettings.keyBindLeft.getKeyCode();
            case Right: return mc.gameSettings.keyBindRight.getKeyCode();
            default: return mc.gameSettings.keyBindForward.getKeyCode();
        }
    }

    private static boolean userPressingOther(Minecraft mc, int heldCode) {
        int[] codes = {
                mc.gameSettings.keyBindForward.getKeyCode(),
                mc.gameSettings.keyBindBack.getKeyCode(),
                mc.gameSettings.keyBindLeft.getKeyCode(),
                mc.gameSettings.keyBindRight.getKeyCode()
        };
        for (int code : codes) {
            if (code == heldCode) continue;
            KeyBinding kb = lookup(code);
            if (kb != null && kb.isKeyDown()) return true;
        }
        return false;
    }

    private static KeyBinding lookup(int code) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.gameSettings.keyBindForward.getKeyCode() == code) return mc.gameSettings.keyBindForward;
        if (mc.gameSettings.keyBindBack.getKeyCode() == code) return mc.gameSettings.keyBindBack;
        if (mc.gameSettings.keyBindLeft.getKeyCode() == code) return mc.gameSettings.keyBindLeft;
        if (mc.gameSettings.keyBindRight.getKeyCode() == code) return mc.gameSettings.keyBindRight;
        return null;
    }

    @Override
    public void onDisable() {
        super.onDisable();
        holding = false;
        heldKeyCode = 0;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc != null && mc.gameSettings != null) {
            releaseIfNotHeld(mc, keyFor(mc, Direction.Forwards));
            releaseIfNotHeld(mc, keyFor(mc, Direction.Backwards));
            releaseIfNotHeld(mc, keyFor(mc, Direction.Left));
            releaseIfNotHeld(mc, keyFor(mc, Direction.Right));
        }
    }

    private static void releaseIfNotHeld(Minecraft mc, int keyCode) {
        if (dev.dogehax.util.UseKeyManager.physicallyDown(keyCode)) return;
        KeyBinding.setKeyBindState(keyCode, false);
    }
}
