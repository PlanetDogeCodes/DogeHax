package dev.dogehax.modern;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.monster.EntityBlaze;
import net.minecraft.entity.player.EntityPlayer;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

// ViaBackwards downgrades entities for this 1.12 client: a wind charge (1.21)
// arrives as a llama spit (object type 68) and a breeze arrives as a blaze.
public final class ModernProjectileResolver {

    // ticks a wind-charge sighting stays valid after the item left the hand
    private static final int HOLD_WINDOW = 40;

    // entity id -> tick the owner last held a wind charge
    private static final Map<Integer, Integer> WIND_HOLDERS = new HashMap<>();

    private static int tickCounter;

    private ModernProjectileResolver() {}

    public static void tick() {
        try {
            tickCounter++;
            Minecraft mc = Minecraft.getMinecraft();
            if (mc.world == null) {
                WIND_HOLDERS.clear();
                return;
            }
            for (Entity e : mc.world.playerEntities) {
                if (!(e instanceof EntityPlayer)) {
                        continue;
                }
                EntityPlayer p = (EntityPlayer) e;
                String held = ModernResolver.resolve(p.getHeldItemMainhand());
                if ("wind_charge".equals(held) || "ice_ball".equals(held)) {
                        WIND_HOLDERS.put(p.getEntityId(), tickCounter);
                }
            }
            if (!WIND_HOLDERS.isEmpty()) {
                Iterator<Map.Entry<Integer, Integer>> it = WIND_HOLDERS.entrySet().iterator();
                while (it.hasNext()) {
                        if (tickCounter - it.next().getValue() > HOLD_WINDOW) {
                                it.remove();
                        }
                }
            }
        } catch (Throwable t) {
            System.err.println("[DogeHax] projectile resolver tick error: " + t);
        }
    }

    public static boolean isWindChargeOwner(int ownerId) {
        try {
            Integer last = WIND_HOLDERS.get(ownerId);
            if (last != null && tickCounter - last <= HOLD_WINDOW) {
                return true;
            }
            Minecraft mc = Minecraft.getMinecraft();
            if (mc.world != null) {
                Entity owner = mc.world.getEntityByID(ownerId);
                if (owner instanceof EntityBlaze) {
                    // a blaze never spits, so a blaze-owned spit is a breeze's wind charge
                    return !mc.isSingleplayer();
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    public static void clearAll() {
        WIND_HOLDERS.clear();
    }
}
