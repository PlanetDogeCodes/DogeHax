package dev.dogehax.gui.impl;

import dev.dogehax.feature.impl.core.ClickGuiFeature;
import dev.dogehax.gui.api.Button;
import dev.dogehax.gui.api.Component;
import dev.dogehax.settings.impl.CycleSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.util.text.TextFormatting;

public class CycleButton extends Component {

    private final CycleSetting set;
    private final Button parent;
    private int offset;
    private String rendered;
    private String renderedText;

    public CycleButton(CycleSetting set, Button parent, int offset) {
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
        String value = displayValue();
        if (rendered == null || !rendered.equals(value)) {
            rendered = value;
            renderedText = Minecraft.getMinecraft().fontRendererObj.trimStringToWidth(
                    set.getSettingName() + " " + TextFormatting.GRAY + value,
                    parent.parent.getWidth() - 7);
        }
        Minecraft.getMinecraft().fontRendererObj.drawStringWithShadow(renderedText, x + 4, y + 2,
                ClickGuiFeature.textColor.getSettingValue());
    }

    private String displayValue() {
        String v = set.getSettingValue();
        return v == null || v.isEmpty() ? "none" : v;
    }

    @Override
    public void updateComponent(int mouseX, int mouseY) {
        int x = parent.parent.getX();
        int y = parent.parent.getY() + offset;
        int w = parent.parent.getWidth();
        if (isHover(mouseX, mouseY, x, y, w)) {
            HoverExpand.offer(this, x, y, w, w - 7, set.getSettingName(), displayValue());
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
