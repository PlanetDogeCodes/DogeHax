package dev.dogehax.tuffx;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.EntityList;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.MathHelper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// ViaEntities half of TuffX: modern entities are spawned client-side as the closest vanilla 1.12 stand-in.
// Wire format (viaentities:data):
//  "SPAWN_ENTITY"     int entityId, short paletteIndex, double x, y, z, float yaw, float pitch
//  "ENTITY_METADATA"  int entityId, int count, count x (int metaId, byte type, value: bool/int/float/UTF/byte per type)
//  "ENTITY_ANIMATION" int entityId, int animationType (0 swing, 1 hurt)
//  "DESTROY_ENTITY"   int entityId
public final class ViaEntitiesClient {

    private static final List<String> PALETTE = new ArrayList<>();

    private static final java.util.HashMap<String, String> STANDINS = new java.util.HashMap<>();

    private static final Map<Integer, Entity> SPAWNED = new LinkedHashMap<>();

    private ViaEntitiesClient() {}

    static {
        // exact insertion order of entity_mappings.json "modern_entities": the palette index depends on it
        final String[] paletteOrder = {
                "minecraft:allay", "minecraft:armadillo", "minecraft:axolotl", "minecraft:bee",
                "minecraft:bogged", "minecraft:breeze", "minecraft:breeze_wind_charge",
                "minecraft:camel", "minecraft:cat", "minecraft:cod", "minecraft:copper_golem",
                "minecraft:creaking", "minecraft:dolphin", "minecraft:drowned",
                "minecraft:fox", "minecraft:frog", "minecraft:glow_squid", "minecraft:goat",
                "minecraft:happy_ghast", "minecraft:hoglin", "minecraft:panda", "minecraft:phantom",
                "minecraft:piglin", "minecraft:piglin_brute", "minecraft:pillager",
                "minecraft:pufferfish", "minecraft:ravager", "minecraft:salmon", "minecraft:sniffer",
                "minecraft:strider", "minecraft:tadpole", "minecraft:trader_llama",
                "minecraft:trident", "minecraft:tropical_fish", "minecraft:turtle", "minecraft:vex",
                "minecraft:wandering_trader", "minecraft:warden", "minecraft:wind_charge",
                "minecraft:zoglin", "minecraft:glow_item_frame", "minecraft:marker",
                "minecraft:ominous_item_spawner"
        };
        for (String s : paletteOrder) PALETTE.add(s);

        // stand-ins: closest vanilla 1.12 mob by look and size
        STANDINS.put("minecraft:allay", "vex");
        STANDINS.put("minecraft:armadillo", "rabbit");
        STANDINS.put("minecraft:axolotl", "silverfish");
        STANDINS.put("minecraft:bee", "silverfish");
        STANDINS.put("minecraft:bogged", "skeleton");
        STANDINS.put("minecraft:breeze", "blaze");
        STANDINS.put("minecraft:breeze_wind_charge", "snowball");
        STANDINS.put("minecraft:camel", "horse");
        STANDINS.put("minecraft:cat", "ocelot");
        STANDINS.put("minecraft:cod", "silverfish");
        // "villager_golem" is the registered 1.12 EntityList key; "iron_golem" resolves to null
        STANDINS.put("minecraft:copper_golem", "villager_golem");
        STANDINS.put("minecraft:creaking", "zombie");
        STANDINS.put("minecraft:dolphin", "squid");
        STANDINS.put("minecraft:drowned", "zombie");
                                        STANDINS.put("minecraft:fox", "wolf");
        STANDINS.put("minecraft:frog", "rabbit");
        STANDINS.put("minecraft:glow_squid", "squid");
        STANDINS.put("minecraft:goat", "sheep");
                STANDINS.put("minecraft:happy_ghast", "ghast");
        STANDINS.put("minecraft:hoglin", "cow");
        STANDINS.put("minecraft:panda", "cow");
        STANDINS.put("minecraft:phantom", "bat");
        STANDINS.put("minecraft:piglin", "zombie_pigman");
        STANDINS.put("minecraft:piglin_brute", "zombie_pigman");
        STANDINS.put("minecraft:pillager", "vindication_illager");
        STANDINS.put("minecraft:pufferfish", "silverfish");
        STANDINS.put("minecraft:ravager", "zombie");
        STANDINS.put("minecraft:salmon", "silverfish");
        // 1.12 has no turtle entity: use a similarly bulky passive
        STANDINS.put("minecraft:sniffer", "cow");
        STANDINS.put("minecraft:strider", "chicken");
        STANDINS.put("minecraft:tadpole", "silverfish");
        STANDINS.put("minecraft:trader_llama", "llama");
        STANDINS.put("minecraft:trident", "arrow");
        STANDINS.put("minecraft:tropical_fish", "silverfish");
        STANDINS.put("minecraft:turtle", "cow");
        STANDINS.put("minecraft:vex", "vex");
        STANDINS.put("minecraft:wandering_trader", "villager");
        STANDINS.put("minecraft:warden", "villager_golem");
        STANDINS.put("minecraft:wind_charge", "snowball");
        STANDINS.put("minecraft:zoglin", "zombie");
        STANDINS.put("minecraft:glow_item_frame", "item_frame");
        STANDINS.put("minecraft:marker", null); // invisible by design
        STANDINS.put("minecraft:ominous_item_spawner", "snowball");
    }

