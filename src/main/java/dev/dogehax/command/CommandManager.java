package dev.dogehax.command;

import dev.dogehax.DogeHax;
import dev.dogehax.command.impl.FriendCommand;
import net.minecraft.client.Minecraft;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;

import java.util.ArrayList;
import java.util.Arrays;

public class CommandManager {
    public final ArrayList<Command> commands = new ArrayList<>();

    public void init() {
        commands.add(new FriendCommand());
        commands.add(new dev.dogehax.command.impl.CreditsCommand());
        commands.add(new dev.dogehax.command.impl.GuiCommand());
    }

    public String getPrefix() {
        return ";";
    }

    public ArrayList<Command> getCommands() {
        return commands;
    }

    public boolean execute(String message) {
        if (message == null || !message.startsWith(getPrefix())) return false;
        try { // runs inline in the vanilla chat path; a throwing command must not escape
            String[] parts = message.substring(1).trim().split("\\s+");
            for (Command command : commands) {
                if (command.name().equalsIgnoreCase(parts[0])) {
                    command.execute(Arrays.copyOfRange(parts, 1, parts.length));
                    return true;
                }
            }
        } catch (Throwable t) {
            System.err.println("[DogeHax] command error: " + t);
            if (Minecraft.getMinecraft().player != null) {
                Minecraft.getMinecraft().player.addChatMessage(new TextComponentString(
                        TextFormatting.DARK_GRAY + "<" + DogeHax.Name + ">" + TextFormatting.RED
                                + " Command failed: " + t));
            }
            return true;
        }
        if (Minecraft.getMinecraft().player != null) {
            Minecraft.getMinecraft().player.addChatMessage(new TextComponentString(TextFormatting.DARK_GRAY + "<" + DogeHax.Name + ">" + TextFormatting.RED + " Could not find the specified command."));
        }
        return true;
    }
}