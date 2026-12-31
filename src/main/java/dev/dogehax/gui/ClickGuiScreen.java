package dev.dogehax.gui;

import dev.dogehax.Category;
import dev.dogehax.DogeHax;
import dev.dogehax.feature.impl.core.ClickGuiFeature;
import dev.dogehax.gui.api.Component;
import dev.dogehax.gui.impl.BindButton;
import dev.dogehax.gui.impl.HoverExpand;
import dev.dogehax.gui.impl.TextFieldButton;
import net.lax1dude.eaglercraft.KeyboardConstants;
import net.lax1dude.eaglercraft.Mouse;
import net.lax1dude.eaglercraft.opengl.GlStateManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;

import java.io.IOException;
import java.util.ArrayList;

public class ClickGuiScreen extends GuiScreen {
    private DescriptionFrame descriptionFrame;
    private final SearchFrame searchFrame;
    private final ArrayList<Frame> allCategoryFrames = new ArrayList<>();
    private final ArrayList<Frame> frames = new ArrayList<>();
    private String appliedQuery = null;
    public static int scrollOffset = 0;

    private int[] laidOutHeights = null;

    private float uiScale = 1f;

    private static final int DESC_W = 96;
    private static final int DESC_GAP = 4;
    private static final int MARGIN = 2;
    private static final int GAP = 2;
    private static final float MIN_UI_SCALE = 0.62f;

    public ClickGuiScreen() {
        searchFrame = new SearchFrame();
        for (Category category : Category.values()) {
            if (category == Category.Search) continue;
            Frame frame = new Frame(category);
            if (!frame.getComponents().isEmpty()) {
                allCategoryFrames.add(frame);
            }
        }
        applySearchFilter();
        scrollOffset = 0;
    }

    private void applySearchFilter() {
        String q = searchFrame.query();
        if (q.equals(appliedQuery)) return;
        appliedQuery = q;

        frames.clear();
        frames.add(searchFrame);
        for (Frame frame : allCategoryFrames) {
            if (frame.applyFilter(q)) {
                frames.add(frame);
            } else if (frame.isDragging()) {
                frame.setDrag(false);
            }
        }
        laidOutHeights = null;
    }

    @Override
    public void initGui() {
        super.initGui();
        laidOutHeights = null;
        if (descriptionFrame == null) {
            descriptionFrame = new DescriptionFrame(2, 2, DESC_W);
        }
        relayout();
    }

    private int designX(int mouseX) {
        return Math.round(mouseX / uiScale);
    }

    private int designY(int mouseY) {
        return Math.round(mouseY / uiScale - scrollOffset);
    }

    private void relayout() {
        int rowWidth = 2 * MARGIN + DESC_GAP + DESC_W;
        for (Frame frame : frames) {
            rowWidth += frame.getWidth() + GAP;
        }
        rowWidth -= GAP;

        boolean oneRow;
        if (rowWidth <= this.width) {
            uiScale = 1f;
            oneRow = true;
        } else {
            float s = (float) this.width / rowWidth;
            if (s >= MIN_UI_SCALE) {
                uiScale = s;
                oneRow = true;
            } else {
                uiScale = 1f;
                oneRow = false;
            }
        }
        Component.uiScale = uiScale;

        if (oneRow) {
            int x = MARGIN;
            int y = MARGIN;
            for (Frame frame : frames) {
                if (!frame.isUserMoved()) {
                    frame.setX(x);
                    frame.setY(y);
                }
                x += frame.getWidth() + GAP;
            }
            int descX = x - GAP + DESC_GAP;
            descriptionFrame.reposition(descX, y);
        } else {
            int x = MARGIN, y = MARGIN;
            int rowMaxBottom = MARGIN + 16;
            int globalMaxRight = MARGIN, globalMaxBottom = MARGIN + 16;
            for (Frame frame : frames) {
                if (x + frame.getWidth() > this.width - MARGIN) {
                    x = MARGIN;
                    y = rowMaxBottom + 4;
                    rowMaxBottom = y + 16;
                }
                if (!frame.isUserMoved()) {
                    frame.setX(x);
                    frame.setY(y);
                }
                x += frame.getWidth() + GAP;
                int right = x - GAP;
                if (right > globalMaxRight) globalMaxRight = right;
                int bottom = frame.getY() + frame.getTotalHeight();
                if (bottom > rowMaxBottom) rowMaxBottom = bottom;
                if (bottom > globalMaxBottom) globalMaxBottom = bottom;
            }

            int descX = globalMaxRight + DESC_GAP;
            int descY = MARGIN;
            if (descX + DESC_W > this.width - MARGIN) {
                descX = MARGIN;
                descY = globalMaxBottom + 4;
            }
            descriptionFrame.reposition(descX, descY);
        }

        laidOutHeights = new int[frames.size()];
        for (int i = 0; i < frames.size(); i++) {
            laidOutHeights[i] = frames.get(i).getTotalHeight();
        }

        clampScroll();
    }

