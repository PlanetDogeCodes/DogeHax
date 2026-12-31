package dev.dogehax.worldsave;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

// Converts singleplayer worlds between the 1.12 save format and the vanilla 26.4
// format, in both directions. Unknown blocks become stone, unknown items air.
public final class Vanilla264Save {

    private Vanilla264Save() {}

    public static final int DATA_VERSION = Maps264.DATA_VERSION_264;
    public static final String VERSION_NAME = Maps264.VERSION_NAME_264;

    public static NBTTagCompound exportChunk(NBTTagCompound one12, short[][] belowZero) {
        NBTTagCompound level = one12.getCompoundTag("Level");
        int cx = level.getInteger("xPos");
        int cz = level.getInteger("zPos");

        NBTTagCompound out = new NBTTagCompound();
        out.setInteger("DataVersion", DATA_VERSION);
        out.setInteger("xPos", cx);
        out.setInteger("zPos", cz);
        // yPos is the lowest section written: -4 with a below-zero layer, otherwise 0
        boolean hasBelowZero = false;
        for (int s = 0; belowZero != null && s < belowZero.length; s++) {
            if (belowZero[s] != null) {
                hasBelowZero = true;
            }
        }
        out.setInteger("yPos", hasBelowZero ? -4 : 0);
        out.setLong("LastUpdate", level.getLong("LastUpdate"));
        out.setLong("InhabitedTime", level.getLong("InhabitedTime"));
        out.setString("Status", "minecraft:full");

        NBTTagList sections = new NBTTagList();
        NBTTagList blockEntities = new NBTTagList();
        NBTTagList entities = new NBTTagList();

        Map<Long, Integer> anchors = readAnchorTag(level.getCompoundTag("dogehax:anchors"));
        byte[] biomes = level.hasKey("Biomes", 7) ? level.getByteArray("Biomes") : null;

        NBTTagList old = level.getTagList("Sections", 10);
        for (int i = 0; i < old.tagCount(); i++) {
            NBTTagCompound s = old.getCompoundTagAt(i);
            byte y = s.getByte("Y");
            byte[] blocks = s.getByteArray("Blocks");
            byte[] data = s.getByteArray("Data");
            if (data == null || data.length < 2048) data = new byte[2048];
            if (blocks == null || blocks.length < 4096 || y < 0 || y > 15) {
                continue;
            }
            NBTTagCompound section = writeSection(y, blocks, data, null,
                            s.getByteArray("BlockLight"), s.getByteArray("SkyLight"),
                            anchors, cx, cz, biomes);
            if (section != null) {
                sections.appendTag(section);
            }
        }

        if (belowZero != null) {
            for (int s = 0; s < belowZero.length; s++) {
                short[] states = belowZero[s];
                if (states == null) {
                    continue;
                }
                NBTTagCompound section = writeSectionStates((byte) (s - 4), states);
                if (section != null) {
                    sections.appendTag(section);
                }
            }
        }

        NBTTagList tes = level.getTagList("TileEntities", 10);
        for (int i = 0; i < tes.tagCount(); i++) {
            NBTTagCompound te = tes.getCompoundTagAt(i);
            NBTTagCompound conv = exportBlockEntity(te);
            if (conv != null) {
                blockEntities.appendTag(conv);
            }
        }

        NBTTagList ents = level.getTagList("Entities", 10);
        for (int i = 0; i < ents.tagCount(); i++) {
            NBTTagCompound e = ents.getCompoundTagAt(i);
            NBTTagCompound conv = exportEntity(e);
            if (conv != null) {
                entities.appendTag(conv);
            }
        }

        out.setTag("sections", sections);
        out.setTag("block_entities", blockEntities);
        out.setTag("entities", entities);
        return out;
    }

    private static NBTTagCompound writeSection(byte y, byte[] blocks, byte[] data,
                    Map<Integer, String> remap, byte[] blockLight, byte[] skyLight,
                    Map<Long, Integer> anchors, int cx, int cz, byte[] biomes) {
        List<String> paletteList = new ArrayList<>();
        Map<String, Integer> paletteIdx = new HashMap<>();
        int[] indices = new int[4096];
        int baseX = cx << 4, baseZ = cz << 4, baseY = y << 4;
        for (int j = 0; j < 4096; j++) {
            int bid = blocks[j] & 0xFF;
            int meta = ((j & 1) == 0 ? (data[j >> 1] & 0x0F) : (data[j >> 1] >> 4) & 0x0F);
            int lx = j & 15, lz = (j >> 4) & 15, ly = j >> 8;
            Integer anchorCharges = anchors != null
                            ? anchors.get(((long) ((baseX + lx) & 0x3FFFFFF)) << 38
                            | ((long) ((baseZ + lz) & 0x3FFFFFF)) << 12 | ((baseY + ly) & 0xFFFL)) : null;
            String name;
            if (anchorCharges != null) {
                name = "minecraft:respawn_anchor[charges=" + anchorCharges + "]";
            } else {
                int key = bid << 4 | meta;
                if (remap != null) {
                    String mapped = remap.get(key);
                    name = mapped != null ? mapped : modernBlock(bid, meta);
                } else {
                    name = modernBlock(bid, meta);
                }
            }
            Integer idx = paletteIdx.get(name);
            if (idx == null) {
                idx = paletteList.size();
                paletteList.add(name);
                paletteIdx.put(name, idx);
            }
            indices[j] = idx;
        }
        if (paletteList.size() == 1 && "minecraft:air".equals(paletteList.get(0))) {
            return null;
        }
        return finishSection(y, paletteList, indices, blockLight, skyLight, biomes);
    }

    private static NBTTagCompound writeSectionStates(byte y, short[] states) {
        List<String> paletteList = new ArrayList<>();
        Map<String, Integer> paletteIdx = new HashMap<>();
        int[] indices = new int[4096];
        boolean any = false;
        for (int j = 0; j < 4096; j++) {
            int packed = states[j] & 0xFFFF; // id | meta<<12, full 12-bit id
            String name;
            if (packed == 0) {
                name = "minecraft:air";
            } else {
                any = true;
                int bid = packed & 4095;
                int meta = (packed >> 12) & 0xF;
                String mapped = DEEPSLATE_MAP.get(bid << 4 | meta);
                if (mapped != null) {
                    name = mapped;
                } else {
                    name = modernBlock(bid, meta);
                }
            }
            Integer idx = paletteIdx.get(name);
            if (idx == null) {
                idx = paletteList.size();
                paletteList.add(name);
                paletteIdx.put(name, idx);
            }
            indices[j] = idx;
        }
        if (!any) {
            return null;
        }
        return finishSection(y, paletteList, indices, null, null, null);
    }

    private static Map<Long, Integer> readAnchorTag(NBTTagCompound doge) {
        Map<Long, Integer> out = new HashMap<>();
        if (doge == null || doge.hasNoTags()) {
            return out;
        }
        for (String key : doge.getKeySet()) {
            try {
                String[] xyz = key.split(",");
                if (xyz.length != 3) {
                    continue;
                }
                int x = Integer.parseInt(xyz[0].trim());
                int y = Integer.parseInt(xyz[1].trim());
                int z = Integer.parseInt(xyz[2].trim());
                int charges = Math.max(0, Math.min(4, doge.getInteger(key)));
                out.put(((long) (x & 0x3FFFFFF)) << 38 | ((long) (z & 0x3FFFFFF)) << 12
                                | (y & 0xFFFL), charges);
            } catch (Throwable ignored) {
            }
        }
        return out;
    }

