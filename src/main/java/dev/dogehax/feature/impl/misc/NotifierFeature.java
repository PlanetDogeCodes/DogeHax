package dev.dogehax.feature.impl.misc;

import dev.dogehax.Category;
import dev.dogehax.event.Event;
import dev.dogehax.event.impl.EventReceivePacket;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.network.play.server.SPacketCombatEvent;
import net.minecraft.network.play.server.SPacketEntityStatus;
import net.minecraft.network.play.server.SPacketPlayerListItem;
import net.minecraft.util.text.TextComponentString;

import java.util.Set;

public class NotifierFeature extends Feature {

    public static BooleanSetting joinsLeaves = new BooleanSetting("JoinsLeaves", true);
    public static BooleanSetting visualRange = new BooleanSetting("VisualRange", false);
    public static BooleanSetting deaths = new BooleanSetting("Deaths", true);
    public static BooleanSetting otherDeaths = new BooleanSetting("OtherDeaths", false);
    public static BooleanSetting totemPops = new BooleanSetting("TotemPops", true);
    public static BooleanSetting ignoreOwnPops = new BooleanSetting("IgnoreOwnPops", false);
    public static BooleanSetting ignoreFriendPops = new BooleanSetting("IgnoreFriendPops", false);
    public static BooleanSetting lowHealth = new BooleanSetting("LowHealth", true);
    public static DoubleSetting healthThreshold = new DoubleSetting("HealthThreshold", 6, 1, 19, 1);

    // entity status opcode for a totem pop
    private static final byte TOTEM_STATUS = 35;

    private Set<String> prevPlayers = null;
    private Object lastWorld = null;
    private boolean lowHealthWarned = false;
    private boolean pastLoginBurst = false;
    private int worldTicks = 0;

    public NotifierFeature() {
        super("Notifier", Category.Miscellaneous, "Notifies you of important events in chat");
        settings.add(joinsLeaves);
        settings.add(visualRange);
        settings.add(deaths);
        settings.add(otherDeaths);
        settings.add(totemPops);
        settings.add(ignoreOwnPops);
        settings.add(ignoreFriendPops);
        settings.add(lowHealth);
        settings.add(healthThreshold);
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null) {
            prevPlayers = null;
            lastWorld = null;
            pastLoginBurst = false;
            worldTicks = 0;
            return;
        }
        if (lastWorld != mc.world) {
            // a dimension change swaps the world with no null tick in between
            lastWorld = mc.world;
            prevPlayers = null;
            pastLoginBurst = false;
            worldTicks = 0;
        } else {
            // the tab-list burst can trickle in for several ticks after login; 40 is the settle window
            worldTicks++;
            pastLoginBurst = worldTicks > 40;
        }

        if (visualRange.getSettingValue()) {
            Set<String> current = prevPlayers == SCRATCH_A ? SCRATCH_B : SCRATCH_A;
            current.clear();
            for (EntityPlayer p : mc.world.playerEntities) {
                current.add(p.getName());
            }

            if (prevPlayers != null) {
                for (String name : current) {
                    if (!prevPlayers.contains(name)) {
                        chat("[+] " + name + " entered visual range");
                    }
                }
                for (String name : prevPlayers) {
                    if (!current.contains(name)) {
                        chat("[-] " + name + " left visual range");
                    }
                }
            }
            // the two scratch sets alternate, so last tick's snapshot is not overwritten
            prevPlayers = current;
        } else {
            // drop the snapshot so a re-enable rebuilds the baseline
            prevPlayers = null;
        }

        // the +4 is hysteresis so the warning does not flip every tick
        if (lowHealth.getSettingValue()) {
            if (!lowHealthWarned && mc.player.getHealth() <= healthThreshold.getSettingValue()) {
                lowHealthWarned = true;
                chat("[!] Health critical: " + (int) mc.player.getHealth());
            } else if (lowHealthWarned && mc.player.getHealth() > healthThreshold.getSettingValue() + 4) {
                lowHealthWarned = false;
            }
        }
    }

    @Override
    public void onEvent(Event e) {
        if (!(e instanceof EventReceivePacket)) return;
        Object packet = ((EventReceivePacket) e).packet;
        if (packet == null) return;
        Minecraft mc = Minecraft.getMinecraft();

        if (joinsLeaves.getSettingValue() && packet instanceof SPacketPlayerListItem && pastLoginBurst) {
            SPacketPlayerListItem list = (SPacketPlayerListItem) packet;
            if (list.getAction() == SPacketPlayerListItem.Action.ADD_PLAYER) {
                for (SPacketPlayerListItem.AddPlayerData entry : list.getEntries()) {
                    chat("[+] " + entry.getProfile().getName() + " joined");
                }
            } else if (list.getAction() == SPacketPlayerListItem.Action.REMOVE_PLAYER) {
                for (SPacketPlayerListItem.AddPlayerData entry : list.getEntries()) {
                    chat("[-] " + entry.getProfile().getName() + " left");
                }
            }
        }

        if (deaths.getSettingValue() && packet instanceof SPacketCombatEvent) {
            SPacketCombatEvent combat = (SPacketCombatEvent) packet;
            if (combat.eventType == SPacketCombatEvent.Event.ENTITY_DIED
                    && mc.player != null) {
                if (combat.playerId == mc.player.getEntityId()) {
                    String msg = combat.deathMessage == null ? "" : " " + combat.deathMessage.getFormattedText();
                    chat("[!] You died." + msg);
                } else if (otherDeaths.getSettingValue() && mc.world != null) {
                    Entity who = mc.world.getEntityByID(combat.playerId);
                    String name = who instanceof EntityPlayer ? who.getName() : "Someone";
                    String msg = combat.deathMessage == null ? "" : " " + combat.deathMessage.getFormattedText();
                    chat("[!] " + name + " died." + msg);
                }
            }
        }

        if (totemPops.getSettingValue() && packet instanceof SPacketEntityStatus && mc.world != null) {
            SPacketEntityStatus status = (SPacketEntityStatus) packet;
            if (status.getOpCode() == TOTEM_STATUS) {
                Entity entity = status.getEntity(mc.world);
                if (entity != null) {
                    if (ignoreOwnPops.getSettingValue() && entity == mc.player) return;
                    if (ignoreFriendPops.getSettingValue()
                            && dev.dogehax.util.EntityHelper.isFriend(entity)) return;
                    chat("[!] " + entity.getName() + " popped a totem");
                }
            }
        }
    }

    private static void chat(String message) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player != null) {
            mc.player.addChatMessage(new TextComponentString(message));
        }
    }

    @Override
    public void onDisable() {
        super.onDisable();
        prevPlayers = null;
        lowHealthWarned = false;
        pastLoginBurst = false;
        worldTicks = 0;
    }

    private static final java.util.HashSet<String> SCRATCH_A = new java.util.HashSet<>();
    private static final java.util.HashSet<String> SCRATCH_B = new java.util.HashSet<>();


    @Override
    public void onWorldUnload() {
        lastWorld = null;
    }
}
