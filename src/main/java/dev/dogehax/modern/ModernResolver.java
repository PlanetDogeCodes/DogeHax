package dev.dogehax.modern;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import java.util.HashMap;
import java.util.Locale;

// A ViaVersion/ViaBackwards proxy downgrades every post-1.12 item to a 1.12 stand-in;
// this turns those back into the modern item for display and client-side behaviour.
// Server stacks are only read, never modified.
public final class ModernResolver {

    // "VB|<protocol>|id" -> {source item id -> catalog name}
    private static final HashMap<String, HashMap<Integer, String>> STAGE_INDEX = new HashMap<>();
    // newest protocol first, so the first matching tag names the true original
    private static final String[] STAGE_TAG_NAMES = new String[ModernViaTable.STAGE_TAGS.length];
    // normalized display name -> catalog name
    private static final HashMap<String, String> NAME_INDEX = new HashMap<>();
    // catalog name -> 1.12 raw id (id<<4|damage) the item arrives as
    private static final HashMap<String, Integer> FALLBACK = new HashMap<>();
    private static final HashMap<String, String> CLEAN_NAME = new HashMap<>();

    private static boolean initialized;

    private ModernResolver() {}

    private static void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        try {
            // Two passes: a stage keeps only items born at it (absent from every
            // newer stage); pass-through entries could only cause wrong id collisions.
            java.util.HashSet<String> newerStageNames = new java.util.HashSet<>();
            for (int i = 0; i < ModernViaTable.STAGE_TAGS.length; i++) {
                String tag = "VB|" + ModernViaTable.STAGE_TAGS[i] + "|id";
                STAGE_TAG_NAMES[i] = tag;
                String[] entries = i < ModernViaTable.STAGE_NAMES.length ? ModernViaTable.STAGE_NAMES[i] : null;
                HashMap<Integer, String> map = new HashMap<>();
                if (entries != null) {
                    for (String e : entries) {
                        int cut = e.indexOf('|');
                        if (cut <= 0 || cut == e.length() - 1) {
                            continue;
                        }
                        try {
                            int id = Integer.parseInt(e.substring(0, cut));
                            String name = e.substring(cut + 1);
                            if (newerStageNames.contains(name)) {
                                continue;
                            }
                            if (!map.containsKey(id)) {
                                map.put(id, name);
                            }
                        } catch (NumberFormatException ignored) {
                        }
                    }
                }
                STAGE_INDEX.put(tag, map);
                if (entries != null) {
                    for (String e : entries) {
                        int cut = e.indexOf('|');
                        if (cut > 0 && cut < e.length() - 1) {
                            newerStageNames.add(e.substring(cut + 1));
                        }
                    }
                }
            }
        } catch (Throwable t) {
            System.err.println("[DogeHax] resolver stage table init failed: " + t);
        }
        try {
            for (String e : ModernViaTable.NAME_KEYS) {
                int cut = e.indexOf('|');
                if (cut <= 0 || cut == e.length() - 1) {
                    continue;
                }
                NAME_INDEX.put(normalize(e.substring(0, cut)), e.substring(cut + 1));
            }
        } catch (Throwable t) {
            System.err.println("[DogeHax] resolver name table init failed: " + t);
        }
        try {
            for (String e : ModernViaTable.FALLBACK_1_12) {
                int cut = e.indexOf('|');
                if (cut <= 0 || cut == e.length() - 1) {
                    continue;
                }
                try {
                    // entries are "name|packedId": spawn eggs pack id<<16|meta, everything
                    // else id<<4|meta; both are normalized to id<<4|meta
                    int v = Integer.parseInt(e.substring(cut + 1));
                    int id = v >>> 16;
                    int meta;
                    if (id != 0) {
                        meta = v & 0xFFFF;
                    } else {
                        id = v >>> 4;
                        meta = v & 0xF;
                    }
                    FALLBACK.put(e.substring(0, cut), (id << 4) | meta);
                } catch (NumberFormatException ignored) {
                }
            }
        } catch (Throwable t) {
            System.err.println("[DogeHax] resolver fallback table init failed: " + t);
        }
        try {
            String[] names = ModernItemCatalog.NAMES;
            String[] labels = ModernItemCatalog.LABELS;
            for (int i = 0; i < names.length; i++) {
                String label = i < labels.length && labels[i] != null && !labels[i].isEmpty()
                        ? labels[i] : prettyLabel(names[i]);
                CLEAN_NAME.put(names[i], label);
            }
        } catch (Throwable t) {
            System.err.println("[DogeHax] resolver label init failed: " + t);
        }
    }

    public static String resolve(ItemStack stack) {
        if (stack == null || stack.func_190926_b()) {
            return null;
        }
        init();
        String name = ModernItems.toModernName(stack);
        if (name != null) {
            return name;
        }
        NBTTagCompound nbt = stack.getTagCompound();
        if (nbt == null || nbt.hasNoTags()) {
            return null;
        }
        try {
            // most NBT is enchantments or display text; only run the stage scan when a stage tag is really there
            boolean hasStage = false;
            for (String key : nbt.getKeySet()) {
                if (STAGE_INDEX.containsKey(key)) {
                    hasStage = true;
                    break;
                }
            }
            if (hasStage) for (String tag : STAGE_TAG_NAMES) {
                if (nbt.hasKey(tag, 99)) { // 99 = any numeric type
                    HashMap<Integer, String> map = STAGE_INDEX.get(tag);
                    if (map != null) {
                        String hit = map.get(nbt.getInteger(tag));
                        if (hit != null) {
                            return hit;
                        }
                    }
                }
            }
            if (nbt.hasKey("display", 10)) {
                NBTTagCompound display = nbt.getCompoundTag("display");
                if (display != null && display.hasKey("Name", 8)) {
                    String raw = display.getString("Name");
                    String normalized = normalize(raw);
                    String match = NAME_INDEX.get(normalized);
                    if (match != null && bareNameAllowed(stack, match)) {
                        return match;
                    }
                    String stripped = stripVersionToken(normalized);
                    if (stripped != null) {
                        match = NAME_INDEX.get(stripped);
                        if (match != null) {
                            return match; // a versioned name is always the via rename, so it needs no id gate
                        }
                    }
                }
            }
        } catch (Throwable t) {
        }
        return null;
    }

    public static ItemStack displayStack(ItemStack stack) {
        if (stack == null || stack.func_190926_b()) {
            return stack;
        }
        if (ModernItems.toModernName(stack) != null) {
            return stack;
        }
        String name = resolve(stack);
        if (name == null) {
            return stack;
        }
        ItemStack ph = ModernItems.createPlaceholderStack(name);
        if (ph == null) {
            return stack;
        }
        try {
            ph.func_190920_e(Math.max(1, Math.min(64, stack.func_190916_E())));
            if (stack.getItemDamage() > 0) {
                ph.setItemDamage(stack.getItemDamage());
            }
        } catch (Throwable ignored) {
        }
        return ph;
    }

    // A bare English name also matches an item a player renamed on a stock 1.12
    // server, so only accept it on the 1.12 item this modern item arrives as.
    private static boolean bareNameAllowed(ItemStack stack, String modernName) {
        Integer fb = FALLBACK.get(modernName);
        if (fb == null) {
            return true;
        }
        int raw = Item.getIdFromItem(stack.getItem());
        return (fb.intValue() >>> 4) == raw;
    }

    public static String cleanDisplayName(String modernName) {
        init();
        String label = CLEAN_NAME.get(modernName);
        return label != null ? label : prettyLabel(modernName);
    }

    public static int fallbackRawId(String modernName) {
        init();
        Integer v = FALLBACK.get(modernName);
        return v != null ? v.intValue() : -1;
    }

    public static boolean is(ItemStack stack, String modernName) {
        return modernName.equals(resolve(stack));
    }

    // true when the shown name is the via rename of the modern item, not a player's custom name
    public static boolean viaStyled(ItemStack stack) {
        if (stack == null || stack.func_190926_b()) {
            return false;
        }
        try {
            String modern = resolve(stack);
            if (modern == null) {
                return false;
            }
            NBTTagCompound nbt = stack.getTagCompound();
            if (nbt == null || !nbt.hasKey("display", 10)) {
                return true;
            }
            NBTTagCompound display = nbt.getCompoundTag("display");
            return display != null && display.hasKey("Name", 8)
                    && nameIsViaMarker(display.getString("Name"), modern);
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean nameIsViaMarker(String raw, String modernName) {
        if (raw == null || modernName == null) {
            return false;
        }
        init();
        String n = normalize(raw);
        if (n.isEmpty()) {
            return false;
        }
        String label = CLEAN_NAME.get(modernName);
        String want = normalize(label != null ? label : prettyLabel(modernName));
        if (want.isEmpty()) {
            return false;
        }
        if (n.equals(want)) {
            return true;
        }
        String stripped = stripVersionToken(n);
        return stripped != null && stripped.equals(want);
    }

    // "§f1.16 Netherite Sword" -> "netherite sword"; never returns null
    static String normalize(String s) {
        if (s == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(s.length());
        boolean lastSpace = true; // also strips leading spaces
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\u00a7') {
                i++;
                continue;
            }
            if (c == ' ' || c == '\t' || c == '\n' || c == '\r' || c == '\u00a0') {
                if (!lastSpace) {
                    sb.append(' ');
                    lastSpace = true;
                }
                continue;
            }
            sb.append(Character.toLowerCase(c));
            lastSpace = false;
        }
        return sb.toString().trim();
    }

    private static String stripVersionToken(String normalized) {
        int cut = normalized.indexOf(' ');
        if (cut <= 0) {
            return null;
        }
        String head = normalized.substring(0, cut);
        for (int i = 0; i < head.length(); i++) {
            char c = head.charAt(i);
            boolean ok = (c >= '0' && c <= '9') || c == '.';
            if (!ok) {
                return null;
            }
        }
        return normalized.substring(cut + 1);
    }

    static String prettyLabel(String name) {
        if (name == null || name.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder(name.length() + 4);
        boolean up = true;
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (c == '_' || c == '-') {
                sb.append(' ');
                up = true;
            } else {
                sb.append(up ? Character.toUpperCase(c) : c);
                up = false;
            }
        }
        return sb.toString();
    }
}
