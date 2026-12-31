package dev.dogehax.gui.impl;

import dev.dogehax.feature.impl.core.ClickGuiFeature;
import dev.dogehax.gui.api.Button;
import dev.dogehax.gui.api.Component;
import dev.dogehax.settings.Setting;
import dev.dogehax.gui.SearchFrame;
import net.lax1dude.eaglercraft.KeyboardConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;

public class TextFieldButton extends Component {

    private static TextFieldButton focused;

    private final Setting<String> set;
    private final Button parent;
    private int offset;

    public TextFieldButton(Setting<String> set, Button parent, int offset) {
        this.set = set;
        this.parent = parent;
        this.offset = offset;
    }

    public static void blur() {
        focused = null;
    }

    public static boolean handleKey(char typedChar, int keyCode) {
        if (focused == null) return false;
        if (!focused.parent.isOpen()) {
            focused = null;
            return false;
        }
        try {
            if (focused.parent.parent != null && !focused.parent.parent.isOpen()) {
                focused = null;
                return false;
            }
        } catch (Throwable ignored) {
        }
        String text = focused.set.getSettingValue();
        if (text == null) text = "";

        if (keyCode == KeyboardConstants.KEY_ESCAPE || keyCode == KeyboardConstants.KEY_RETURN
                || keyCode == KeyboardConstants.KEY_NUMPADENTER) {
            focused = null;
            return true;
        }
        if (keyCode == KeyboardConstants.KEY_BACK) {
            focused.set.setSettingValue(text.isEmpty() ? "" : text.substring(0, text.length() - 1));
            return true;
        }
        if (typedChar >= 32 && typedChar != 127) {
            if (text.length() < 256) {
                focused.set.setSettingValue(text + typedChar);
            }
            return true;
        }
        return true;
    }

    public static void blurUnlessHover(int mouseX, int mouseY) {
        if (focused == null) return;
        TextFieldButton f = focused;
        if (!isHover(mouseX, mouseY, f.parent.parent.getX(), f.parent.parent.getY() + f.offset,
                f.parent.parent.getWidth())) {
            focused = null;
        }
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
        int x = parent.parent.getX();
        int y = parent.parent.getY() + offset;
        int w = parent.parent.getWidth();

        if (focused == this) {
            Rounded.rect(x + 1, y + 1, x + w - 2, y + Height, Rounded.ROW,
                    ClickGuiFeature.backgroundColor.getSettingValue());
        }

        FontRenderer font = Minecraft.getMinecraft().fontRendererObj;
        String text = set.getSettingValue();
        if (text == null) text = "";

        if (focused == this) {
            String shown = dev.dogehax.gui.SearchFrame.tail(font, text, w - 9);
            boolean blink = (Minecraft.getSystemTime() / 500L) % 2 == 0;
            font.drawStringWithShadow(shown + (blink ? "_" : " "), x + 3, y + 2,
                    ClickGuiFeature.textColor.getSettingValue());
        } else {
            String label = set.getSettingName();
            String preview = text.trim();
            int space = w - 7 - font.getStringWidth(label) - 4;
            if (space > 8 && !preview.isEmpty()) {
                String pv = font.trimStringToWidth(preview, space);
                if (pv.length() < preview.length()) {
                    font.drawStringWithShadow(label, x + 3, y + 2, ClickGuiFeature.textColor.getSettingValue());
                    font.drawStringWithShadow(pv, x + 3 + font.getStringWidth(label) + 4, y + 2,
                            ClickGuiFeature.secondTextColor.getSettingValue());
                    return;
                }
                font.drawStringWithShadow(label, x + 3, y + 2, ClickGuiFeature.textColor.getSettingValue());
                font.drawStringWithShadow(pv, x + 3 + font.getStringWidth(label) + 4, y + 2,
                        ClickGuiFeature.secondTextColor.getSettingValue());
            } else {
                font.drawStringWithShadow(label, x + 3, y + 2, ClickGuiFeature.textColor.getSettingValue());
            }
        }
    }

    @Override
    public void updateComponent(int mouseX, int mouseY) {
        if (focused == this) return;
        int x = parent.parent.getX();
        int y = parent.parent.getY() + offset;
        int w = parent.parent.getWidth();
        if (isHover(mouseX, mouseY, x, y, w)) {
            // label and preview share w - 7 in renderComponent
            String text = set.getSettingValue();
            dev.dogehax.gui.impl.HoverExpand.offer(this, x, y, w, w - 7,
                    set.getSettingName(), text == null ? "" : text.trim());
        }
    }

    @Override
    public void mouseClicked(int mouseX, int mouseY, int button) {
        if (parent.isOpen() && button == 0
                && isHover(mouseX, mouseY, parent.parent.getX(), parent.parent.getY() + offset, parent.parent.getWidth())) {
            // cancel inside the hover check: the same click also arms the bind row, an unconditional cancel would undo it
            BindButton.cancelWaiting();
            SearchFrame.Field.blur();
            focused = this;
        }
    }
}
