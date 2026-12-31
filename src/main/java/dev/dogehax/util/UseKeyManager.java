package dev.dogehax.util;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import net.lax1dude.eaglercraft.Keyboard;
import net.lax1dude.eaglercraft.Mouse;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;

public final class UseKeyManager {

    private static final Map<Integer, Boolean> wanted = new HashMap<>();
    private static final Set<Integer> known = new HashSet<>();

    private UseKeyManager() {}

    public static void beginTick() {
        wanted.clear();
    }

    public static void hold(int keyCode) {
        if (keyCode == 0) return;
        wanted.put(keyCode, Boolean.TRUE);
        known.add(keyCode);
    }

    public static void endTick() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.gameSettings == null) {
            wanted.clear();
            known.clear();
            return;
        }
        java.util.Iterator<Integer> it = known.iterator();
        while (it.hasNext()) {
            int code = it.next();
            boolean press = wanted.containsKey(code) || physicallyDown(code);
            KeyBinding.setKeyBindState(code, press);
            if (!press) {
                it.remove();
            }
        }
        wanted.clear();
    }

    public static boolean physicallyDown(int keyCode) {
        try {
            if (keyCode >= 1 && keyCode < 256) {
                return Keyboard.isKeyDown(keyCode);
            }
            if (keyCode < 0) { // Eaglercraft mouse binds are (button - 100)
                int button = keyCode + 100;
                return button >= 0 && button <= 7 && Mouse.isButtonDown(button);
            }
        } catch (Throwable ignored) {
        }
        return false;
    }
}
