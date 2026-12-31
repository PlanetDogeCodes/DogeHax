package dev.dogehax.gui.api;

import dev.dogehax.feature.Feature;
import dev.dogehax.feature.impl.core.ClickGuiFeature;
import dev.dogehax.gui.DescriptionFrame;
import dev.dogehax.gui.Frame;
import dev.dogehax.gui.impl.*;
import dev.dogehax.settings.Setting;
import dev.dogehax.settings.impl.*;
import net.minecraft.client.Minecraft;

import javax.annotation.Nullable;
import java.util.ArrayList;

public class Button extends Component {

    public final Feature feature;
    public final Frame parent;
    public int offset;
    private float anim;
    private long last;
    private String trimmed;
    private boolean hovered;
    private final ArrayList<Component> subcomponents = new ArrayList<>();

    public java.util.ArrayList<Component> getSubcomponents() {
        return subcomponents;
    }

    public Button(Feature feature, Frame parent, int offset) {
        this.feature = feature;
        this.parent = parent;
        this.offset = offset;
        this.anim = feature.opened ? 1f : 0f;
        this.last = Minecraft.getSystemTime();

        int opY = offset + Height;
        for (Setting<?> s : feature.settings) {
            Component c = getC(s, opY);

            if (c != null) {
                subcomponents.add(c);
                opY += c.getHeight();
            }
        }
    }

    @Nullable
    private Component getC(Setting<?> s, int opY) {
        Component c = null;

        if (s instanceof BooleanSetting bs) c = new BooleanButton(bs, this, opY);
        else if (s instanceof ModeSetting<?> ms) c = new ModeButton(ms, this, opY);
        else if (s instanceof BindSetting bind) c = new BindButton(bind, this, opY);
        else if (s instanceof DoubleSetting ns) c = new DoubleButton(ns, this, opY);
        else if (s instanceof ColorSetting cs) c = new ColorButton(cs, this, opY);
        else if (s instanceof BlockListSetting bl) c = new TextFieldButton(bl, this, opY);
        else if (s instanceof dev.dogehax.settings.impl.EntityListSetting els) c = new TextFieldButton(els, this, opY);
        else if (s instanceof dev.dogehax.settings.impl.EntityFilterSetting efs) c = new TextFieldButton(efs, this, opY);
        else if (s instanceof dev.dogehax.settings.impl.ItemFilterSetting ifs) c = new TextFieldButton(ifs, this, opY);
        else if (s instanceof dev.dogehax.settings.impl.BlockFilterSetting bfs) c = new TextFieldButton(bfs, this, opY);
        else if (s instanceof dev.dogehax.settings.impl.TextSetting ts) c = new TextFieldButton(ts, this, opY);
        else if (s instanceof dev.dogehax.settings.impl.CycleSetting cs2) c = new dev.dogehax.gui.impl.CycleButton(cs2, this, opY);
        else if (s instanceof dev.dogehax.settings.impl.ActionSetting as) c = new dev.dogehax.gui.impl.ActionButton(as, this, opY);
        return c;
    }

    public boolean isOpen() {
        return feature.opened;
    }

    private float eased() {
        return anim * anim * (3f - 2f * anim);
    }

    private int childrenHeight() {
        int h = 0;
        for (Component comp : subcomponents) h += comp.getHeight();
        return h;
    }

    @Override
    public void setOff(int newOff) {
        offset = newOff;
        int opY = offset + Height;
        for (Component comp : subcomponents) {
            comp.setOff(opY);
            opY += comp.getHeight();
        }
    }

    @Override
    public int getHeight() {
        if (anim <= 0f) return Height;
        return Height + Math.round(childrenHeight() * eased());
    }

