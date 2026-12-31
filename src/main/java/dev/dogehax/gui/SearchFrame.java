package dev.dogehax.gui;

import dev.dogehax.Category;
import dev.dogehax.feature.impl.core.ClickGuiFeature;
import dev.dogehax.gui.api.Component;
import dev.dogehax.gui.impl.Rounded;
import net.lax1dude.eaglercraft.KeyboardConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;

public class SearchFrame extends Frame {

    private String query = "";
    private final Field field = new Field(this);

    public SearchFrame() {
        super(Category.Search);
        getComponents().clear();
        getComponents().add(field);
        refresh();
    }

    public String query() {
        return query;
    }

    public boolean isFiltering() {
        return !query.trim().isEmpty();
    }

    void setQuery(String q) {
        query = q == null ? "" : q;
    }

    @Override
    public String title() {
        return "Search";
    }

    public static String tail(FontRenderer font, String s, int width) {
        if (s == null || s.isEmpty() || font.getStringWidth(s) <= width) return s == null ? "" : s;
        int w = 0;
        int start = s.length();
        while (start > 0) {
            int cw = font.getCharWidth(s.charAt(start - 1));
            if (cw <= 0) cw = 4;
            if (w + cw > width) break;
            w += cw;
            start--;
        }
        return s.substring(start);
    }

    public static class Field extends Component {

        static Field focused;

        private final SearchFrame owner;
        private int offset;

        Field(SearchFrame owner) {
            this.owner = owner;
        }

        public static void blur() {
            focused = null;
        }

        public static boolean handleKey(char typedChar, int keyCode) {
            if (focused == null) return false;
            if (!focused.owner.isOpen()) {
                focused = null;
                return false;
            }
            String text = focused.owner.query;

            if (keyCode == KeyboardConstants.KEY_ESCAPE || keyCode == KeyboardConstants.KEY_RETURN
                    || keyCode == KeyboardConstants.KEY_NUMPADENTER) {
                focused = null;
                return true;
            }
            if (keyCode == KeyboardConstants.KEY_BACK) {
                if (!text.isEmpty()) focused.owner.setQuery(text.substring(0, text.length() - 1));
                return true;
            }
            if (typedChar >= 32 && typedChar != 127) {
                if (text.length() < 40) { // cap on query length
                    focused.owner.setQuery(text + typedChar);
                }
                return true;
            }
            return true;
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
            int x = owner.getX();
            int y = owner.getY() + offset;
            int w = owner.getWidth();

            Rounded.rect(x + 1, y + 1, x + w - 2, y + Height, Rounded.ROW,
                    ClickGuiFeature.backgroundColor.getSettingValue());

            FontRenderer font = Minecraft.getMinecraft().fontRendererObj;
            String text = owner.query;

            if (focused == this) {
                String shown = tail(font, text, w - 9);
                boolean blink = (Minecraft.getSystemTime() / 500L) % 2 == 0;
                font.drawStringWithShadow(shown + (blink ? "_" : " "), x + 3, y + 2,
                        ClickGuiFeature.textColor.getSettingValue());
            } else if (text.isEmpty()) {
                font.drawStringWithShadow("Search...", x + 3, y + 2, ClickGuiFeature.secondTextColor.getSettingValue());
            } else {
                String shown = font.trimStringToWidth(text, w - 6);
                font.drawStringWithShadow(shown, x + 3, y + 2, ClickGuiFeature.textColor.getSettingValue());
            }
        }

        @Override
        public void updateComponent(int mouseX, int mouseY) {
            if (focused == this) return;
            int x = owner.getX();
            int y = owner.getY() + offset;
            int w = owner.getWidth();
            if (isHover(mouseX, mouseY, x, y, w)) {
                dev.dogehax.gui.impl.HoverExpand.offer(this, x, y, w, w - 6,
                        owner.query.isEmpty() ? "Search" : owner.query, null);
            }
        }

        @Override
        public void mouseClicked(int mouseX, int mouseY, int button) {
            if (button == 0 && isHover(mouseX, mouseY, owner.getX(), owner.getY() + offset, owner.getWidth())) {
                dev.dogehax.gui.impl.BindButton.cancelWaiting();
                focused = this;
            }
        }
    }
}
