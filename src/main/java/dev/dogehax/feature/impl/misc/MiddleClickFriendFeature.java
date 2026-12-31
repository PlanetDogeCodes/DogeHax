package dev.dogehax.feature.impl.misc;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.text.TextComponentString;

public class MiddleClickFriendFeature extends Feature {

    public static BooleanSetting chatFeedback = new BooleanSetting("ChatFeedback", true);

    public MiddleClickFriendFeature() {
        super("MiddleClickFriend", Category.Miscellaneous,
                "Middle-click a player to add or remove them from your friend list");
        settings.add(chatFeedback);
    }

    // returns true when the click toggled a friend; the caller then consumes the click
    public static boolean onMiddleClick(Minecraft mc) {
        dev.dogehax.feature.Feature self = mc == null || mc.player == null ? null
                : dev.dogehax.DogeHax.featureManager.getFeature(MiddleClickFriendFeature.class);
        if (self == null || !self.isEnabled()) return false;
        if (mc.player == null || mc.world == null) return false;
        if (mc.objectMouseOver == null || mc.objectMouseOver.entityHit == null) return false;
        if (!(mc.objectMouseOver.entityHit instanceof EntityPlayer)) return false;
        EntityPlayer clicked = (EntityPlayer) mc.objectMouseOver.entityHit;
        if (clicked == mc.player) return false;

        String name = clicked.getName();
        boolean wasFriend = dev.dogehax.command.impl.FriendCommand.isFriend(name);
        boolean changed = wasFriend
                ? dev.dogehax.command.impl.FriendCommand.removeFriend(name)
                : dev.dogehax.command.impl.FriendCommand.addFriend(name);
        if (changed && chatFeedback.getSettingValue()) {
            mc.player.addChatMessage(new TextComponentString(
                    "[MiddleClickFriend] " + name + (wasFriend ? " removed from friends" : " added to friends")));
        }
        return true;
    }
}
