package dev.dogehax.gui;

import dev.dogehax.Category;
import dev.dogehax.DogeHax;
import dev.dogehax.feature.Feature;
import dev.dogehax.feature.impl.core.ClickGuiFeature;
import dev.dogehax.gui.api.Button;
import dev.dogehax.gui.api.Component;
import dev.dogehax.gui.impl.BindButton;
import dev.dogehax.gui.impl.ColorButton;
import dev.dogehax.gui.impl.Rounded;
import net.lax1dude.eaglercraft.Mouse;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.Locale;

public class Frame {
    private String titleCache = "";
    private String titleText = "";
    private int titleWidth = -1;
    private int titleGen = -1;

    public final Category category;
    private final ArrayList<Component> components = new ArrayList<>();
    private final ArrayList<Feature> allFeatures;
    private String activeFilter = "";
    private boolean filterHidden = false;
    private boolean userMoved = false;

    public ColorButton openColor;
    public int colorClipboard;
    public boolean hasColorClipboard;

    private int x = 2, y = 2;
    private final int width = 80;
    private final int height = Component.Height;

    private boolean open = true;
    private boolean dragging;

    public int dragX, dragY;

    private float anim = 1f;
    private long last = Minecraft.getSystemTime();

    public Frame(Category category) {
        this.category = category;

        ArrayList<Feature> features = new ArrayList<>(DogeHax.featureManager.getFeaturesByCategory(category));
        features.removeIf(f -> !f.visible());
        features.sort((a, b) -> {
            int pd = Integer.compare(b.sortPriority(), a.sortPriority());
            return pd != 0 ? pd : a.getFeatureName().compareToIgnoreCase(b.getFeatureName());
        });

        allFeatures = features;
        buildButtons(features);
    }

    public boolean applyFilter(String query) {
        String q = query == null ? "" : query;
        if (q.equals(activeFilter)) {
            return !filterHidden;
        }
        activeFilter = q;
        String needle = q.trim().toLowerCase(Locale.ROOT);

        ArrayList<Feature> shown = new ArrayList<>();
        if (needle.isEmpty()) {
            shown.addAll(allFeatures);
        } else {
            for (Feature f : allFeatures) {
                if (matches(f, needle)) shown.add(f);
            }
        }

        // buildButtons replaces every row object, so a pending bind capture must go first
        BindButton.cancelWaiting();
        buildButtons(shown);
        refresh();
        filterHidden = shown.isEmpty();
        return !filterHidden;
    }

    private static boolean matches(Feature f, String needle) {
        String name = f.getFeatureName().toLowerCase(Locale.ROOT);
        if (name.startsWith(needle)) return true;
        if (name.contains(needle)) return true;
        return f.description != null && f.description.toLowerCase(Locale.ROOT).contains(needle);
    }

    void buildButtons(ArrayList<Feature> features) {
        dev.dogehax.settings.impl.ColorSetting openSetting = null;
        if (openColor != null) openSetting = openColor.setting();
        components.clear();
        openColor = null;
        int off = height;
        for (Feature f : features) {
            Button b = new Button(f, this, off);
            if (openSetting != null && openColor == null) {
                for (Component c : b.getSubcomponents()) {
                    if (c instanceof ColorButton
                            && ((ColorButton) c).setting() == openSetting) {
                        openColor = (ColorButton) c;
                        break;
                    }
                }
            }
            components.add(b);
            off += b.getHeight();
        }
    }

    private float eased() {
        return anim * anim * (3f - 2f * anim);
    }

    private int getContentHeight() {
        int total = 0;

        for (Component comp : components) {
            total += comp.getHeight();
        }

        return total;
    }

    public int getTotalHeight() {
        return height + Math.round(getContentHeight() * eased());
    }