    private static NBTTagCompound finishSection(byte y, List<String> paletteList,
                    int[] indices, byte[] blockLight, byte[] skyLight, byte[] biomes) {
        // over 256 entries vanilla switches to the direct palette of global state ids, so trim
        if (paletteList.size() > 256) {
            Map<String, Integer> remapIds = new HashMap<>();
            for (int j = 0, live = 0; j < paletteList.size(); j++) {
                remapIds.put(paletteList.get(j), Math.min(j, 255));
                if (j < 255) {
                    live = j;
                }
                if (j > 255) {
                    remapIds.put(paletteList.get(j), 255);
                }
            }
            List<String> trimmed = new ArrayList<>(paletteList.subList(0, Math.min(256, paletteList.size())));
            for (int j = 0; j < 4096; j++) {
                indices[j] = remapIds.get(paletteList.get(indices[j]));
            }
            paletteList.clear();
            paletteList.addAll(trimmed);
        }

        NBTTagCompound section = new NBTTagCompound();
        section.setByte("Y", y);

        NBTTagCompound blockStates = new NBTTagCompound();
        NBTTagList palette = new NBTTagList();
        Set<String> seen = new HashSet<>();
        for (String name : paletteList) {
            if (seen.add(name)) {
                NBTTagCompound entry = new NBTTagCompound();
                int bracket = name.indexOf('[');
                if (bracket > 0 && name.endsWith("]")) {
                    entry.setString("Name", name.substring(0, bracket));
                    NBTTagCompound props = new NBTTagCompound();
                    for (String kv : name.substring(bracket + 1, name.length() - 1).split(",")) {
                        int eq = kv.indexOf('=');
                        if (eq > 0) {
                            props.setString(kv.substring(0, eq), kv.substring(eq + 1));
                        }
                    }
                    entry.setTag("Properties", props);
                } else {
                    entry.setString("Name", name);
                }
                palette.appendTag(entry);
            }
        }
        blockStates.setTag("palette", palette);
        if (paletteList.size() > 1) {
            blockStates.setTag("data", packIndices(indices, paletteList.size()));
        }
        section.setTag("block_states", blockStates);

        NBTTagCompound biomesTag = new NBTTagCompound();
        NBTTagList biomePalette = new NBTTagList();
        List<String> biomeNames = new ArrayList<>();
        Map<String, Integer> biomeIdx = new HashMap<>();
        int[] biomeIndices = new int[64];
        for (int q = 0; q < 64; q++) {
            int qx = q & 3, qz = (q >> 2) & 3;
            int id112 = biomes != null && biomes.length == 256
                            ? (biomes[(qz * 4) * 16 + qx * 4] & 0xFF) : 1;
            String nm = Maps264.BIOME_NAME[id112];
            if (nm == null) {
                nm = "minecraft:plains";
            }
            Integer bx = biomeIdx.get(nm);
            if (bx == null) {
                bx = biomeNames.size();
                biomeNames.add(nm);
                biomeIdx.put(nm, bx);
            }
            for (int qy = 0; qy < 4; qy++) {
                biomeIndices[qy * 16 + qz * 4 + qx] = bx;
            }
        }
        for (String nm : biomeNames) {
            NBTTagCompound biomeEntry = new NBTTagCompound();
            biomeEntry.setString("Name", nm);
            biomePalette.appendTag(biomeEntry);
        }
        biomesTag.setTag("palette", biomePalette);
        if (biomeNames.size() > 1) {
            biomesTag.setTag("data", packIndices(biomeIndices, biomeNames.size()));
        }
        section.setTag("biomes", biomesTag);

        if (blockLight != null && blockLight.length == 2048) {
            section.setByteArray("BlockLight", blockLight);
        }
        if (skyLight != null && skyLight.length == 2048) {
            section.setByteArray("SkyLight", skyLight);
        }
        return section;
    }

    private static long[] packLongsFor(int bits, int[] indices, int count) {
        int perLong = 64 / bits;
        long[] out = new long[(count + perLong - 1) / perLong];
        for (int j = 0; j < count; j++) {
            int slot = j / perLong;
            out[slot] |= ((long) indices[j]) << ((j % perLong) * bits);
        }
        return out;
    }

    private static net.minecraft.nbt.NBTBase packIndices(int[] indices, int paletteSize) {
        int bits = Math.max(4, 32 - Integer.numberOfLeadingZeros(paletteSize - 1));
        if (bits > 8) {
            bits = 8;
        }
        long[] packed = packLongsFor(bits, indices, indices.length);
        return new net.minecraft.nbt.NBTTagLongArray(packed);
    }

    private static String modernBlock(int bid, int meta) {
        try {
            if (bid < 0 || bid > 255) {
                return "minecraft:stone";
            }
            if (bid == 0) {
                return "minecraft:air";
            }
            String m = null;
            if (meta != 0) {
                Map<Integer, String> t = Maps264.BLOCK_META.get(bid);
                if (t != null) {
                    m = t.get(meta);
                }
            }
            if (m == null) {
                m = Maps264.BLOCK_NAME[bid & 0xFF];
            }
            return m != null ? m : "minecraft:stone";
        } catch (Throwable t) {
            return "minecraft:stone";
        }
    }

    private static final Map<String, String> TE_MODERN = new HashMap<>();

    private static String modernTeId(String legacy) {
        if (legacy == null || legacy.isEmpty()) {
            return null;
        }
        if (TE_MODERN.isEmpty()) {
            TE_MODERN.put("Chest", "minecraft:chest");
            TE_MODERN.put("TrappedChest", "minecraft:trapped_chest");
            TE_MODERN.put("Furnace", "minecraft:furnace");
            TE_MODERN.put("Sign", "minecraft:sign");
            TE_MODERN.put("MobSpawner", "minecraft:mob_spawner");
            TE_MODERN.put("RecordPlayer", "minecraft:jukebox");
            TE_MODERN.put("DLDetector", "minecraft:daylight_detector");
            TE_MODERN.put("Trap", "minecraft:dispenser");
            TE_MODERN.put("Dropper", "minecraft:dropper");
            TE_MODERN.put("Hopper", "minecraft:hopper");
            TE_MODERN.put("Beacon", "minecraft:beacon");
            TE_MODERN.put("Skull", "minecraft:skull");
            TE_MODERN.put("Banner", "minecraft:banner");
            TE_MODERN.put("FlowerPot", "minecraft:flower_pot");
            TE_MODERN.put("Brewingstand", "minecraft:brewing_stand");
            TE_MODERN.put("EndGateway", "minecraft:end_gateway");
            TE_MODERN.put("EndPortal", "minecraft:end_portal");
            TE_MODERN.put("Comparator", "minecraft:comparator");
            TE_MODERN.put("Structure", "minecraft:structure_block");
            TE_MODERN.put("ShulkerBox", "minecraft:shulker_box");
        }
        String mapped = TE_MODERN.get(legacy);
        if (mapped != null) {
            return mapped;
        }
        if (legacy.indexOf(':') >= 0) {
            return legacy;
        }
        return "minecraft:" + legacy.toLowerCase(java.util.Locale.ROOT);
    }

    private static NBTTagCompound exportBlockEntity(NBTTagCompound te) {
        try {
            // modern has no noteblock block entity, so drop it
            if ("minecraft:noteblock".equals(te.getString("id"))) {
                return null;
            }
            NBTTagCompound out = new NBTTagCompound();
            String modern = modernTeId(te.getString("id"));
            out.setString("id", modern != null ? modern
                            : "minecraft:" + te.getString("id").toLowerCase(java.util.Locale.ROOT));
            out.setInteger("x", te.getInteger("x"));
            out.setInteger("y", te.getInteger("y"));
            out.setInteger("z", te.getInteger("z"));
            for (String key : te.getKeySet()) {
                if ("id".equals(key) || "x".equals(key) || "y".equals(key) || "z".equals(key)) {
                    continue;
                }
                net.minecraft.nbt.NBTBase tag = te.getTag(key);
                if (tag instanceof NBTTagList && "Items".equals(key)) {
                    out.setTag("Items", exportItemList((NBTTagList) tag));
                } else if ("RecordItem".equals(key)) {
                    NBTTagCompound itemField = exportItemField(tag);
                    if (itemField != null) {
                        out.setTag("RecordItem", itemField);
                    }
                } else if (tag != null) {
                    out.setTag(key, tag);
                }
            }
            return out;
        } catch (Throwable t) {
            return null;
        }
    }

    private static NBTTagList exportItemList(NBTTagList items) {
        NBTTagList out = new NBTTagList();
        for (int i = 0; i < items.tagCount(); i++) {
            NBTTagCompound conv = exportItem(items.getCompoundTagAt(i));
            if (conv != null) {
                out.appendTag(conv);
            }
        }
        return out;
    }

    // fixed-slot lists: an empty slot stays an empty compound so later items do not shift
    private static NBTTagList exportItemSlots(NBTTagList items) {
        NBTTagList out = new NBTTagList();
        for (int i = 0; i < items.tagCount(); i++) {
            NBTTagCompound raw = items.getCompoundTagAt(i);
            NBTTagCompound conv = exportItem(raw);
            if (conv != null) {
                out.appendTag(conv);
            } else if (isEmptyItem(raw)) {
                out.appendTag(new NBTTagCompound());
            }
        }
        return out;
    }

    private static boolean isEmptyItem(NBTTagCompound raw) {
        if (raw.getByte("Count") == 0 && !raw.hasKey("count")) {
            return true;
        }
        String idStr = raw.getString("id");
        if (idStr == null || idStr.isEmpty() || "minecraft:air".equals(idStr)) {
            return true;
        }
        try {
            return net.minecraft.item.Item.getByNameOrId(idStr) == null;
        } catch (Throwable t) {
            return true;
        }
    }

