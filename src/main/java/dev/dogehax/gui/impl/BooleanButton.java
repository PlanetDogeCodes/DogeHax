package dev.dogehax.gui.impl;

import dev.dogehax.feature.impl.core.ClickGuiFeature;
import dev.dogehax.gui.api.Button;
import dev.dogehax.gui.api.Component;
import dev.dogehax.settings.impl.BooleanSetting;
import net.minecraft.client.Minecraft;

public class BooleanButton extends Component {

    private final BooleanSetting set;

    private final Button parent;
    private int offset;

    public BooleanButton(BooleanSetting set, Button parent, int offset) {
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

    private final CachedTrim label = new CachedTrim();

    @Override
    public void renderComponent() {
        int x = parent.parent.getX();
        int y = parent.parent.getY() + offset;
        int boxX = x + 1;

        if (set.getSettingValue()) {
            Rounded.rect(boxX, y + 1, boxX + parent.parent.getWidth() - 3 + 1, y + Height,
                    Rounded.ROW, ClickGuiFeature.enabledColor.getSettingValue());
        }
        int w = parent.parent.getWidth();
        String boolText = label.get(Minecraft.getMinecraft().fontRendererObj, set.getSettingName(), w - 7);
        Minecraft.getMinecraft().fontRendererObj.drawStringWithShadow(boolText, x + 4, y + 2, ClickGuiFeature.textColor.getSettingValue());
    }

    @Override
    public void updateComponent(int mouseX, int mouseY) {
        int x = parent.parent.getX();
        int y = parent.parent.getY() + offset;
        int w = parent.parent.getWidth();
        if (isHover(mouseX, mouseY, x, y, w)) {
            // w - 7 must match the trim in renderComponent
            dev.dogehax.gui.impl.HoverExpand.offer(this, x, y, w, w - 7, set.getSettingName(), null);
        }
    }

    @Override
    public void mouseClicked(int mouseX, int mouseY, int button) {
        if (parent.isOpen() && button == 0 && isHover(mouseX, mouseY, parent.parent.getX(), parent.parent.getY() + offset, parent.parent.getWidth())) {
            set.toggle();
        }
    }
}