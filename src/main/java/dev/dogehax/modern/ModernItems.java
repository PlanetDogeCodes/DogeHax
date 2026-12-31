package dev.dogehax.modern;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderItem;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;

public final class ModernItems {

        public static final int FIRST_ID = 1000;

        // last id before the vanilla record items, which start at 2256
        private static final int MAX_ID = 2255;

        private static volatile boolean loaded;
        private static volatile boolean failed;

        private static final Map<String, Item> ITEMS = new LinkedHashMap<String, Item>();
        private static final Map<Item, String> ITEM_TO_NAME = new HashMap<Item, String>();
        private static final List<Item> ORDERED = new ArrayList<Item>();
        private static final List<Item> ALIASES = new ArrayList<Item>();

        public interface ModernCreativePick {
                void onPicked(String modernName, int amount);
        }

        private static volatile ModernCreativePick creativePickHook;

        private ModernItems() {
        }

        // same order on the client and the integrated-server worker, so the ids agree
        public static void registerItems() {
                if (loaded || failed) {
                        return;
                }

                String[] names = ModernItemCatalog.NAMES;
                boolean[] aliases = ModernItemCatalog.TEXTURE_ALIAS;
                if (names == null || names.length == 0) {
                        System.err.println("[DogeHax] ModernItems: empty catalog, continuing without modern items");
                        failed = true;
                        return;
                }

                int id = FIRST_ID;
                int registered = 0;
                for (int i = 0; i < names.length; i++) {
                        String name = names[i];
                        boolean alias = i < aliases.length && aliases[i];
                        if (id > MAX_ID) {
                                System.err.println("[DogeHax] ModernItems: id limit reached, registered "
                                                + registered + " of " + names.length + " items");
                                break;
                        }
                        if (ITEMS.containsKey(name)) {
                                continue;
                        }
                        try {
                                Item item = ModernBehavior.create(name);
                                Item.REGISTRY.register(id, new ResourceLocation("dogehax_" + name), item);
                                id++;
                                if (!alias) {
                                        item.setCreativeTab(CreativeTabs.DOGEHAX_MODERN);
                                }
                                ITEMS.put(name, item);
                                ITEM_TO_NAME.put(item, name);
                                if (alias) {
                                        ALIASES.add(item);
                                } else {
                                        ORDERED.add(item);
                                }
                                registered++;
                        } catch (Throwable t) {
                                System.err.println("[DogeHax] ModernItems: failed to register '" + name + "' (" + t + ")");
                        }
                }

                loaded = true;

                System.out.println("[DogeHax] ModernItems: registered " + registered + " modern items ("
                                + ORDERED.size() + " visible, " + ALIASES.size() + " texture aliases) starting at id " + FIRST_ID);
        }

        public static void verifyAgainstResources() {
                try {
                        Minecraft mc = Minecraft.getMinecraft();
                        if (mc == null || mc.getResourceManager() == null) {
                                return;
                        }
                        List<String> names = readNames(readResource(new ResourceLocation("dogehax/modern_items.json")));
                        String[] catalog = ModernItemCatalog.NAMES;
                        if (names.size() != catalog.length) {
                                System.err.println("[DogeHax] ModernItems: modern_items.json has " + names.size()
                                                + " entries but the catalog has " + catalog.length
                                                + " - regenerate the catalog (scripts/gen_item_catalog.py)");
                                return;
                        }
                        for (int i = 0; i < catalog.length; i++) {
                                if (!catalog[i].equals(names.get(i))) {
                                        System.err.println("[DogeHax] ModernItems: catalog mismatch at " + i
                                                        + ": '" + catalog[i] + "' vs resource '" + names.get(i) + "'");
                                        return;
                                }
                        }
                        System.out.println("[DogeHax] ModernItems: resource pack matches the baked catalog ("
                                        + catalog.length + " entries)");
                } catch (Throwable t) {
                        System.err.println("[DogeHax] ModernItems: resource consistency check unavailable (" + t + ")");
                }
        }