    static void clearAll() {
        try {
            WorldClient w = Minecraft.getMinecraft().world;
            if (w != null) {
                for (Entity e : new ArrayList<>(SPAWNED.values())) {
                    if (e != null) w.removeEntityFromWorld(e.getEntityId());
                }
            }
        } catch (Throwable ignored) {
        }
        SPAWNED.clear();
    }

    static void handlePacket(PacketBuffer buf) {
        // a packet carries several concatenated frames, same as ModernBlocks
        int frames = 0;
        while (buf.readableBytes() > 0 && frames < 256) {
            frames++;
            String sub = TuffXClient.readUTF(buf);
            if (sub == null || sub.isEmpty()) {
                return;
            }
            TuffXClient.tuffServer = true;
            try {
                if ("SPAWN_ENTITY".equals(sub)) {
                    int entityId = buf.readInt();
                    int paletteIndex = buf.readUnsignedShort();
                    double x = buf.readDouble();
                    double y = buf.readDouble();
                    double z = buf.readDouble();
                    float yaw = buf.readFloat();
                    float pitch = buf.readFloat();
                    spawn(entityId, paletteIndex, x, y, z, yaw, pitch);
                } else if ("DESTROY_ENTITY".equals(sub)) {
                    int entityId = buf.readInt();
                    destroy(entityId);
                } else if ("ENTITY_ANIMATION".equals(sub)) {
                    int entityId = buf.readInt();
                    int anim = buf.readInt();
                    Entity e = SPAWNED.get(entityId);
                    if (e instanceof EntityLivingBase) {
                        try {
                            if (anim == 0) ((EntityLivingBase) e).swingArm(EnumHand.MAIN_HAND);
                            else if (anim == 1) ((EntityLivingBase) e).hurtTime = 10;
                        } catch (Throwable ignored) {
                        }
                    }
                } else if ("ENTITY_METADATA".equals(sub)) {
                    int entityId = buf.readInt();
                    int count = buf.readInt();
                    if (count < 0 || count > 64) return;
                    for (int i = 0; i < count; i++) {
                        buf.readInt(); // meta id
                        int type = buf.readByte() & 0xFF;
                        skipValue(buf, type); // consumed, never interpreted
                    }
                } else {
                    // unknown subchannel: the rest of the packet cannot be parsed
                    return;
                }
            } catch (Throwable t) {
                // a truncated frame: everything after it is garbage
                return;
            }
        }
    }

    private static void skipValue(PacketBuffer buf, int type) {
        try {
            switch (type) {
                case 0: buf.readBoolean(); break;
                case 1: buf.readInt(); break;
                case 2: buf.readFloat(); break;
                case 3: TuffXClient.readUTF(buf); break;
                case 4: buf.readByte(); break;
                default: break;
            }
        } catch (Throwable ignored) {
        }
    }

    private static void spawn(int entityId, int paletteIndex, double x, double y, double z,
                              float yaw, float pitch) {
        if (paletteIndex < 0 || paletteIndex >= PALETTE.size()) return;
        // a server-controlled id must never be the local player's: addEntityToWorld would despawn them
        if (entityId <= 0 || (Minecraft.getMinecraft().player != null
                && entityId == Minecraft.getMinecraft().player.getEntityId())) {
            return;
        }
        String modern = PALETTE.get(paletteIndex); // the plugin's indices are 0-based
        String standinName = STANDINS.get(modern);
        if (standinName == null) return;

        WorldClient world = Minecraft.getMinecraft().world;
        if (world == null) return;
        // the cap counts net-new spawns; a same-id reposition must work at cap
        if (SPAWNED.size() > 256 && !SPAWNED.containsKey(entityId)) return;
        // never replace a real server entity with a stand-in
        if (!SPAWNED.containsKey(entityId) && world.getEntityByID(entityId) != null) {
            return;
        }

        try {
            destroy(entityId); // same id again = reposition
            Entity e = EntityList.createEntityByIDFromName(new ResourceLocation(standinName), world);
            if (e == null) return;
            e.setLocationAndAngles(x, y, z, MathHelper.wrapDegrees(yaw), MathHelper.wrapDegrees(pitch));
            if (e instanceof EntityLiving) ((EntityLiving) e).enablePersistence();
            e.prevPosX = x; e.prevPosY = y; e.prevPosZ = z;
            e.setEntityId(entityId);
            world.addEntityToWorld(entityId, e);
            SPAWNED.put(entityId, e);
        } catch (Throwable t) {
            System.err.println("[DogeHax] ViaEntities spawn error: " + t);
        }
    }

    private static void destroy(int entityId) {
        Entity e = SPAWNED.remove(entityId);
        if (e != null) {
            try {
                WorldClient w = Minecraft.getMinecraft().world;
                if (w != null && w.getEntityByID(entityId) == e) {
                    // remove only while the id still points at our stand-in; a reused id must not delete a real entity
                    w.removeEntityFromWorld(entityId);
                }
            } catch (Throwable ignored) {
            }
        }
    }
}
