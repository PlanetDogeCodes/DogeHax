package dev.dogehax.command.impl;

import dev.dogehax.DogeHax;
import dev.dogehax.command.Command;
import net.minecraft.client.Minecraft;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;

public final class CreditsCommand implements Command {

    @Override
    public String name() {
        return "credits";
    }

    @Override
    public void execute(String[] args) {
        line(TextFormatting.GOLD + DogeHax.Name + " " + DogeHax.Version + TextFormatting.GRAY + " - credits");
        line(TextFormatting.YELLOW + "Main Developer - " + TextFormatting.WHITE + "Planet_Doge");
        line(TextFormatting.YELLOW + "ClickGUI - " + TextFormatting.WHITE + "0129qw");
        line(TextFormatting.GRAY + "EaglercraftX 1.12 workspace - " + TextFormatting.WHITE + "dhyeybg");
        line(TextFormatting.GRAY + "DogeHax client development - " + TextFormatting.WHITE + "yhnhph");
        line(TextFormatting.DARK_GRAY + "Personal experimental build - do not distribute publicly.");
    }

    private static void line(String text) {
        if (Minecraft.getMinecraft().player != null) {
            Minecraft.getMinecraft().player.addChatMessage(new TextComponentString(text));
        }
    }
}
