package dev.dogehax.event.impl;

import dev.dogehax.event.Event;
import net.minecraft.network.Packet;

public class PacketEvent extends Event {
    private final Packet<? extends Object> packet;

    public PacketEvent(Packet<? extends Object> packet) {
        this.packet = packet;
    }
    
    public Packet<?> getPacket() {
        return packet;
    }
}