        private static byte[] readResource(ResourceLocation location) throws Exception {
                InputStream in = Minecraft.getMinecraft().getResourceManager().getResource(location).getInputStream();
                try {
                        ByteArrayOutputStream out = new ByteArrayOutputStream(1 << 16);
                        byte[] buf = new byte[8192];
                        for (int n; (n = in.read(buf)) != -1;) {
                                out.write(buf, 0, n);
                        }
                        return out.toByteArray();
                } finally {
                        try {
                                in.close();
                        } catch (Throwable ignored) {
                        }
                }
        }

        public static void registerModels(RenderItem renderItem) {
                if (renderItem == null) {
                        return;
                }
                java.util.ArrayList<Item> all = new java.util.ArrayList<>(ORDERED);
                all.addAll(ALIASES); // aliases get models too, so their sprites reach the atlas
                for (Item item : all) {
                        try {
                                String modernName = ITEM_TO_NAME.get(item);
                                if (modernName == null) {
                                        continue;
                                }
                                renderItem.dogehaxRegisterItemModel(item, "dogehax_" + modernName);
                        } catch (Throwable t) {
                                System.err.println("[DogeHax] ModernItems: failed to register model for item (" + t + ")");
                        }
                }
        }

        public static void appendCreativeItems(NonNullList<ItemStack> list) {
                if (list == null) {
                        return;
                }
                for (Item item : ORDERED) {
                        list.add(new ItemStack(item));
                }
        }

        public static ItemStack tabIcon() {
                if (ORDERED.isEmpty()) {
                        return new ItemStack(Items.DIAMOND);
                }
                return new ItemStack(ORDERED.get(0));
        }

        public static Item findByName(String name) {
                return name == null ? null : ITEMS.get(name);
        }

        public static String toModernName(ItemStack stack) {
                if (stack == null || stack.func_190926_b()) {
                        return null;
                }
                return ITEM_TO_NAME.get(stack.getItem());
        }

        public static ItemStack createPlaceholderStack(String modernName) {
                Item item = findByName(modernName);
                return item == null ? null : new ItemStack(item, 1);
        }

        public static int getItemCount() {
                return ORDERED.size();
        }

        public static void setCreativePickHook(ModernCreativePick hook) {
                creativePickHook = hook;
        }

        public static ModernCreativePick getCreativePickHook() {
                return creativePickHook;
        }

        public static void onCreativeStackPicked(ItemStack stack) {
                ModernCreativePick hook = creativePickHook;
                if (hook == null) {
                        return;
                }
                try {
                        String name = toModernName(stack);
                        if (name != null) {
                                hook.onPicked(name, stack.func_190916_E());
                        }
                } catch (Throwable t) {
                        System.err.println("[DogeHax] ModernItems: creative pick hook failed (" + t + ")");
                }
        }

        // dogehax/modern_items.json is a flat array of flat objects:
        // [ {"name":"netherite_sword","texture":"dogehax/item/netherite_sword","label":"Netherite Sword"}, ... ]
        private static List<String> readNames(byte[] data) {
                String s = new String(data, java.nio.charset.StandardCharsets.UTF_8);
                Json p = new Json(s);
                List<String> names = new ArrayList<String>();
                p.skipWs();
                p.expect('[');
                p.skipWs();
                if (p.peek(']')) {
                        return names;
                }
                while (true) {
                        p.skipWs();
                        p.expect('{');
                        String name = null;
                        p.skipWs();
                        if (!p.peek('}')) {
                                while (true) {
                                        p.skipWs();
                                        String key = p.parseString();
                                        p.skipWs();
                                        p.expect(':');
                                        p.skipWs();
                                        String value = p.parseValue();
                                        if ("name".equals(key)) {
                                                name = value;
                                        }
                                        p.skipWs();
                                        if (p.peek(',')) {
                                                continue;
                                        }
                                        p.expect('}');
                                        break;
                                }
                        }
                        if (name != null && isRegistrySafe(name)) {
                                names.add(name);
                        } else if (name != null) {
                                System.err.println("[DogeHax] ModernItems: skipping entry with invalid name '" + name + "'");
                        }
                        p.skipWs();
                        if (p.peek(',')) {
                                continue;
                        }
                        p.expect(']');
                        break;
                }
                p.skipWs();
                if (!p.atEnd()) {
                        throw p.err("trailing content");
                }
                return names;
        }

