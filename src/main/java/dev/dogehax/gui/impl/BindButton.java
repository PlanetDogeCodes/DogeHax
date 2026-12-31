package dev.dogehax.gui.impl;

import dev.dogehax.feature.impl.core.ClickGuiFeature;
import dev.dogehax.gui.api.Button;
import dev.dogehax.gui.api.Component;
import dev.dogehax.settings.impl.BindSetting;
import net.lax1dude.eaglercraft.Keyboard;
import net.lax1dude.eaglercraft.KeyboardConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.util.text.TextFormatting;

public class BindButton extends Component {

    private static BindButton waitingForKey;
    private String bindCache;
    private int bindCacheWidth = -1;
    private int bindCacheKey = Integer.MIN_VALUE;
    private boolean bindCacheWaiting;
    private int bindCacheGen = -1;

    private final BindSetting set;
    private final Button parent;
    private int offset;

    public BindButton(BindSetting set, Button parent, int offset) {
        this.set = set;
        this.parent = parent;
        this.offset = offset;
    }

    public static boolean handleKey(int keyCode) {
        if (waitingForKey == null) return false;
        if (!waitingForKey.parent.isOpen() || !waitingForKey.parent.parent.isOpen()) {
            waitingForKey = null;
            return false;
        }
        if (keyCode == KeyboardConstants.KEY_ESCAPE) {
            waitingForKey = null;
            return true;
        }
        if (keyCode == KeyboardConstants.KEY_DELETE || keyCode == KeyboardConstants.KEY_BACK) {
            // the gui's own key is never cleared: that would lock the gui away
            if (waitingForKey.set == guiKeyBinding()) {
                waitingForKey = null;
                return true;
            }
            waitingForKey.set.setKeyCode(KeyboardConstants.KEY_NONE);
            waitingForKey = null;
            return true;
        }
        waitingForKey.set.setKeyCode(keyCode);
        waitingForKey = null;
        return true;
    }

    public static void cancelWaiting() {
        waitingForKey = null;
    }

    @Override
    public void setOff(int newOff) {
        offset = newOff;
    }

    @Override
    public int getHeight() {
        return Height;
    }

    @Override
    public void renderComponent() {
        String keyName;

        if (waitingForKey == this) {
            keyName = "Waiting";
        } else if (set.isUnbound()) {
            keyName = "NONE";
        } else {
            keyName = Keyboard.getKeyName(set.getKeyCode());
        }

        int x = parent.parent.getX();
        int y = parent.parent.getY() + offset;
        int boxX = x + 1;

        if (waitingForKey == this) {
            Rounded.rect(boxX, y + 1, boxX + parent.parent.getWidth() - 3 + 1, y + Height,
                    Rounded.ROW, ClickGuiFeature.enabledColor.getSettingValue());
        }

        int w = parent.parent.getWidth();
        boolean waiting = waitingForKey == this;
        int gen = net.minecraft.client.gui.FontRenderer.dogehaxFontGeneration;
        if (bindCache == null || bindCacheWidth != w || bindCacheWaiting != waiting
                        || bindCacheKey != set.getKeyCode() || bindCacheGen != gen) {
            bindCacheWidth = w;
            bindCacheWaiting = waiting;
            bindCacheKey = set.getKeyCode();
            bindCacheGen = gen;
            bindCache = Minecraft.getMinecraft().fontRendererObj.trimStringToWidth(
                    set.getSettingName() + " " + TextFormatting.GRAY + keyName, w - 7);
        }
        String bindText = bindCache;
        Minecraft.getMinecraft().fontRendererObj.drawStringWithShadow(bindText, parent.parent.getX() + 4, parent.parent.getY() + offset + 2, ClickGuiFeature.textColor.getSettingValue());
    }

    @Override
    public void updateComponent(int mouseX, int mouseY) {
        int x = parent.parent.getX();
        int y = parent.parent.getY() + offset;
        int w = parent.parent.getWidth();
        if (isHover(mouseX, mouseY, x, y, w)) {
            String keyName;
            if (waitingForKey == this) {
                keyName = "Waiting";
            } else if (set.isUnbound()) {
                keyName = "NONE";
            } else {
                keyName = Keyboard.getKeyName(set.getKeyCode());
            }
            dev.dogehax.gui.impl.HoverExpand.offer(this, x, y, w, w - 7, set.getSettingName(), keyName);
        }
    }

    private static BindSetting guiKeyBinding() {
        try {
            dev.dogehax.feature.impl.core.ClickGuiFeature gui =
                    dev.dogehax.DogeHax.featureManager == null ? null
                            : dev.dogehax.DogeHax.featureManager.getFeature(
                                    dev.dogehax.feature.impl.core.ClickGuiFeature.class);
            return gui == null ? null : gui.bind;
        } catch (Throwable t) {
            return null;
        }
    }

    @Override
    public void mouseClicked(int mouseX, int mouseY, int button) {
        if (parent.isOpen() && isHover(mouseX, mouseY, parent.parent.getX(), parent.parent.getY() + offset, parent.parent.getWidth())) {
            if (button == 0) {
                waitingForKey = this;
            } else if (button == 1) {
                cancelWaiting();
                if (set != guiKeyBinding()) {
                    set.setKeyCode(KeyboardConstants.KEY_NONE);
                }
            }
        }
    }
}