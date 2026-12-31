package dev.dogehax.gui.impl;

import dev.dogehax.feature.impl.core.ClickGuiFeature;
import dev.dogehax.gui.api.Button;
import dev.dogehax.gui.api.Component;
import dev.dogehax.settings.impl.ActionSetting;
import net.minecraft.client.Minecraft;

public class ActionButton extends Component {

    private final ActionSetting set;
    private final Button parent;
    private int offset;

    public ActionButton(ActionSetting set, Button parent, int offset) {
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

    private final CachedTrim trimmedLabel = new CachedTrim();
    private final CachedTrim trimmedHint = new CachedTrim();

    @Override
    public void renderComponent() {
        int x = parent.parent.getX();
        int y = parent.parent.getY() + offset;
        int w = parent.parent.getWidth();

        Rounded.rect(x, y + 1, x + w, y + Height, Rounded.ROW,
                ClickGuiFeature.backgroundColor.getSettingValue());

        String drawn = trimmedLabel.get(Minecraft.getMinecraft().fontRendererObj, set.getSettingName(), w - 7);
        Minecraft.getMinecraft().fontRendererObj.drawStringWithShadow(drawn, x + 4, y + 2,
                ClickGuiFeature.textColor.getSettingValue());

        String hint = set.getValueHint();
        if (hint != null && !hint.isEmpty()) {
            int room = w - 8 - Minecraft.getMinecraft().fontRendererObj.getStringWidth(drawn);
            String hv = trimmedHint.get(Minecraft.getMinecraft().fontRendererObj, hint, Math.max(0, room - 2));
            if (!hv.isEmpty()) {
                Minecraft.getMinecraft().fontRendererObj.drawStringWithShadow(hv,
                        x + w - 3 - Minecraft.getMinecraft().fontRendererObj.getStringWidth(hv),
                        y + 2, ClickGuiFeature.secondTextColor.getSettingValue());
            }
        }
    }

    @Override
    public void updateComponent(int mouseX, int mouseY) {
        int x = parent.parent.getX();
        int y = parent.parent.getY() + offset;
        int w = parent.parent.getWidth();
        if (isHover(mouseX, mouseY, x, y, w)) {
            dev.dogehax.gui.impl.HoverExpand.offer(this, x, y, w, w - 7,
                    set.getSettingName(), set.getValueHint());
        }
    }

    @Override
    public void mouseClicked(int mouseX, int mouseY, int button) {
        if (button == 0 && isHover(mouseX, mouseY, parent.parent.getX(),
                parent.parent.getY() + offset, parent.parent.getWidth())) {
            set.run();
        }
    }
}