    @Override
    public void renderComponent() {
        int x = parent.getX();
        int y = parent.getY() + offset;
        int w = parent.getWidth();

        if (feature.isEnabled()) {
            Rounded.rect(x, y + 1, x + w, y + Height, Rounded.ROW,
                    ClickGuiFeature.enabledColor.getSettingValue());
        }

        if (hovered) {
            Rounded.rect(x, y + 1, x + w, y + Height, Rounded.ROW,
                    dev.dogehax.feature.impl.misc.ColorConfigFeature.hoverColor.getSettingValue());
        }

        if (trimmed == null) {
            String name = feature.getFeatureName();
            String drawn = Minecraft.getMinecraft().fontRendererObj.trimStringToWidth(name, w - 6);
            if (drawn.length() < name.length()) {
                drawn = drawn.substring(0, Math.max(0, drawn.length() - 1)) + ".";
            }
            trimmed = drawn;
        }
        String drawn = trimmed;

        float startX = x + 3;
        float endX = x + (w - Minecraft.getMinecraft().fontRendererObj.getStringWidth(drawn)) / 2f;
        float textX = startX + (endX - startX) * eased();

        Minecraft.getMinecraft().fontRendererObj.drawStringWithShadow(drawn, textX, y + 2, feature.isEnabled() ? ClickGuiFeature.textColor.getSettingValue() : dev.dogehax.feature.impl.misc.ColorConfigFeature.disabledColor.getSettingValue());

        if (anim > 0f && !subcomponents.isEmpty()) {
            pushClip(x, y + Height, w, getHeight() - Height);
            try {
                for (Component comp : subcomponents) comp.renderComponent();
            } finally {
                popClip();
            }
        }
    }

    @Override
    public void updateComponent(int mouseX, int mouseY) {
        long now = Minecraft.getSystemTime();
        float dt = Math.min(now - last, 100L);
        last = now;

        int oldHeight = getHeight();
        float target = isOpen() ? 1f : 0f;
        float step = dt / 150f;

        if (anim < target) {
            anim = Math.min(target, anim + step);
        } else if (anim > target) {
            anim = Math.max(target, anim - step);
        }

        if (oldHeight != getHeight()) {
            parent.refresh();
        }

        if (anim > 0f) {
            for (Component comp : subcomponents) {
                comp.updateComponent(mouseX, mouseY);
            }
        }

        if (isHover(mouseX, mouseY, parent.getX(), parent.getY() + offset, parent.getWidth())) {
            hovered = true;
            DescriptionFrame.hovered = feature;
            // w - 6 must match the trim in renderComponent
            HoverExpand.offer(this, parent.getX(), parent.getY() + offset,
                    parent.getWidth(), parent.getWidth() - 6, feature.getFeatureName(), null);
        } else if (anim > 0.5f
                && mouseX >= parent.getX() && mouseX <= parent.getX() + parent.getWidth()
                && mouseY >= parent.getY() + offset + Height
                && mouseY < parent.getY() + offset + getHeight()) {
            DescriptionFrame.hovered = feature;
        } else {
            hovered = false;
        }
    }


    @Override
    public void mouseClicked(int mouseX, int mouseY, int button) {
        if (isHover(mouseX, mouseY, parent.getX(), parent.getY() + offset, parent.getWidth())) {
            if (button == 0) {
                if (!feature.alwaysOn()) {
                    feature.toggle();
                }
            } else if (button == 1 && !subcomponents.isEmpty()) {
                feature.opened = !feature.opened;
                parent.refresh();
            }
            return;
        }

        if (isOpen()) {
            for (Component comp : subcomponents) comp.mouseClicked(mouseX, mouseY, button);
        }
    }

    @Override
    public void mouseDragged(int mouseX, int mouseY, int button) {
        if (isOpen()) {
            for (Component comp : subcomponents) comp.mouseDragged(mouseX, mouseY, button);
        }
    }

    @Override
    public void mouseReleased(int mouseX, int mouseY, int mouseButton) {
        for (Component comp : subcomponents) comp.mouseReleased(mouseX, mouseY, mouseButton);
    }

    @Override
    public void keyTyped(char typedChar, int key) {
        for (Component comp : subcomponents) comp.keyTyped(typedChar, key);
    }
}