        // must pass ResourceLocation validation
        private static boolean isRegistrySafe(String name) {
                if (name.isEmpty() || name.length() > 128) {
                        return false;
                }
                for (int i = 0; i < name.length(); i++) {
                        char c = name.charAt(i);
                        boolean ok = (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_' || c == '.' || c == '-' || c == '/';
                        if (!ok) {
                                return false;
                        }
                }
                return true;
        }

        private static final class Json {
                private final String s;
                private int i;

                Json(String s) {
                        this.s = s;
                }

                IllegalArgumentException err(String why) {
                        return new IllegalArgumentException("modern_items.json: " + why + " at offset " + i);
                }

                boolean atEnd() {
                        return i >= s.length();
                }

                void skipWs() {
                        while (i < s.length()) {
                                char c = s.charAt(i);
                                if (c != ' ' && c != '\t' && c != '\n' && c != '\r') {
                                        return;
                                }
                                i++;
                        }
                }

                void expect(char c) {
                        if (i >= s.length() || s.charAt(i) != c) {
                                throw err("expected '" + c + "'");
                        }
                        i++;
                }

                boolean peek(char c) {
                        if (i < s.length() && s.charAt(i) == c) {
                                i++;
                                return true;
                        }
                        return false;
                }

                // non-consuming
                boolean peekWord(String word) {
                        if (i + word.length() > s.length()) {
                                return false;
                        }
                        for (int k = 0; k < word.length(); k++) {
                                if (s.charAt(i + k) != word.charAt(k)) {
                                        return false;
                                }
                        }
                        return true;
                }

                // non-consuming
                boolean at(char c) {
                        return i < s.length() && s.charAt(i) == c;
                }

                // string, true/false or a number; numbers come back as "0"
                String parseValue() {
                        if (peekWord("true")) {
                                i += 4;
                                return "true";
                        }
                        if (peekWord("false")) {
                                i += 5;
                                return "false";
                        }
                        if (i < s.length() && (s.charAt(i) == '-' || Character.isDigit(s.charAt(i)))) {
                                while (i < s.length() && (Character.isDigit(s.charAt(i))
                                                || s.charAt(i) == '.' || s.charAt(i) == '-'
                                                || s.charAt(i) == '+' || s.charAt(i) == 'e'
                                                || s.charAt(i) == 'E')) {
                                        i++;
                                }
                                return "0";
                        }
                        return parseString();
                }

                String parseString() {
                        expect('"');
                        StringBuilder sb = new StringBuilder(32);
                        while (true) {
                                if (i >= s.length()) {
                                        throw err("unterminated string");
                                }
                                char c = s.charAt(i++);
                                if (c == '"') {
                                        return sb.toString();
                                }
                                if (c == '\\') {
                                        if (i >= s.length()) {
                                                throw err("bad escape");
                                        }
                                        char e = s.charAt(i++);
                                        switch (e) {
                                        case '"':
                                        case '\\':
                                        case '/':
                                                sb.append(e);
                                                break;
                                        case 'b':
                                                sb.append('\b');
                                                break;
                                        case 'f':
                                                sb.append('\f');
                                                break;
                                        case 'n':
                                                sb.append('\n');
                                                break;
                                        case 'r':
                                                sb.append('\r');
                                                break;
                                        case 't':
                                                sb.append('\t');
                                                break;
                                        case 'u':
                                                if (i + 4 > s.length()) {
                                                        throw err("bad unicode escape");
                                                }
                                                sb.append((char) Integer.parseInt(s.substring(i, i + 4), 16));
                                                i += 4;
                                                break;
                                        default:
                                                throw err("unknown escape '\\" + e + "'");
                                        }
                                } else {
                                        sb.append(c);
                                }
                        }
                }
        }
}
