package dev.dogehax.command.impl;

import dev.dogehax.DogeHax;
import dev.dogehax.command.Command;
import dev.dogehax.feature.impl.core.ClickGuiFeature;
import net.minecraft.client.Minecraft;

public class GuiCommand implements Command {

    @Override
    public String name() {
        return "gui";
    }

    @Override
    public void execute(String[] args) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.player == null) return;

        ClickGuiFeature gui = DogeHax.featureManager == null
                ? null : DogeHax.featureManager.getFeature(ClickGuiFeature.class);
        if (gui == null) {
            mc.player.addChatMessage(new net.minecraft.util.text.TextComponentString(
                    "<DogeHax> ClickGui not available"));
            return;
        }
        if (gui.isEnabled()) {
            gui.toggle();
        } else {
            ClickGuiFeature.requestOpen(); // opened on a later tick: chat closes its own screen right after this returns
        }
    }
}