    private static NBTTagCompound exportItemField(net.minecraft.nbt.NBTBase tag) {
        if (!(tag instanceof NBTTagCompound)) {
            return null;
        }
        NBTTagCompound raw = (NBTTagCompound) tag;
        if (!raw.hasKey("id") || !raw.hasKey("Count") && !raw.hasKey("count")) {
            return null;
        }
        NBTTagCompound conv = exportItem(raw);
        return conv != null ? conv : (isEmptyItem(raw) ? new NBTTagCompound() : null);
    }

    public static NBTTagCompound exportItem(NBTTagCompound item) {
        try {
            String idStr = item.getString("id");
            int id = -1;
            if (idStr != null && !idStr.isEmpty()) {
                net.minecraft.item.Item resolved = net.minecraft.item.Item.getByNameOrId(idStr);
                if (resolved != null) {
                    id = net.minecraft.item.Item.getIdFromItem(resolved);
                }
            }
            if (id < 0) {
                return null;
            }
            int damage = item.getShort("Damage") & 0xFFFF;
            String modern = modernItem(id, damage, item);
            if (modern == null) {
                return null;
            }
            NBTTagCompound out = new NBTTagCompound();
            out.setString("id", modern);
            out.setInteger("count", Math.max(1, item.getByte("Count") & 0xFF));
            if (item.hasKey("Slot")) {
                out.setByte("Slot", item.getByte("Slot"));
            }
            NBTTagCompound components = null;
            // damage only on damageable items; other items use Damage for meta variants
            if (damage > 0 && isDamageableId(id)) {
                components = new NBTTagCompound();
                components.setInteger("minecraft:damage", damage);
            }
            NBTTagCompound carried = exportItemComponents(item.getCompoundTag("tag"));
            if (carried != null) {
                if (components == null) {
                    components = carried;
                } else {
                    for (String k : carried.getKeySet()) {
                        components.setTag(k, carried.getTag(k));
                    }
                }
            }
            if (components != null) {
                out.setTag("components", components);
            }
            return out;
        } catch (Throwable t) {
            return null;
        }
    }

    private static boolean isDamageableId(int id) {
        try {
            net.minecraft.item.Item it = id >= 0 ? net.minecraft.item.Item.getItemById(id) : null;
            return it != null && it.isDamageable();
        } catch (Throwable t) {
            return false;
        }
    }

    private static NBTTagCompound exportItemComponents(NBTTagCompound tag) {
        if (tag == null || tag.hasNoTags()) {
            return null;
        }
        NBTTagCompound out = null;
        NBTTagList ench = tag.getTagList("ench", 10);
        if (ench.tagCount() > 0) {
            NBTTagCompound enchantments = new NBTTagCompound();
            for (int i = 0; i < ench.tagCount(); i++) {
                NBTTagCompound e = ench.getCompoundTagAt(i);
                String name = MODERN_ENCHANTMENT.get(e.getInteger("id"));
                if (name != null) {
                    enchantments.setInteger(name, Math.max(1, e.getInteger("lvl")));
                }
            }
            if (!enchantments.hasNoTags()) {
                out = new NBTTagCompound();
                out.setTag("minecraft:enchantments", enchantments);
            }
        }
        NBTTagCompound display = tag.getCompoundTag("display");
        String custom = display.getString("Name");
        if (custom != null && !custom.isEmpty()) {
            if (out == null) {
                out = new NBTTagCompound();
            }
            out.setString("minecraft:custom_name", custom);
        }
        NBTTagList lore = display.getTagList("Lore", 8);
        if (lore.tagCount() > 0) {
            if (out == null) {
                out = new NBTTagCompound();
            }
            out.setTag("minecraft:lore", lore.copy());
        }
        NBTTagList stored = tag.getTagList("StoredEnchantments", 10);
        if (stored.tagCount() > 0) {
            NBTTagCompound storedOut = new NBTTagCompound();
            for (int i = 0; i < stored.tagCount(); i++) {
                NBTTagCompound e = stored.getCompoundTagAt(i);
                String name = MODERN_ENCHANTMENT.get(e.getInteger("id"));
                if (name != null) {
                    storedOut.setInteger(name, Math.max(1, e.getInteger("lvl")));
                }
            }
            if (!storedOut.hasNoTags()) {
                if (out == null) {
                    out = new NBTTagCompound();
                }
                out.setTag("minecraft:stored_enchantments", storedOut);
            }
        }
        if (tag.hasKey("Unbreakable", 1) && tag.getBoolean("Unbreakable")) {
            if (out == null) {
                out = new NBTTagCompound();
            }
            out.setTag("minecraft:unbreakable", new NBTTagCompound());
        }
        return out;
    }

    private static final Map<Integer, String> MODERN_ENCHANTMENT = new HashMap<>();

    static {
        MODERN_ENCHANTMENT.put(0, "minecraft:protection");
        MODERN_ENCHANTMENT.put(1, "minecraft:fire_protection");
        MODERN_ENCHANTMENT.put(2, "minecraft:feather_falling");
        MODERN_ENCHANTMENT.put(3, "minecraft:blast_protection");
        MODERN_ENCHANTMENT.put(4, "minecraft:projectile_protection");
        MODERN_ENCHANTMENT.put(5, "minecraft:respiration");
        MODERN_ENCHANTMENT.put(6, "minecraft:aqua_affinity");
        MODERN_ENCHANTMENT.put(7, "minecraft:thorns");
        MODERN_ENCHANTMENT.put(8, "minecraft:depth_strider");
        MODERN_ENCHANTMENT.put(9, "minecraft:frost_walker");
        MODERN_ENCHANTMENT.put(10, "minecraft:binding_curse");
        MODERN_ENCHANTMENT.put(16, "minecraft:sharpness");
        MODERN_ENCHANTMENT.put(17, "minecraft:smite");
        MODERN_ENCHANTMENT.put(18, "minecraft:bane_of_arthropods");
        MODERN_ENCHANTMENT.put(19, "minecraft:knockback");
        MODERN_ENCHANTMENT.put(20, "minecraft:fire_aspect");
        MODERN_ENCHANTMENT.put(21, "minecraft:looting");
        MODERN_ENCHANTMENT.put(22, "minecraft:sweeping_edge");
        MODERN_ENCHANTMENT.put(32, "minecraft:efficiency");
        MODERN_ENCHANTMENT.put(33, "minecraft:silk_touch");
        MODERN_ENCHANTMENT.put(34, "minecraft:unbreaking");
        MODERN_ENCHANTMENT.put(35, "minecraft:fortune");
        MODERN_ENCHANTMENT.put(48, "minecraft:power");
        MODERN_ENCHANTMENT.put(49, "minecraft:punch");
        MODERN_ENCHANTMENT.put(50, "minecraft:flame");
        MODERN_ENCHANTMENT.put(51, "minecraft:infinity");
        MODERN_ENCHANTMENT.put(61, "minecraft:luck_of_the_sea");
        MODERN_ENCHANTMENT.put(62, "minecraft:lure");
        MODERN_ENCHANTMENT.put(70, "minecraft:mending");
        MODERN_ENCHANTMENT.put(71, "minecraft:vanishing_curse");
    }