    public void renderFrame() {
        int total = getTotalHeight();

        if (anim > 0f) {
            Rounded.bottomRect(x - 1, y + height, x + width + 1, y + total + 1,
                    Rounded.PANEL, ClickGuiFeature.backgroundColor.getSettingValue());
        }

        if (anim > 0f) {
            Rounded.topRect(x - 1, y, x + width + 1, y + height,
                    Rounded.PANEL, dev.dogehax.feature.impl.misc.ColorConfigFeature.headerColor.getSettingValue());
        } else {
            Rounded.rect(x - 1, y, x + width + 1, y + height,
                    Rounded.PANEL, dev.dogehax.feature.impl.misc.ColorConfigFeature.headerColor.getSettingValue());
        }
        String title = title();
        if (title != titleCache || width != titleWidth
                        || titleGen != net.minecraft.client.gui.FontRenderer.dogehaxFontGeneration) {
            // trimmed once per title and width instead of every frame; a cut title ends in a dot
            titleCache = title;
            titleWidth = width;
            titleGen = net.minecraft.client.gui.FontRenderer.dogehaxFontGeneration;
            String t = Minecraft.getMinecraft().fontRendererObj.trimStringToWidth(title, width - 5);
            if (t.length() < title.length()) t = t.substring(0, Math.max(0, t.length() - 1)) + ".";
            titleText = t;
        }
        String drawn = titleText;
        Minecraft.getMinecraft().fontRendererObj.drawStringWithShadow(drawn, x + 2,
                y + (float) (height - 8) / 2 + 1, ClickGuiFeature.textColor.getSettingValue());

        int visibleHeight = total - height;

        if (visibleHeight > 0) {
            Component.pushClip(x, y + height, width, visibleHeight);
            try {
                for (Component comp : components) {
                    comp.renderComponent();
                }
            } finally {
                Component.popClip();
            }
        }
    }

    public String title() {
        return category.name();
    }

    public void refresh() {
        int off = height;

        for (Component comp : components) {
            comp.setOff(off);
            off += comp.getHeight();
        }
    }

    public void updatePosition(int mouseX, int mouseY) {
        long now = Minecraft.getSystemTime();
        float dt = Math.min(now - last, 100L);
        last = now;

        float oldAnim = anim;
        float target = open ? 1f : 0f;
        float step = dt / 200f;

        if (anim < target) {
            anim = Math.min(target, anim + step);
        } else if (anim > target) {
            anim = Math.max(target, anim - step);
        }

        if (oldAnim != anim) {
            refresh();
        }

        if (dragging && !Mouse.isButtonDown(0)) {
            dragging = false;
        }

        if (dragging) {
            x = mouseX - dragX;
            y = mouseY - dragY;
            clampDragged();
            userMoved = true;
        }

        // width - 5 must match the trim in renderComponent
        if (isWithinHeader(mouseX, mouseY)) {
            dev.dogehax.gui.impl.HoverExpand.offer(this, x, y, width, width - 5, title(), null);
        }
    }

    // keeps a 12px grab handle on screen; nothing above y = 0 can be scrolled to
    void clampDragged() {
        try {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc == null) return;
            // scr.width, not displayWidth: the game guiScale would skew it
            net.minecraft.client.gui.GuiScreen scr = mc.currentScreen;
            int w = scr != null ? scr.width : mc.displayWidth;
            float sc = dev.dogehax.gui.api.Component.uiScale;
            if (!(sc > 0f) || Float.isNaN(sc)) sc = 1f;
            int designW = (int) Math.ceil(w / sc);
            if (x < 12 - width) x = 12 - width;
            if (x > designW - 12) x = designW - 12;
            if (y < 0) y = 0;
        } catch (Throwable ignored) {
        }
    }

    public boolean isWithinHeader(int mx, int my) {
        return mx >= x && mx <= x + width
                && my >= y && my < y + height;
    }

    public ArrayList<Component> getComponents() {
        return components;
    }

    public int getX() {
        return x;
    }

    public int getY() {
        return y;
    }

    public int getWidth() {
        return width;
    }

    public void setX(int x) {
        this.x = x;
    }

    public void setY(int y) {
        this.y = y;
    }

    public boolean isOpen() {
        return open;
    }

    public boolean isDragging() {
        return dragging;
    }

    public void setOpen(boolean open) {
        this.open = open;
    }

    public void setDrag(boolean drag) {
        this.dragging = drag;
    }

    public boolean isUserMoved() {
        return userMoved;
    }
}
