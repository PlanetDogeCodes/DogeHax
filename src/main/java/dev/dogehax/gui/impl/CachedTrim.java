package dev.dogehax.gui.impl;

import net.minecraft.client.gui.FontRenderer;

// Remembers the last trimStringToWidth answer for a label. Setting names and frame
// titles are constant strings, so a row that re-renders every frame trims once.
public final class CachedTrim {
    private String input = "";
    private int width = -1;
    private int generation = -1;
    private String result = "";

    public String get(FontRenderer font, String text, int w) {
        int gen = FontRenderer.dogehaxFontGeneration;
        if (text != input || w != width || gen != generation) {
            input = text;
            width = w;
            generation = gen;
            result = font.trimStringToWidth(text, w);
        }
        return result;
    }
}
