package dev.dogehax.command.impl;

import dev.dogehax.command.Command;
import net.minecraft.client.Minecraft;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

public final class FriendCommand implements Command {
    // names are stored lowercase
    private static final Set<String> FRIENDS = new LinkedHashSet<>();

    @Override
    public String name() {
        return "friend";
    }

    @Override
    public void execute(String[] args) {
        if (args.length == 0) {
            sendMessage("Usage: friend add/remove <player>");
            return;
        }
        String action = args[0];
        if ("list".equalsIgnoreCase(action)) {
            if (FRIENDS.isEmpty()) {
                sendMessage("Friend list is empty.");
            } else {
                sendMessage("Friends: " + String.join(", ", FRIENDS));
            }
            return;
        }
        if (args.length < 2) {
            sendMessage("Usage: friend add/remove <player>");
            return;
        }
        String playerName = args[1].trim();
        if (playerName.isEmpty()) {
            sendMessage("Player name cannot be empty.");
            return;
        }
        if ("add".equalsIgnoreCase(action)) {
            String key = playerName.toLowerCase();
            if (FRIENDS.add(key)) {
                dev.dogehax.config.ConfigManager.markDirty();
                sendMessage(playerName + " is now a friend.");
            } else {
                sendMessage(playerName + " is already a friend.");
            }
        } else if ("remove".equalsIgnoreCase(action)) {
            boolean removed = FRIENDS.removeIf(n -> n.equalsIgnoreCase(playerName));
            if (removed) {
                dev.dogehax.config.ConfigManager.markDirty();
                sendMessage("Removed " + playerName + " from friend list.");
            } else {
                sendMessage(playerName + " is not in friend list.");
            }
        } else {
            sendMessage("Usage: friend add/remove <player>");
        }
    }

    public static void importFriends(java.util.Collection<String> names) {
        FRIENDS.clear();
        if (names != null) {
            for (String n : names) {
                if (n != null && !n.trim().isEmpty()) FRIENDS.add(n.trim().toLowerCase());
            }
        }
    }

    public static boolean addFriend(String playerName) {
        if (playerName == null || playerName.trim().isEmpty()) return false;
        if (FRIENDS.add(playerName.toLowerCase())) {
            dev.dogehax.config.ConfigManager.markDirty();
            return true;
        }
        return false;
    }

    public static boolean removeFriend(String playerName) {
        if (playerName == null) return false;
        boolean removed = FRIENDS.removeIf(n -> n.equalsIgnoreCase(playerName));
        if (removed) {
            dev.dogehax.config.ConfigManager.markDirty();
        }
        return removed;
    }

    public static boolean isFriend(String playerName) {
        // ESP and Tracers ask this for every player every frame; most people have no friends listed
        return !FRIENDS.isEmpty() && playerName != null && FRIENDS.contains(playerName.toLowerCase());
    }

    public static Set<String> getFriends() {
        return Collections.unmodifiableSet(FRIENDS);
    }

    private void sendMessage(String message) {
        if (Minecraft.getMinecraft().player != null) {
            Minecraft.getMinecraft().player.addChatMessage(new TextComponentString(TextFormatting.GRAY + message));
        }
    }
}