    private void clampScroll() {
        int maxContent = 0;
        for (Frame frame : frames) {
            int bottom = frame.getY() + frame.getTotalHeight();
            if (bottom > maxContent) maxContent = bottom;
        }
        if (descriptionFrame != null && descriptionFrame.bottom() > maxContent) {
            maxContent = descriptionFrame.bottom();
        }
        int designHeight = (int) (this.height / uiScale);
        int limit = Math.max(0, maxContent - designHeight + 4);
        scrollOffset = Math.max(-limit, Math.min(0, scrollOffset));
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int clickedMouseButton, long timeSinceLastClick) {
        int mx = designX(mouseX);
        int my = designY(mouseY);

        for (Frame frame : frames) {
            if (!frame.isOpen()) continue;
            for (Component comp : frame.getComponents()) {
                comp.mouseDragged(mx, my, clickedMouseButton);
            }
        }

        super.mouseClickMove(mouseX, mouseY, clickedMouseButton, timeSinceLastClick);
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();

        int wheel = Mouse.getEventDWheel();

        if (wheel != 0) {
            int step = (int) Math.round(
                    dev.dogehax.feature.impl.misc.ColorConfigFeature.scrollSpeed.getSettingValue());
            if (step < 1) step = 1;
            scrollOffset += wheel > 0 ? step : -step;
            clampScroll();
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        applySearchFilter();
        dev.dogehax.config.ConfigManager.pollImport();
        HoverExpand.beginFrame();
        HoverExpand.setBounds(
                (int) Math.ceil(this.width / uiScale),
                (int) Math.ceil(this.height / uiScale));

        boolean heightsChanged = laidOutHeights == null || laidOutHeights.length != frames.size();
        if (!heightsChanged) {
            for (int i = 0; i < frames.size(); i++) {
                if (frames.get(i).getTotalHeight() != laidOutHeights[i]) {
                    heightsChanged = true;
                    break;
                }
            }
        }
        boolean anyDrag = false;
        for (Frame frame : frames) {
            if (frame.isDragging()) anyDrag = true;
        }
        if (heightsChanged && !anyDrag) {
            relayout();
        }

        int mx = designX(mouseX);
        int my = designY(mouseY);
        DescriptionFrame.hovered = null;

        GlStateManager.pushMatrix();
        GlStateManager.scale(uiScale, uiScale, 1f);
        GlStateManager.translate(0, scrollOffset, 0);

        try {
            for (Frame frame : frames) {
                frame.updatePosition(mx, my);
                if (frame.isOpen()) {
                    for (Component comp : frame.getComponents()) {
                        comp.updateComponent(mx, my);
                    }
                }
                frame.renderFrame();
            }

            if (descriptionFrame != null) {
                descriptionFrame.render(mx, my);
            }

            HoverExpand.renderOverlay();
        } finally {
            GlStateManager.popMatrix();
        }

        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        int mx = designX(mouseX);
        int my = designY(mouseY);

        if (descriptionFrame != null && descriptionFrame.mouseClicked(mx, my, mouseButton)) {
            SearchFrame.Field.blur();
            TextFieldButton.blur();
            return;
        }

        SearchFrame.Field.blur();
        TextFieldButton.blurUnlessHover(mx, my);

        // later frames draw on top, so the topmost header wins: iterate reversed
        for (int i = frames.size() - 1; i >= 0; i--) {
            Frame frame = frames.get(i);
            if (frame.isWithinHeader(mx, my)) {
                if (mouseButton == 0) {
                    frame.setDrag(true);
                    frame.dragX = mx - frame.getX();
                    frame.dragY = my - frame.getY();
                } else if (mouseButton == 1) {
                    frame.setDrag(false);
                    frame.setOpen(!frame.isOpen());
                }
                return;
            }
        }

        for (int i = frames.size() - 1; i >= 0; i--) {
            Frame frame = frames.get(i);
            if (!frame.isOpen()) continue;
            // right edge inclusive, matching isHover
            if (mx < frame.getX() || mx > frame.getX() + frame.getWidth()) continue;
            if (my < frame.getY() + dev.dogehax.gui.api.Component.Height
                    || my >= frame.getY() + frame.getTotalHeight()) continue;
            for (Component comp : frame.getComponents()) {
                comp.mouseClicked(mx, my, mouseButton);
            }
            break;
        }

        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (SearchFrame.Field.handleKey(typedChar, keyCode)) {
            return;
        }
        if (TextFieldButton.handleKey(typedChar, keyCode)) {
            return;
        }

        if (BindButton.handleKey(keyCode)) {
            return;
        }

        // the bind closes the gui too: the keybind dispatcher is skipped while a screen is open
        dev.dogehax.feature.impl.core.ClickGuiFeature clickGui =
                DogeHax.featureManager.getFeature(dev.dogehax.feature.impl.core.ClickGuiFeature.class);
        if (clickGui != null && !clickGui.bind.isUnbound() && keyCode == clickGui.bind.getKeyCode()) {
            closeGui();
            return;
        }

        if (keyCode == KeyboardConstants.KEY_ESCAPE) {
            closeGui();
        }
    }

    private void closeGui() {
        // toggle first: onDisable closes the screen, closing it by hand first would let the toggle re-open it
        ClickGuiFeature clickGui = DogeHax.featureManager.getFeature(ClickGuiFeature.class);
        if (clickGui != null && clickGui.isEnabled()) {
            clickGui.toggle();
            return;
        }
        Minecraft.getMinecraft().displayGuiScreen(null);
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        int mx = designX(mouseX);
        int my = designY(mouseY);
        if (descriptionFrame != null) {
            descriptionFrame.mouseReleased(state);
        }

        for (Frame frame : frames) {
            if (state == 0) frame.setDrag(false);
            for (Component comp : frame.getComponents()) {
                comp.mouseReleased(mx, my, state);
            }
        }
        super.mouseReleased(mouseX, mouseY, state);
    }

    @Override
    public void onGuiClosed() {
        BindButton.cancelWaiting();
        SearchFrame.Field.blur();
        TextFieldButton.blur();
        HoverExpand.reset();
        dev.dogehax.config.ConfigManager.flush();
        try {
            dev.dogehax.feature.impl.core.ClickGuiFeature.syncClosed();
        } catch (Throwable ignored) {
        }
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
