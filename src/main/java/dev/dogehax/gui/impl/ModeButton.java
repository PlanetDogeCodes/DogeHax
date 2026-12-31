package dev.dogehax.gui.impl;

import dev.dogehax.feature.impl.core.ClickGuiFeature;
import dev.dogehax.gui.api.Button;
import dev.dogehax.gui.api.Component;
import dev.dogehax.settings.impl.ModeSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.util.text.TextFormatting;

public class ModeButton extends Component {

    private final ModeSetting<?> set;
    private final Button parent;
    private int offset;
    private transient Object rendered;
    private transient String renderedText;

    public ModeButton(ModeSetting<?> set, Button parent, int offset) {
        this.set = set;
        this.parent = parent;
        this.offset = offset;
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
        int boxX = x + 1;
        int right = boxX + parent.parent.getWidth() - 3;

        Rounded.rect(boxX, y + 1, right + 1, y + Height, Rounded.ROW,
                ClickGuiFeature.enabledColor.getSettingValue());
        Object current = set.getSettingValue();
        if (rendered == null || !rendered.equals(current)) {
            rendered = current;
            renderedText = Minecraft.getMinecraft().fontRendererObj.trimStringToWidth(
                    set.getSettingName() + " " + TextFormatting.GRAY + current,
                    parent.parent.getWidth() - 7);
        }
        Minecraft.getMinecraft().fontRendererObj.drawStringWithShadow(renderedText, x + 4, y + 2, ClickGuiFeature.textColor.getSettingValue());
    }

    private static int x(int x) {
        return x;
    }

    @Override
    public void updateComponent(int mouseX, int mouseY) {
        int x = parent.parent.getX();
        int y = parent.parent.getY() + offset;
        int w = parent.parent.getWidth();
        if (isHover(mouseX, mouseY, x, y, w)) {
            // w - 7 must match the trim in renderComponent
            dev.dogehax.gui.impl.HoverExpand.offer(this, x, y, w, w - 7,
                    set.getSettingName(), String.valueOf(set.getSettingValue()));
        }
    }

    @Override
    public void mouseClicked(int mouseX, int mouseY, int button) {
        if (!parent.isOpen()) return;
        if (!isHover(mouseX, mouseY, parent.parent.getX(), parent.parent.getY() + offset, parent.parent.getWidth())) return;
        if (button == 0) {
            set.next();
        } else if (button == 1) {
            set.previous();
        }
    }
}