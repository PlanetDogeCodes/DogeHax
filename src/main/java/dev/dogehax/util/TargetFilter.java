package dev.dogehax.util;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

public abstract class TargetFilter {

    public enum Mode {
        OFF, ONLY, EXCEPT
    }

    private Mode mode = Mode.OFF;
    private final List<Class<? extends Entity>> entityClasses = new ArrayList<>();
    private final List<String> itemTokens = new ArrayList<>();
    private final List<Block> exactBlocks = new ArrayList<>();
    private final List<String> blockTokens = new ArrayList<>();

    public boolean isOff() {
        return mode == Mode.OFF;
    }

    public Mode getMode() {
        return mode;
    }

    public boolean test(Entity e) {
        if (mode == Mode.OFF || e == null) return true;
        return mode == Mode.ONLY ? hits(e) : !hits(e);
    }

    private boolean hits(Entity e) {
        Class<?> cls = e.getClass();
        for (Class<? extends Entity> c : entityClasses) {
            if (c.isAssignableFrom(cls)) return true;
        }
        if (e instanceof EntityItem) {
            ItemStack stack = ((EntityItem) e).getEntityItem();
            if (stack != null && !stack.func_190926_b()) {
                return familyMatch(itemTokens, itemName(stack.getItem()));
            }
        }
        return false;
    }

    public boolean test(ItemStack stack) {
        if (mode == Mode.OFF) return true;
        if (stack == null || stack.func_190926_b()) return mode == Mode.EXCEPT;
        return mode == Mode.ONLY
                ? familyMatch(itemTokens, itemName(stack.getItem()))
                : !familyMatch(itemTokens, itemName(stack.getItem()));
    }

    public boolean test(Block block) {
        if (mode == Mode.OFF) return true;
        if (block == null) return true;
        return mode == Mode.ONLY ? blockHits(block) : !blockHits(block);
    }

    private boolean blockHits(Block block) {
        for (Block b : exactBlocks) {
            if (b == block) return true;
        }
        String name = blockName(block);
        if (name != null) {
            return familyMatch(blockTokens, name);
        }
        return false;
    }

    public static TargetFilter parse(String raw) {
        TargetFilter f = new TargetFilter() {};
        if (raw == null) return f;
        String text = raw.trim();
        if (text.isEmpty()) return f;

        String lower = text.toLowerCase(java.util.Locale.ROOT);
        if (lower.startsWith("not:") || lower.startsWith("except:")) {
            f.mode = Mode.EXCEPT;
            text = text.substring(text.indexOf(':') + 1);
        } else {
            f.mode = Mode.ONLY;
            if (lower.startsWith("only:")) {
                text = text.substring(text.indexOf(':') + 1);
            }
        }

        for (String token : text.split("[,\\s]+")) {
            if (token.isEmpty()) continue;
            String name = token.toLowerCase(java.util.Locale.ROOT);
            int colon = name.indexOf(':');
            if (colon >= 0) {
                name = name.substring(colon + 1);
            }
            if (name.isEmpty()) continue;

            if (name.equals("players") || name.equals("player")) {
                f.entityClasses.add(EntityPlayer.class);
                continue;
            }
            if (name.equals("items") || name.equals("item")) {
                f.entityClasses.add(EntityItem.class);
                continue;
            }

            try {
                Class<? extends Entity> cls = net.minecraft.entity.EntityList.func_192839_a(name);
                if (cls != null) {
                    f.entityClasses.add(cls);
                    continue;
                }
            } catch (Throwable ignored) {
            }

            try {
                Item item = Item.getByNameOrId(name);
                if (item != null) {
                    f.itemTokens.add(name);
                    continue;
                }
            } catch (Throwable ignored) {
            }

            try {
                Block b = Block.getBlockFromName(name);
                if (b != null && b != net.minecraft.init.Blocks.AIR) {
                    f.exactBlocks.add(b);
                    f.blockTokens.add(name);
                    continue;
                }
            } catch (Throwable ignored) {
            }
            // an unresolved token can still name a family ("ore", "shulker_box"), so keep it
            if (looksLikeFamilyToken(name)) {
                f.itemTokens.add(name);
                f.blockTokens.add(name);
            }
        }
        // a filter that resolved to nothing behaves as off
        if (f.entityClasses.isEmpty() && f.itemTokens.isEmpty()
                && f.exactBlocks.isEmpty() && f.blockTokens.isEmpty()) {
            f.mode = Mode.OFF;
        }
        return f;
    }

    private static boolean looksLikeFamilyToken(String name) {
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (!((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_')) {
                return false;
            }
        }
        return name.length() >= 2 && name.length() <= 32;
    }

    // "white_shulker_box" hits token "shulker_box"; "diamond_ore" hits "ore"
    private static boolean familyMatch(List<String> tokens, String name) {
        if (name == null || name.isEmpty()) return false;
        int nl = name.length();
        for (String t : tokens) {
            int tl = t.length();
            if (nl == tl && name.equals(t)) return true;
            if (nl > tl && name.startsWith(t) && name.charAt(tl) == '_') return true;
            if (nl > tl && name.endsWith(t) && name.charAt(nl - tl - 1) == '_') return true;
        }
        return false;
    }

    private static String itemName(Item item) {
        try {
            ResourceLocation rl = Item.REGISTRY.getNameForObject(item);
            return rl == null ? null : rl.getResourcePath();
        } catch (Throwable t) {
            return null;
        }
    }

    private static String blockName(Block block) {
        try {
            ResourceLocation rl = Block.REGISTRY.getNameForObject(block);
            return rl == null ? null : rl.getResourcePath();
        } catch (Throwable t) {
            return null;
        }
    }
}