    private static String modernItem(int id, int damage, NBTTagCompound item) {
        try {
            net.minecraft.item.Item it = id >= 0 ? net.minecraft.item.Item.getItemById(id) : null;
            if (it != null) {
                Object name = net.minecraft.item.Item.REGISTRY.getNameForObject(it);
                if (name != null) {
                    String reg = name.toString();
                    if (reg.startsWith("minecraft:dogehax_")) {
                        return "minecraft:" + reg.substring("minecraft:dogehax_".length());
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        String m = null;
        if (damage != 0) {
            Map<Integer, String> t = Maps264.ITEM_META.get(id);
            if (t != null) {
                m = t.get(damage & 0xF);
            }
        }
        if (m == null && id < Maps264.ITEM_NAME.length) {
            m = Maps264.ITEM_NAME[id];
        }
        return m;
    }

    private static NBTTagCompound exportEntity(NBTTagCompound e) {
        try {
            String legacyId = e.getString("id");
            String modern = modernEntityId(legacyId);
            if (modern == null) {
                return null;
            }
            NBTTagCompound out = new NBTTagCompound();
            out.setString("id", modern);
            // modern entities carry one equipment compound instead of the ArmorItems/HandItems lists
            NBTTagCompound equipment = null;
            for (String key : e.getKeySet()) {
                if ("id".equals(key)) {
                    continue;
                }
                Object tag = e.getTag(key);
                if ("ArmorItems".equals(key) || "HandItems".equals(key)) {
                    NBTTagList slots = tag instanceof NBTTagList ? (NBTTagList) tag : null;
                    if (slots != null) {
                        if (equipment == null) {
                            equipment = new NBTTagCompound();
                        }
                        NBTTagCompound part = exportEquipment(slots, key.equals("HandItems"));
                        for (String k : part.getKeySet()) {
                            equipment.setTag(k, part.getTag(k));
                        }
                    }
                } else if ("Items".equals(key)) {
                    out.setTag(key, exportItemList((NBTTagList) tag));
                } else if ("Item".equals(key) || "ArmorItem".equals(key)) {
                    NBTTagCompound itemField = exportItemField((net.minecraft.nbt.NBTBase) tag);
                    if (itemField != null) {
                        out.setTag(key, itemField);
                    }
                } else if (tag != null) {
                    out.setTag(key, (net.minecraft.nbt.NBTBase) tag);
                }
            }
            if (equipment != null && !equipment.hasNoTags()) {
                out.setTag("equipment", equipment);
            }
            return out;
        } catch (Throwable t) {
            return null;
        }
    }

    private static NBTTagCompound exportEquipment(NBTTagList slots, boolean hands) {
        String[] names = hands
                        ? new String[] {"mainhand", "offhand"}
                        : new String[] {"feet", "legs", "chest", "head"};
        NBTTagCompound eq = new NBTTagCompound();
        for (int i = 0; i < slots.tagCount() && i < names.length; i++) {
            NBTTagCompound raw = slots.getCompoundTagAt(i);
            if (isEmptyItem(raw)) {
                continue;
            }
            NBTTagCompound conv = exportItem(raw);
            if (conv != null) {
                eq.setTag(names[i], conv);
            }
        }
        return eq;
    }

    private static String modernEntityId(String legacy) {
        if (legacy == null || legacy.isEmpty()) {
            return null;
        }
        try {
            String modern = REGKEY_ENTITY.get(legacy);
            if (modern != null) {
                return modern;
            }
            modern = LEGACY_ENTITY.get(legacy);
            if (modern != null) {
                return modern;
            }
            if (legacy.indexOf(':') >= 0) {
                return legacy;
            }
            Class<? extends net.minecraft.entity.Entity> cls =
                            net.minecraft.entity.EntityList.func_192839_a(legacy);
            if (cls == null) {
                return null;
            }
            Object key = net.minecraft.entity.EntityList.field_191308_b.getNameForObject(cls);
            if (key == null) {
                return null;
            }
            String k = key.toString();
            String m = REGKEY_ENTITY.get(k);
            return m != null ? m : k;
        } catch (Throwable t) {
            return null;
        }
    }

    private static final Map<String, String> LEGACY_ENTITY = new HashMap<>();

    static {
        LEGACY_ENTITY.put("XPOrb", "minecraft:experience_orb");
        LEGACY_ENTITY.put("FallingSand", "minecraft:falling_block");
        LEGACY_ENTITY.put("PrimedTnt", "minecraft:tnt");
        LEGACY_ENTITY.put("ItemFrame", "minecraft:item_frame");
        LEGACY_ENTITY.put("PigZombie", "minecraft:zombified_piglin");
        LEGACY_ENTITY.put("LavaSlime", "minecraft:magma_cube");
        LEGACY_ENTITY.put("Ozelot", "minecraft:ocelot");
        LEGACY_ENTITY.put("MushroomCow", "minecraft:mooshroom");
        LEGACY_ENTITY.put("VillagerGolem", "minecraft:iron_golem");
        LEGACY_ENTITY.put("SnowMan", "minecraft:snow_golem");
        LEGACY_ENTITY.put("WitherBoss", "minecraft:wither");
        LEGACY_ENTITY.put("EnderCrystal", "minecraft:end_crystal");
        LEGACY_ENTITY.put("EyeOfEnderSignal", "minecraft:eye_of_ender");
        LEGACY_ENTITY.put("ThrownEnderpearl", "minecraft:ender_pearl");
        LEGACY_ENTITY.put("ThrownPotion", "minecraft:splash_potion");
        LEGACY_ENTITY.put("ThrownExpBottle", "minecraft:experience_bottle");
        LEGACY_ENTITY.put("WitherSkull", "minecraft:wither_skull");
        LEGACY_ENTITY.put("FireworksRocketEntity", "minecraft:firework_rocket");
        LEGACY_ENTITY.put("MinecartRideable", "minecraft:minecart");
        LEGACY_ENTITY.put("MinecartChest", "minecraft:chest_minecart");
        LEGACY_ENTITY.put("MinecartFurnace", "minecraft:furnace_minecart");
        LEGACY_ENTITY.put("MinecartTNT", "minecraft:tnt_minecart");
        LEGACY_ENTITY.put("MinecartSpawner", "minecraft:spawner_minecart");
        LEGACY_ENTITY.put("MinecartHopper", "minecraft:hopper_minecart");
        LEGACY_ENTITY.put("MinecartCommandBlock", "minecraft:command_block_minecart");
        LEGACY_ENTITY.put("EntityHorse", "minecraft:horse");
        LEGACY_ENTITY.put("SkeletonHorse", "minecraft:skeleton_horse");
        LEGACY_ENTITY.put("ZombieHorse", "minecraft:zombie_horse");
        LEGACY_ENTITY.put("ElderGuardian", "minecraft:elder_guardian");
        LEGACY_ENTITY.put("EvocationIllager", "minecraft:evoker");
        LEGACY_ENTITY.put("VindicationIllager", "minecraft:vindicator");
        LEGACY_ENTITY.put("IllusionIllager", "minecraft:illusioner");
        LEGACY_ENTITY.put("CaveSpider", "minecraft:cave_spider");
        LEGACY_ENTITY.put("PolarBear", "minecraft:polar_bear");
        LEGACY_ENTITY.put("SmallFireball", "minecraft:small_fireball");
        LEGACY_ENTITY.put("DragonFireball", "minecraft:dragon_fireball");
        LEGACY_ENTITY.put("ShulkerBullet", "minecraft:shulker_bullet");
        LEGACY_ENTITY.put("LlamaSpit", "minecraft:llama_spit");
        LEGACY_ENTITY.put("EvocationFangs", "minecraft:evoker_fangs");
        LEGACY_ENTITY.put("LeashKnot", "minecraft:leash_knot");
        LEGACY_ENTITY.put("AreaEffectCloud", "minecraft:area_effect_cloud");
        LEGACY_ENTITY.put("LightningBolt", "minecraft:lightning_bolt");
        LEGACY_ENTITY.put("ZombieVillager", "minecraft:zombie_villager");
        LEGACY_ENTITY.put("dogehax_wind_charge", "minecraft:wind_charge");
    }

    private static final Map<String, String> MODERN_ENTITY_KEY_FIX = new HashMap<>();

    static {
        MODERN_ENTITY_KEY_FIX.put("minecraft:experience_orb", "minecraft:xp_orb");
        MODERN_ENTITY_KEY_FIX.put("minecraft:eye_of_ender", "minecraft:eye_of_ender_signal");
        MODERN_ENTITY_KEY_FIX.put("minecraft:experience_bottle", "minecraft:xp_bottle");
        MODERN_ENTITY_KEY_FIX.put("minecraft:firework_rocket", "minecraft:fireworks_rocket");
        MODERN_ENTITY_KEY_FIX.put("minecraft:end_crystal", "minecraft:ender_crystal");
        MODERN_ENTITY_KEY_FIX.put("minecraft:snow_golem", "minecraft:snowman");
        MODERN_ENTITY_KEY_FIX.put("minecraft:zombified_piglin", "minecraft:zombie_pigman");
        MODERN_ENTITY_KEY_FIX.put("minecraft:evoker", "minecraft:evocation_illager");
        MODERN_ENTITY_KEY_FIX.put("minecraft:vindicator", "minecraft:vindication_illager");
        MODERN_ENTITY_KEY_FIX.put("minecraft:illusioner", "minecraft:illusion_illager");
        MODERN_ENTITY_KEY_FIX.put("minecraft:evoker_fangs", "minecraft:evocation_fangs");
        MODERN_ENTITY_KEY_FIX.put("minecraft:command_block_minecart", "minecraft:commandblock_minecart");
        MODERN_ENTITY_KEY_FIX.put("minecraft:splash_potion", "minecraft:potion");
        MODERN_ENTITY_KEY_FIX.put("minecraft:falling_block", "minecraft:falling_block");
        MODERN_ENTITY_KEY_FIX.put("minecraft:wind_charge", "minecraft:dogehax_wind_charge");
        MODERN_ENTITY_KEY_FIX.put("minecraft:oak_boat", "minecraft:boat");
        MODERN_ENTITY_KEY_FIX.put("minecraft:spruce_boat", "minecraft:boat");
        MODERN_ENTITY_KEY_FIX.put("minecraft:birch_boat", "minecraft:boat");
        MODERN_ENTITY_KEY_FIX.put("minecraft:jungle_boat", "minecraft:boat");
        MODERN_ENTITY_KEY_FIX.put("minecraft:acacia_boat", "minecraft:boat");
        MODERN_ENTITY_KEY_FIX.put("minecraft:dark_oak_boat", "minecraft:boat");
        MODERN_ENTITY_KEY_FIX.put("minecraft:mangrove_boat", "minecraft:boat");
        MODERN_ENTITY_KEY_FIX.put("minecraft:cherry_boat", "minecraft:boat");
        MODERN_ENTITY_KEY_FIX.put("minecraft:bamboo_raft", "minecraft:boat");
        MODERN_ENTITY_KEY_FIX.put("minecraft:chest_boat", "minecraft:boat");
        MODERN_ENTITY_KEY_FIX.put("minecraft:iron_golem", "minecraft:villager_golem");
    }

    private static final Map<String, String> REGKEY_ENTITY = new HashMap<>();

    static {
        for (Map.Entry<String, String> e : MODERN_ENTITY_KEY_FIX.entrySet()) {
            REGKEY_ENTITY.put(e.getValue(), e.getKey());
        }
        REGKEY_ENTITY.remove("minecraft:falling_block");
        // the reverse loop above would keep an arbitrary boat variant; the plain boat is oak_boat
        REGKEY_ENTITY.put("minecraft:boat", "minecraft:oak_boat");
    }

    public static byte[] exportLevelDat(NBTTagCompound levelDat) throws java.io.IOException {
        NBTTagCompound data = levelDat.getCompoundTag("Data");

        NBTTagCompound out = new NBTTagCompound();
        NBTTagCompound d = new NBTTagCompound();
        out.setTag("Data", d);
        // the modern loader picks its datafix path from the ROOT DataVersion
        out.setInteger("DataVersion", DATA_VERSION);

        d.setInteger("version", 19133);
        d.setInteger("DataVersion", DATA_VERSION);
        NBTTagCompound version = new NBTTagCompound();
        version.setString("Name", VERSION_NAME);
        version.setInteger("Id", DATA_VERSION);
        version.setBoolean("Snapshot", false);
        version.setString("Series", "main");
        d.setTag("Version", version);

        for (String key : new String[] {"LevelName", "GameType", "Difficulty", "DifficultyLocked",
                        "Time", "DayTime", "LastPlayed", "SizeOnDisk", "SpawnX", "SpawnY", "SpawnZ",
                        "SpawnAngle", "thundering", "thunderTime", "raining", "rainTime",
                        "clearWeatherTime", "initialized", "allowCommands", "hardcore",
                        "BorderCenterX", "BorderCenterZ", "BorderSize", "BorderSafeZone",
                        "BorderWarningBlocks", "BorderWarningTime", "BorderSizeLerpTarget",
                        "BorderSizeLerpTime", "BorderDamagePerBlock", "GameRules", "MapFeatures"}) {
            if (data.hasKey(key)) {
                d.setTag(key, data.getTag(key));
            }
        }

        long seed = data.hasKey("RandomSeed") ? data.getLong("RandomSeed") : 0L;
        NBTTagCompound wgs = new NBTTagCompound();
        wgs.setLong("seed", seed);
        wgs.setBoolean("generate_features", data.hasKey("MapFeatures") ? data.getBoolean("MapFeatures") : true);
        wgs.setBoolean("bonus_chest", false);
        NBTTagCompound dimensions = new NBTTagCompound();
        dimensions.setTag("minecraft:overworld", dimensionType("minecraft:overworld",
                        noiseGenerator("minecraft:overworld", "minecraft:plains", seed)));
        dimensions.setTag("minecraft:the_nether", dimensionType("minecraft:the_nether",
                        noiseGenerator("minecraft:nether", "minecraft:nether_wastes", seed)));
        dimensions.setTag("minecraft:the_end", dimensionType("minecraft:the_end",
                        noiseGenerator("minecraft:end", "minecraft:the_end", seed)));
        wgs.setTag("dimensions", dimensions);
        d.setTag("WorldGenSettings", wgs);

        if (data.hasKey("Player", 10)) {
            NBTTagCompound player = data.getCompoundTag("Player");
            NBTTagCompound playerOut = new NBTTagCompound();
            // modern moves armor and offhand out of Inventory into an equipment compound
            NBTTagCompound equipment = new NBTTagCompound();
            NBTTagList inventory = exportItemList(player.getTagList("Inventory", 10));
            for (int i = 0; i < inventory.tagCount(); i++) {
                NBTTagCompound entry = inventory.getCompoundTagAt(i);
                int slot = entry.hasKey("Slot") ? (entry.getByte("Slot") & 0xFF) : -1;
                String eqName = slot == 100 ? "feet" : slot == 101 ? "legs"
                                : slot == 102 ? "chest" : slot == 103 ? "head"
                                : slot == 150 ? "offhand" : null; // -106 & 0xFF = 150
                if (eqName != null) {
                    NBTTagCompound eqItem = new NBTTagCompound();
                    for (String k : entry.getKeySet()) {
                        if (!"Slot".equals(k)) {
                            eqItem.setTag(k, entry.getTag(k));
                        }
                    }
                    equipment.setTag(eqName, eqItem);
                }
            }
            if (!equipment.hasNoTags()) {
                playerOut.setTag("equipment", equipment);
            }
            NBTTagList inventoryOut = new NBTTagList();
            for (int i = 0; i < inventory.tagCount(); i++) {
                NBTTagCompound entry = inventory.getCompoundTagAt(i);
                int slot = entry.hasKey("Slot") ? (entry.getByte("Slot") & 0xFF) : -1;
                if (slot == 100 || slot == 101 || slot == 102 || slot == 103 || slot == 150) {
                    continue;
                }
                inventoryOut.appendTag(entry);
            }
            playerOut.setTag("Inventory", inventoryOut);
            for (String key : player.getKeySet()) {
                if ("Inventory".equals(key) || "EnderItems".equals(key) || "Dimension".equals(key)) {
                    continue;
                }
                net.minecraft.nbt.NBTBase tag = player.getTag(key);
                if (tag != null) {
                    playerOut.setTag(key, tag);
                }
            }
            if (player.hasKey("EnderItems", 9)) {
                playerOut.setTag("EnderItems",
                                exportItemList(player.getTagList("EnderItems", 10)));
            }
            int dim = player.hasKey("Dimension", 3) ? player.getInteger("Dimension") : 0;
            playerOut.setString("Dimension", dim == -1 ? "minecraft:the_nether"
                            : dim == 1 ? "minecraft:the_end" : "minecraft:overworld");
            d.setTag("Player", playerOut);
        }

        java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
        net.minecraft.nbt.CompressedStreamTools.writeCompressed(out, bo);
        return bo.toByteArray();
    }

    private static NBTTagCompound dimensionType(String type, NBTTagCompound generator) {
        NBTTagCompound dim = new NBTTagCompound();
        dim.setString("type", type);
        dim.setTag("generator", generator);
        return dim;
    }

    private static NBTTagCompound noiseGenerator(String settings, String biome, long seed) {
        NBTTagCompound gen = new NBTTagCompound();
        gen.setString("type", "minecraft:noise");
        gen.setString("settings", settings);
        NBTTagCompound bs = new NBTTagCompound();
        bs.setString("type", "minecraft:fixed");
        bs.setString("biome", biome);
        gen.setTag("biome_source", bs);
        gen.setLong("seed", seed);
        return gen;
    }

    public static NBTTagCompound importLevelDat(NBTTagCompound levelDat) {
        NBTTagCompound data = levelDat.getCompoundTag("Data");
        if (data.hasKey("Player", 10)) {
            NBTTagCompound player = data.getCompoundTag("Player");
            NBTTagCompound playerOut = new NBTTagCompound();
            NBTTagList inventory = importItemList(player.getTagList("Inventory", 10));
            NBTTagCompound equipment = player.getCompoundTag("equipment");
            if (equipment != null && !equipment.hasNoTags()) {
                String[][] eq = {{"feet", "100"}, {"legs", "101"}, {"chest", "102"},
                                {"head", "103"}, {"offhand", "-106"}};
                for (String[] pair : eq) {
                    if (equipment.hasKey(pair[0], 10)) {
                        NBTTagCompound conv = importItem(equipment.getCompoundTag(pair[0]));
                        if (conv != null) {
                            conv.setByte("Slot", (byte) Integer.parseInt(pair[1]));
                            inventory.appendTag(conv);
                        }
                    }
                }
            }
            playerOut.setTag("Inventory", inventory);
            if (player.hasKey("EnderItems", 9)) {
                playerOut.setTag("EnderItems",
                                importItemList(player.getTagList("EnderItems", 10)));
            }
            for (String key : player.getKeySet()) {
                if ("Inventory".equals(key) || "EnderItems".equals(key)
                                || "equipment".equals(key) || "Dimension".equals(key)) {
                    continue;
                }
                net.minecraft.nbt.NBTBase tag = player.getTag(key);
                if (tag != null) {
                    playerOut.setTag(key, tag);
                }
            }
            String dimStr = player.hasKey("Dimension", 8) ? player.getString("Dimension") : "";
            playerOut.setInteger("Dimension", dimStr.endsWith("the_nether") ? -1
                            : dimStr.endsWith("the_end") ? 1 : 0);
            data.setTag("Player", playerOut);
        }
        data.setInteger("version", 19133);
        data.setInteger("DataVersion", 1343);
        NBTTagCompound version = new NBTTagCompound();
        version.setString("Name", "1.12.2");
        data.setTag("Version", version);
        if (data.hasKey("WorldGenSettings", 10)) {
            NBTTagCompound wgs = data.getCompoundTag("WorldGenSettings");
            if (wgs.hasKey("seed")) {
                data.setLong("RandomSeed", wgs.getLong("seed"));
            }
            data.removeTag("WorldGenSettings");
        }
        return levelDat;
    }

    public static NBTTagCompound importChunk(NBTTagCompound modern) {
        int cx = modern.getInteger("xPos");
        int cz = modern.getInteger("zPos");

        NBTTagCompound level = new NBTTagCompound();
        level.setInteger("xPos", cx);
        level.setInteger("zPos", cz);
        level.setLong("LastUpdate", modern.getLong("LastUpdate"));
        level.setBoolean("TerrainPopulated", true);
        level.setBoolean("LightPopulated", true);

        NBTTagCompound belowZeroOut = null;
        NBTTagList sectionsOut = new NBTTagList();
        NBTTagList tileEntities = new NBTTagList();
        NBTTagList entitiesOut = new NBTTagList();
        Map<String, Integer> anchorsOut = new HashMap<>();
        byte[] biomesOut = null;

        NBTTagList sections = modern.getTagList("sections", 10);
        for (int i = 0; i < sections.tagCount(); i++) {
            NBTTagCompound s = sections.getCompoundTagAt(i);
            int y = s.getByte("Y");
            if (y > 15) {
                // 1.12 sections only go up to 15: drop anything above
                continue;
            }
            NBTTagCompound blockStates = s.getCompoundTag("block_states");
            NBTTagList palette = blockStates.getTagList("palette", 10);
            if (palette.tagCount() == 0 && blockStates.hasKey("data")) {
                // an empty palette with data is the direct palette of global state ids: drop it
                continue;
            }
            int[] indices = decodeIndices(blockStates, palette.tagCount());
            if (indices == null && palette.tagCount() == 1) {
                indices = new int[4096];
            }
            if (indices == null) {
                continue;
            }

            if (y < 0) {
                if (belowZeroOut == null) {
                    belowZeroOut = new NBTTagCompound();
                }
                belowZeroOut.setByteArray("s" + y, rle(fromPalette(indices, palette, true)));
                continue;
            }

            byte[] blocks = new byte[4096];
            byte[] data = new byte[2048];
            for (int j = 0; j < 4096; j++) {
                int idx = indices[j];
                NBTTagCompound entry = idx < palette.tagCount()
                                ? palette.getCompoundTagAt(idx) : null;
                int stateId = entry != null ? state112For(entry) : 0;
                if (entry != null && "minecraft:respawn_anchor".equals(entry.getString("Name"))) {
                    // a respawn anchor becomes obsidian (49) plus a dogehax:anchors entry
                    stateId = 49;
                    int wx = cx * 16 + (j & 15);
                    int wy = y * 16 + (j >> 8);
                    int wz = cz * 16 + ((j >> 4) & 15);
                    int charges = entry.getCompoundTag("Properties").getInteger("charges");
                    anchorsOut.put(wx + "," + wy + "," + wz, Math.max(0, Math.min(4, charges)));
                }
                blocks[j] = (byte) (stateId & 0xFF);
                int meta = (stateId >> 12) & 0x0F;
                if ((j & 1) == 0) {
                    data[j >> 1] = (byte) (meta & 0x0F);
                } else {
                    data[j >> 1] |= (byte) ((meta & 0x0F) << 4);
                }
            }

            NBTTagCompound section = new NBTTagCompound();
            section.setByte("Y", (byte) y);
            section.setByteArray("Blocks", blocks);
            section.setByteArray("Data", data);
            section.setByteArray("BlockLight", s.hasKey("BlockLight") ? s.getByteArray("BlockLight")
                            : new byte[2048]);
            section.setByteArray("SkyLight", s.hasKey("SkyLight") ? s.getByteArray("SkyLight")
                            : new byte[2048]);
            sectionsOut.appendTag(section);

            if (biomesOut == null) {
                biomesOut = importSectionBiomes(s);
            }
        }

        NBTTagList bes = modern.getTagList("block_entities", 10);
        for (int i = 0; i < bes.tagCount(); i++) {
            NBTTagCompound be = bes.getCompoundTagAt(i);
            if (be.getInteger("y") < 0) {
                continue;
            }
            NBTTagCompound conv = importBlockEntity(be);
            if (conv != null) {
                tileEntities.appendTag(conv);
            }
        }
        NBTTagList ents = modern.getTagList("entities", 10);
        for (int i = 0; i < ents.tagCount(); i++) {
            NBTTagCompound conv = importEntity(ents.getCompoundTagAt(i));
            if (conv != null) {
                entitiesOut.appendTag(conv);
            }
        }

        if (belowZeroOut != null) {
            level.setTag("dogehax:below_zero", belowZeroOut);
        }
        if (!anchorsOut.isEmpty()) {
            NBTTagCompound anchors = new NBTTagCompound();
            for (Map.Entry<String, Integer> e : anchorsOut.entrySet()) {
                anchors.setInteger(e.getKey(), e.getValue());
            }
            level.setTag("dogehax:anchors", anchors);
        }
        if (biomesOut != null) {
            level.setByteArray("Biomes", biomesOut);
        }
        level.setTag("Sections", sectionsOut);
        level.setTag("TileEntities", tileEntities);
        level.setTag("Entities", entitiesOut);
        level.setIntArray("HeightMap", synthesizeHeightmap(sectionsOut));

        NBTTagCompound out = new NBTTagCompound();
        out.setTag("Level", level);
        return out;
    }

    private static byte[] importSectionBiomes(NBTTagCompound s) {
        try {
            NBTTagCompound biomes = s.getCompoundTag("biomes");
            NBTTagList palette = biomes.getTagList("palette", 10);
            if (palette.tagCount() == 0) {
                return null;
            }
            int[] idx = decodeIndices(biomes, palette.tagCount());
            if (idx == null) {
                idx = new int[64];
            }
            byte[] out = new byte[256];
            for (int q = 0; q < 64; q++) {
                int qx = q & 3, qz = (q >> 2) & 3;
                int i = idx[qz * 4 + qx]; // y-layer 0 (y-independent grid)
                NBTTagCompound entry = i < palette.tagCount() ? palette.getCompoundTagAt(i) : null;
                if (entry == null) {
                    continue;
                }
                Integer id112 = Maps264.BIOME_TO_112.get(entry.getString("Name"));
                if (id112 != null) {
                    for (int fx = 0; fx < 4; fx++) {
                        for (int fz = 0; fz < 4; fz++) {
                            out[(qz * 4 + fz) * 16 + qx * 4 + fx] = (byte) (int) id112;
                        }
                    }
                }
            }
            return out;
        } catch (Throwable t) {
            return null;
        }
    }

    // 1.12 loads an absent HeightMap as all zeros
    private static int[] synthesizeHeightmap(NBTTagList sections) {
        int[] out = new int[256];
        for (int i = 0; i < sections.tagCount(); i++) {
            NBTTagCompound s = sections.getCompoundTagAt(i);
            int y = s.getByte("Y") & 0xFF;
            byte[] blocks = s.getByteArray("Blocks");
            if (blocks == null || blocks.length < 4096) {
                continue;
            }
            for (int j = 0; j < 4096; j++) {
                if (blocks[j] != 0) {
                    int x = j & 15, z = (j >> 4) & 15, ly = j >> 8;
                    int h = (y << 4) + ly + 1;
                    if (h > out[z * 16 + x]) {
                        out[z * 16 + x] = h;
                    }
                }
            }
        }
        return out;
    }

    private static int[] decodeIndices(NBTTagCompound blockStates, int paletteSize) {
        long[] packed = null;
        net.minecraft.nbt.NBTBase dataTag = blockStates.getTag("data");
        if (dataTag instanceof net.minecraft.nbt.NBTTagLongArray) {
            packed = ((net.minecraft.nbt.NBTTagLongArray) dataTag).getLongArray();
        } else if (dataTag instanceof NBTTagList) {
            NBTTagList data = (NBTTagList) dataTag;
            if (data.tagCount() > 0) {
                packed = new long[data.tagCount()];
                for (int i = 0; i < data.tagCount(); i++) {
                    packed[i] = ((net.minecraft.nbt.NBTTagLong) data.get(i)).getLong();
                }
            }
        }
        if (packed == null || packed.length == 0) {
            return null;
        }
        int bits = Math.max(4, 32 - Integer.numberOfLeadingZeros(Math.max(1, paletteSize - 1)));
        int perLong = 64 / bits;
        int[] out = new int[4096];
        for (int j = 0; j < 4096; j++) {
            int slot = j / perLong;
            if (slot >= packed.length) {
                out[j] = 0;
                continue;
            }
            long v = packed[slot];
            out[j] = (int) ((v >>> ((j % perLong) * bits)) & ((1L << bits) - 1));
        }
        return out;
    }

    private static short[] fromPalette(int[] indices, NBTTagList palette, boolean deepslate) {
        short[] states = new short[4096];
        for (int j = 0; j < 4096; j++) {
            int idx = indices[j];
            NBTTagCompound entry = idx < palette.tagCount() ? palette.getCompoundTagAt(idx) : null;
            states[j] = (short) state112For(entry);
        }
        return states;
    }

    private static int state112For(NBTTagCompound entry) {
        if (entry == null) {
            return 0;
        }
        String name = entry.getString("Name");
        Integer packed = Maps264.BLOCK_TO_112.get(name);
        if (packed != null) {
            int blockId = packed >> 16;
            int meta = packed & 0xFFFF;
            return blockId | (meta << 12);
        }
        // the anchor substitute is obsidian (49)
        if ("minecraft:respawn_anchor".equals(name)) {
            return 49;
        }
        // deepslate-family blocks -> the matching 1.12 stone-family block
        if (name.contains("deepslate")) {
            if (name.contains("diamond")) {
                return 56 | 0;
            }
            if (name.contains("gold")) {
                return 14;
            }
            if (name.contains("redstone")) {
                return 73;
            }
            if (name.contains("lapis")) {
                return 21;
            }
            if (name.contains("emerald")) {
                return 129;
            }
            if (name.contains("coal")) {
                return 16;
            }
            if (name.contains("iron")) {
                return 15;
            }
            if (name.contains("copper")) {
                return 15;
            }
            if (name.contains("bedrock")) {
                return 7;
            }
            return 1;
        }
        return 0; // unknown modern block: air, never stone (mobs can spawn otherwise)
    }

    private static NBTTagCompound importBlockEntity(NBTTagCompound be) {
        try {
            NBTTagCompound out = new NBTTagCompound();
            String id = be.getString("id");
            if (id.startsWith("minecraft:minecraft:")) {
                id = id.substring("minecraft:".length());
            }
            String key = TE_MODERN_TO_KEY.get(id);
            out.setString("id", key != null ? key : id);
            out.setInteger("x", be.getInteger("x"));
            out.setInteger("y", be.getInteger("y"));
            out.setInteger("z", be.getInteger("z"));
            for (String k : be.getKeySet()) {
                if ("id".equals(k) || "x".equals(k) || "y".equals(k) || "z".equals(k)) {
                    continue;
                }
                if ("Items".equals(k)) {
                    out.setTag("Items", importItemList(be.getTagList("Items", 10)));
                } else {
                    net.minecraft.nbt.NBTBase tag = be.getTag(k);
                    if (tag != null) {
                        out.setTag(k, tag);
                    }
                }
            }
            return out;
        } catch (Throwable t) {
            return null;
        }
    }

    private static final Map<String, String> TE_MODERN_TO_KEY = new HashMap<>();

    static {
        TE_MODERN_TO_KEY.put("minecraft:spawner", "minecraft:mob_spawner");
        TE_MODERN_TO_KEY.put("minecraft:trapped_chest", "minecraft:chest"); // flagged by the block
        TE_MODERN_TO_KEY.put("minecraft:piston", "minecraft:piston");
    }

    private static NBTTagCompound importEntity(NBTTagCompound e) {
        try {
            String modernId = e.getString("id");
            String legacy = legacyEntityId(modernId);
            if (legacy == null) {
                return null;
            }
            NBTTagCompound out = new NBTTagCompound();
            out.setString("id", legacy);
            NBTTagCompound equipment = e.getCompoundTag("equipment");
            boolean hasEquipment = equipment != null && !equipment.hasNoTags();
            for (String key : e.getKeySet()) {
                if ("id".equals(key) || "equipment".equals(key)) {
                    continue;
                }
                if ("ArmorItems".equals(key) || "HandItems".equals(key)) {
                    if (!hasEquipment) {
                        out.setTag(key, importItemSlots(e.getTagList(key, 10)));
                    }
                } else if ("Items".equals(key)) {
                    out.setTag(key, importItemList(e.getTagList(key, 10)));
                } else if ("Item".equals(key) || "ArmorItem".equals(key)) {
                    NBTTagCompound itemField = importItem(e.getCompoundTag(key));
                    if (itemField != null) {
                        out.setTag(key, itemField);
                    }
                } else {
                    net.minecraft.nbt.NBTBase tag = e.getTag(key);
                    if (tag != null) {
                        out.setTag(key, tag);
                    }
                }
            }
            if (hasEquipment) {
                out.setTag("HandItems", importEquipmentHands(equipment));
                out.setTag("ArmorItems", importEquipmentArmor(equipment));
            }
            return out;
        } catch (Throwable t) {
            return null;
        }
    }

    private static NBTTagList importEquipmentHands(NBTTagCompound equipment) {
        String[] names = {"mainhand", "offhand"};
        NBTTagList out = new NBTTagList();
        for (String name : names) {
            NBTTagCompound conv = equipment.hasKey(name, 10)
                            ? importItem(equipment.getCompoundTag(name)) : null;
            if (conv != null) {
                out.appendTag(conv);
            } else {
                NBTTagCompound empty = new NBTTagCompound();
                empty.setString("id", "minecraft:air");
                empty.setByte("Count", (byte) 0);
                out.appendTag(empty);
            }
        }
        return out;
    }

    private static NBTTagList importEquipmentArmor(NBTTagCompound equipment) {
        String[] names = {"feet", "legs", "chest", "head"};
        NBTTagList out = new NBTTagList();
        for (String name : names) {
            NBTTagCompound conv = equipment.hasKey(name, 10)
                            ? importItem(equipment.getCompoundTag(name)) : null;
            if (conv != null) {
                out.appendTag(conv);
            } else {
                NBTTagCompound empty = new NBTTagCompound();
                empty.setString("id", "minecraft:air");
                empty.setByte("Count", (byte) 0);
                out.appendTag(empty);
            }
        }
        return out;
    }

    private static String legacyEntityId(String modern) {
        try {
            String rev = MODERN_ENTITY_KEY_FIX.get(modern);
            if (rev != null) {
                return rev;
            }
            // the engine loads entities by ResourceLocation, so the result must be a registry key
            net.minecraft.entity.Entity created = net.minecraft.entity.EntityList
                            .createEntityByIDFromName(new net.minecraft.util.ResourceLocation(modern), null);
            if (created != null) {
                net.minecraft.util.ResourceLocation key =
                                net.minecraft.entity.EntityList.func_191306_a(created.getClass());
                return key != null ? key.toString() : null;
            }
            Class<? extends net.minecraft.entity.Entity> cls =
                            net.minecraft.entity.EntityList.func_192839_a(modern);
            if (cls != null) {
                net.minecraft.util.ResourceLocation key =
                                net.minecraft.entity.EntityList.func_191306_a(cls);
                return key != null ? key.toString() : null;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    public static NBTTagCompound importItem(NBTTagCompound item) {
        try {
            String id = item.getString("id");
            int count = item.hasKey("count", 99) ? item.getInteger("count")
                            : (item.getByte("Count") & 0xFF);
            NBTTagCompound out = new NBTTagCompound();
            if (item.hasKey("Slot")) {
                out.setByte("Slot", item.getByte("Slot"));
            }
            net.minecraft.item.Item doge = dev.dogehax.modern.ModernItems.findByName(
                            id.startsWith("minecraft:") ? id.substring(10) : id);
            if (doge != null) {
                out.setString("id", net.minecraft.item.Item.REGISTRY
                                .getNameForObject(doge).toString());
                out.setByte("Count", (byte) Math.max(1, count));
                NBTTagCompound dogeComponents = item.getCompoundTag("components");
                int dogeDamage = dogeComponents.hasKey("minecraft:damage")
                                ? dogeComponents.getInteger("minecraft:damage") : 0;
                if (dogeDamage > 0) {
                    out.setShort("Damage", (short) dogeDamage);
                }
                NBTTagCompound dogeTag = importItemComponents(dogeComponents);
                if (item.hasKey("tag", 10)) {
                    NBTTagCompound legacy = item.getCompoundTag("tag");
                    if (dogeTag == null) {
                        dogeTag = legacy;
                    } else {
                        for (String k : legacy.getKeySet()) {
                            if (!dogeTag.hasKey(k)) {
                                dogeTag.setTag(k, legacy.getTag(k));
                            }
                        }
                    }
                }
                if (dogeTag != null && !dogeTag.hasNoTags()) {
                    out.setTag("tag", dogeTag);
                }
                return out;
            }
            Integer packed = Maps264.ITEM_TO_112.get(id);
            if (packed != null) {
                net.minecraft.item.Item resolved = net.minecraft.item.Item.getItemById(packed >> 16);
                if (resolved == null) {
                    return null;
                }
                out.setString("id", net.minecraft.item.Item.REGISTRY
                                .getNameForObject(resolved).toString());
                int meta = packed & 0xFFFF;
                if (meta != 0) {
                    out.setShort("Damage", (short) meta);
                }
            } else {
                return null; // unknown modern item: dropped, never guessed
            }
            out.setByte("Count", (byte) Math.max(1, count));
            int damage = 0;
            NBTTagCompound tag = null;
            NBTTagCompound components = item.getCompoundTag("components");
            if (components.hasKey("minecraft:damage")) {
                damage = components.getInteger("minecraft:damage");
            } else if (item.hasKey("tag", 10)) {
                damage = item.getCompoundTag("tag").getInteger("Damage");
            }
            if (damage > 0) {
                out.setShort("Damage", (short) damage);
            }
            tag = importItemComponents(components);
            if (item.hasKey("tag", 10)) {
                NBTTagCompound legacy = item.getCompoundTag("tag");
                if (tag == null) {
                    tag = legacy;
                } else {
                    for (String k : legacy.getKeySet()) {
                        if (!tag.hasKey(k)) {
                            tag.setTag(k, legacy.getTag(k));
                        }
                    }
                }
            }
            if (tag != null && !tag.hasNoTags()) {
                out.setTag("tag", tag);
            }
            return out;
        } catch (Throwable t) {
            return null;
        }
    }

    private static NBTTagCompound importItemComponents(NBTTagCompound components) {
        if (components == null || components.hasNoTags()) {
            return null;
        }
        NBTTagCompound tag = null;
        NBTTagCompound enchMap = components.getCompoundTag("minecraft:enchantments");
        if (!enchMap.hasNoTags()) {
            NBTTagList ench = new NBTTagList();
            for (String k : enchMap.getKeySet()) {
                for (Map.Entry<Integer, String> e : MODERN_ENCHANTMENT.entrySet()) {
                    if (e.getValue().equals(k)) {
                        NBTTagCompound one = new NBTTagCompound();
                        one.setInteger("id", e.getKey());
                        one.setInteger("lvl", Math.max(1, enchMap.getInteger(k)));
                        ench.appendTag(one);
                        break;
                    }
                }
            }
            if (ench.tagCount() > 0) {
                tag = new NBTTagCompound();
                tag.setTag("ench", ench);
            }
        }
        String custom = components.getString("minecraft:custom_name");
        if (custom != null && !custom.isEmpty()) {
            if (tag == null) {
                tag = new NBTTagCompound();
            }
            NBTTagCompound display = new NBTTagCompound();
            display.setString("Name", custom);
            tag.setTag("display", display);
        }
        NBTTagList lore = components.getTagList("minecraft:lore", 8);
        if (lore.tagCount() > 0) {
            if (tag == null) {
                tag = new NBTTagCompound();
            }
            NBTTagCompound display = tag.getCompoundTag("display");
            if (display.hasNoTags()) {
                display = new NBTTagCompound();
                tag.setTag("display", display);
            }
            display.setTag("Lore", lore.copy());
        }
        NBTTagCompound storedMap = components.getCompoundTag("minecraft:stored_enchantments");
        if (!storedMap.hasNoTags()) {
            NBTTagList stored = new NBTTagList();
            for (String k : storedMap.getKeySet()) {
                for (Map.Entry<Integer, String> e : MODERN_ENCHANTMENT.entrySet()) {
                    if (e.getValue().equals(k)) {
                        NBTTagCompound one = new NBTTagCompound();
                        one.setInteger("id", e.getKey());
                        one.setInteger("lvl", Math.max(1, storedMap.getInteger(k)));
                        stored.appendTag(one);
                        break;
                    }
                }
            }
            if (stored.tagCount() > 0) {
                if (tag == null) {
                    tag = new NBTTagCompound();
                }
                tag.setTag("StoredEnchantments", stored);
            }
        }
        if (components.hasKey("minecraft:unbreakable", 10)) {
            if (tag == null) {
                tag = new NBTTagCompound();
            }
            tag.setBoolean("Unbreakable", true);
        }
        return tag;
    }

    private static NBTTagList importItemList(NBTTagList items) {
        NBTTagList out = new NBTTagList();
        for (int i = 0; i < items.tagCount(); i++) {
            NBTTagCompound conv = importItem(items.getCompoundTagAt(i));
            if (conv != null) {
                out.appendTag(conv);
            }
        }
        return out;
    }

    // an empty compound keeps its slot as an air placeholder so later items do not shift
    private static NBTTagList importItemSlots(NBTTagList items) {
        NBTTagList out = new NBTTagList();
        for (int i = 0; i < items.tagCount(); i++) {
            NBTTagCompound raw = items.getCompoundTagAt(i);
            NBTTagCompound conv = importItem(raw);
            if (conv != null) {
                out.appendTag(conv);
            } else if (raw.hasNoTags() || isEmptyItem(raw)) {
                NBTTagCompound empty = new NBTTagCompound();
                empty.setString("id", "minecraft:air");
                empty.setByte("Count", (byte) 0);
                out.appendTag(empty);
            }
        }
        return out;
    }

    static byte[] rle(short[] states) {
        java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream(256);
        int run = 1;
        int cur = states[0] & 0xFFFF;
        for (int i = 1; i < 4096; i++) {
            int v = states[i] & 0xFFFF;
            if (v == cur && run < 255) {
                run++;
            } else {
                b.write(cur & 0xFF);
                b.write(cur >>> 8);
                b.write(run);
                cur = v;
                run = 1;
            }
        }
        b.write(cur & 0xFF);
        b.write(cur >>> 8);
        b.write(run);
        return b.toByteArray();
    }

    // 1.12 states keyed id<<4 -> the real modern deepslate blocks
    private static final Map<Integer, String> DEEPSLATE_MAP = new HashMap<>();

    static {
        DEEPSLATE_MAP.put(1 << 4, "minecraft:deepslate");              // stone
        DEEPSLATE_MAP.put(7 << 4, "minecraft:bedrock");                // bedrock
        DEEPSLATE_MAP.put(16 << 4, "minecraft:deepslate_coal_ore");    // coal
        DEEPSLATE_MAP.put(15 << 4, "minecraft:deepslate_iron_ore");    // iron
        DEEPSLATE_MAP.put(14 << 4, "minecraft:deepslate_gold_ore");    // gold
        DEEPSLATE_MAP.put(56 << 4, "minecraft:deepslate_diamond_ore"); // diamond
        DEEPSLATE_MAP.put(73 << 4, "minecraft:deepslate_redstone_ore");// redstone
        DEEPSLATE_MAP.put(21 << 4, "minecraft:deepslate_lapis_ore");   // lapis
        DEEPSLATE_MAP.put(129 << 4, "minecraft:deepslate_emerald_ore"); // emerald
    }
}
