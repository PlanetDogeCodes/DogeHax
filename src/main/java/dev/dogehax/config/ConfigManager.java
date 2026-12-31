package dev.dogehax.config;

import dev.dogehax.DogeHax;
import dev.dogehax.feature.Feature;
import dev.dogehax.feature.impl.core.ClickGuiFeature;
import dev.dogehax.settings.Setting;
import dev.dogehax.settings.impl.ActionSetting;
import dev.dogehax.settings.impl.BindSetting;
import dev.dogehax.settings.impl.BlockListSetting;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.ColorSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.settings.impl.ModeSetting;
import net.lax1dude.eaglercraft.EagRuntime;
import net.minecraft.client.Minecraft;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

// client state as JSON ("dogex") in browser storage; the same bytes are the .dogex export
public final class ConfigManager {

    public static final String STORAGE_KEY = "dogehax_config";

    private static final int SAVE_DELAY_TICKS = 40; // ~2s

    // at most one automatic write per 10 s; explicit flush() is not limited
    private static final long AUTO_FLUSH_MIN_INTERVAL_MS = 10_000L;
    private static long lastAutoFlushMs = 0L;

    // normal configs are ~100 KB; anything bigger is runaway growth
    private static final int MAX_CONFIG_BYTES = 1_000_000;
    private static boolean sizeWarned = false;

    private static int dirtyTicks = 0;
    private static boolean dirty = false;

    private static boolean applying = false;

    public static boolean isRestoring() {
        return applying;
    }

    // the ClickGui bind: a saved unbound value for it is never applied, that would lock the gui away
    private static BindSetting guiKeyRef;

    private static boolean loaded = false;

    private static boolean importing = false;
    private static ImportHandler importHandler;
    // a slot must never overwrite the Config module's own rows (Slot, Name, AutoLoad)
    private static boolean loadingSlot;

    // named .dogex slots kept in browser storage
    public static final String SLOT_INDEX_KEY = "dogehax_slots";
    private static final String SLOT_PREFIX = "dogehax_slot_";
    private static final int MAX_SLOTS = 24;

    public interface ImportHandler {
        void onImport(String fileName, int modules);
    }

    // set by the Config module: runs after the saved config is applied at boot
    public static Runnable autoLoadHook;

    public static List<String> listSlots() {
        List<String> names = new ArrayList<>();
        try {
            byte[] data = EagRuntime.getStorage(SLOT_INDEX_KEY);
            if (data != null) {
                for (String line : new String(data, StandardCharsets.UTF_8).split("\n")) {
                    if (!line.isEmpty() && !names.contains(line)) names.add(line);
                }
            }
        } catch (Throwable t) {
            System.err.println("[DogeHax] config slot list failed: " + t);
        }
        return names;
    }

    private static void writeSlotIndex(List<String> names) {
        StringBuilder sb = new StringBuilder();
        for (String n : names) {
            sb.append(n).append('\n');
        }
        EagRuntime.setStorage(SLOT_INDEX_KEY, sb.toString().getBytes(StandardCharsets.UTF_8));
    }

    public static boolean hasSlot(String name) {
        byte[] data = EagRuntime.getStorage(SLOT_PREFIX + name);
        return data != null && data.length > 0;
    }

    // letters, digits, dash, underscore and space only; 32 chars at most
    public static String cleanName(String raw) {
        if (raw == null) return null;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < raw.length() && sb.length() < 32; i++) {
            char c = raw.charAt(i);
            if (Character.isLetterOrDigit(c) || c == '-' || c == '_') sb.append(c);
            else if (c == ' ' && sb.length() > 0 && sb.charAt(sb.length() - 1) != ' ') sb.append(c);
        }
        String name = sb.toString().trim();
        return name.isEmpty() ? null : name;
    }

    public static boolean saveSlot(String name) {
        if (name == null) return false;
        try {
            byte[] data = serialize().getBytes(StandardCharsets.UTF_8);
            if (data.length > MAX_CONFIG_BYTES) {
                chat("Config " + name + " is too big to save");
                return false;
            }
            EagRuntime.setStorage(SLOT_PREFIX + name, data);
            if (!java.util.Arrays.equals(EagRuntime.getStorage(SLOT_PREFIX + name), data)) {
                chat("Could not save config " + name + " (browser storage is full)");
                return false;
            }
            List<String> names = listSlots();
            names.remove(name);
            names.add(0, name);
            while (names.size() > MAX_SLOTS) {
                String drop = names.remove(names.size() - 1);
                EagRuntime.setStorage(SLOT_PREFIX + drop, null);
            }
            writeSlotIndex(names);
            return true;
        } catch (Throwable t) {
            System.err.println("[DogeHax] config slot save failed: " + t);
            chat("Could not save config " + name);
            return false;
        }
    }

    // applies a slot and returns how many modules it touched
    public static int loadSlot(String name) {
        if (name == null) return 0;
        try {
            byte[] data = EagRuntime.getStorage(SLOT_PREFIX + name);
            if (data == null || data.length == 0) return 0;
            loadingSlot = true;
            int n;
            try {
                n = apply(new String(data, StandardCharsets.UTF_8));
            } finally {
                loadingSlot = false;
            }
            if (n > 0) flush();
            return n;
        } catch (Throwable t) {
            System.err.println("[DogeHax] config slot load failed: " + t);
            return 0;
        }
    }

    public static void deleteSlot(String name) {
        if (name == null) return;
        try {
            EagRuntime.setStorage(SLOT_PREFIX + name, null);
            List<String> names = listSlots();
            names.remove(name);
            writeSlotIndex(names);
        } catch (Throwable t) {
            System.err.println("[DogeHax] config slot delete failed: " + t);
        }
    }

    public static void exportAs(String fileName) {
        try {
            EagRuntime.downloadFileWithName(fileName, serialize().getBytes(StandardCharsets.UTF_8));
        } catch (Throwable t) {
            System.err.println("[DogeHax] config export failed: " + t);
        }
    }

    private ConfigManager() {
    }

    public static void markDirty() {
        if (applying) return;
        dirty = true; // no timer reset while already dirty, so a per-frame change cannot starve the flush
    }

    public static void flush() {
        if (!dirty || DogeHax.featureManager == null) return;
        try {
            String json = serialize();
            byte[] data = json.getBytes(StandardCharsets.UTF_8);
            if (data.length > MAX_CONFIG_BYTES) {
                dirty = false;
                dirtyTicks = 0;
                if (!sizeWarned) {
                    sizeWarned = true;
                    System.err.println("[DogeHax] config over " + MAX_CONFIG_BYTES
                                    + " bytes, not saving (client state stays in memory)");
                }
                return;
            }
            EagRuntime.setStorage(STORAGE_KEY, data);
            if (!java.util.Arrays.equals(EagRuntime.getStorage(STORAGE_KEY), data)) {
                // the browser refused the write (storage full): keep it pending and say so once
                if (!sizeWarned) {
                    sizeWarned = true;
                    System.err.println("[DogeHax] config could not be written to browser storage, will retry");
                }
                return;
            }
            dirty = false;
            dirtyTicks = 0;
        } catch (Throwable t) {
            // keep dirty: a later tick retries
            System.err.println("[DogeHax] config save failed: " + t);
        }
    }

    public static void tick() {
        if (!dirty) return;
        if (++dirtyTicks < SAVE_DELAY_TICKS) return;
        long now = System.currentTimeMillis();
        if (now - lastAutoFlushMs < AUTO_FLUSH_MIN_INTERVAL_MS) return;
        lastAutoFlushMs = now;
        dirtyTicks = 0;
        flush();
    }

    public static void load() {
        if (loaded) return;
        loaded = true;
        try {
            byte[] data = EagRuntime.getStorage(STORAGE_KEY);
            if (data == null || data.length == 0) return;
            String json = new String(data, StandardCharsets.UTF_8);
            int n = apply(json);
            System.out.println("[DogeHax] config loaded: " + n + " modules (" + data.length + " bytes)");
        } catch (Throwable t) {
            System.err.println("[DogeHax] config load failed, defaults stay: " + t);
        }
        if (autoLoadHook != null) {
            try {
                autoLoadHook.run();
            } catch (Throwable t) {
                System.err.println("[DogeHax] config autoload failed: " + t);
            }
        }
    }

    public static int apply(String json) {
        if (json == null) return 0;
        applying = true;
        int applied = 0;
        guiKeyRef = null;
        try {
            JsonValue root = JsonParser.parse(json.trim());
            if (root == null || !root.isObject()) return 0;

            JsonValue modules = root.get("modules");
            if (modules == null || !modules.isObject()) return 0;

            try {
                Feature gui = DogeHax.featureManager.getFeature(ClickGuiFeature.class);
                guiKeyRef = gui == null ? null : gui.bind;
            } catch (Throwable ignored) {
                guiKeyRef = null;
            }

            applyFriends(root.get("friends"));

            List<Feature> features = DogeHax.featureManager.getFeatures();
            for (Feature f : features) {
                JsonValue mod = modules.get(f.getFeatureName());
                if (mod == null || !mod.isObject()) {
                    mod = legacyModuleBlock(modules, f.getFeatureName());
                }
                if (mod == null || !mod.isObject()) continue;
                if (applyModule(f, mod)) applied++;
            }
            dirty = true;
            dirtyTicks = SAVE_DELAY_TICKS - 5;
        } catch (Throwable t) {
            System.err.println("[DogeHax] config apply error (kept defaults): " + t);
        } finally {
            applying = false;
            guiKeyRef = null;
        }
        return applied;
    }

    private static void applyFriends(JsonValue v) {
        try {
            if (v == null || !v.isArray()) return;
            List<String> names = new ArrayList<>();
            for (int i = 0; i < 512; i++) { // cap on the friends list
                JsonValue e = v.at(i);
                if (e == null) break;
                if (e.isString()) names.add(e.asString());
            }
            dev.dogehax.command.impl.FriendCommand.importFriends(names);
        } catch (Throwable t) {
            System.err.println("[DogeHax] config friends apply error: " + t);
        }
    }

    private static JsonValue legacyModuleBlock(JsonValue modules, String featureName) {
        try {
            if ("ClickGUI".equals(featureName)) {
                JsonValue legacy = modules.get("ColorConfig");
                if (legacy != null && legacy.isObject()) return legacy;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static boolean applyModule(Feature f, JsonValue mod) {
        if (loadingSlot && f instanceof dev.dogehax.feature.impl.core.ConfigFeature) return false;
        boolean touched = false;
        JsonValue enabled = mod.get("enabled");
        if (enabled != null && enabled.isBoolean() && !(f instanceof ClickGuiFeature)) {
            // the ClickGui enabled flag is screen state and is never applied from a file
            boolean want = enabled.asBoolean();
            if (want != f.isEnabled() && !(want && f.alwaysOn())) {
                f.toggle();
            }
            touched = true;
        }
        JsonValue settings = mod.get("settings");
        if (settings != null && settings.isObject()) {
            for (Setting<?> s : f.settings) {
                if (s instanceof ActionSetting) continue;
                JsonValue v = settings.get(s.getSettingName());
                if (v == null || v.isNull()) continue;
                if (s instanceof BindSetting && s == guiKeyRef
                        && v.isNumber() && (int) v.asDouble() == 0) {
                    continue;
                }
                if (applySetting(s, v)) touched = true;
            }
        }
        return touched;
    }

    private static boolean applySetting(Setting<?> s, JsonValue v) {
        try {
            if (s instanceof BooleanSetting) {
                if (!v.isBoolean()) return false;
                ((BooleanSetting) s).setSettingValue(v.asBoolean());
            } else if (s instanceof DoubleSetting) {
                if (!v.isNumber()) return false;
                ((DoubleSetting) s).setSettingValue(v.asDouble());
            } else if (s instanceof ModeSetting<?> ms) {
                if (!v.isString()) return false;
                Enum<?> cur = ms.getSettingValue();
                for (Object c : cur.getDeclaringClass().getEnumConstants()) {
                    if (c instanceof Enum<?> e && e.name().equals(v.asString())) {
                        setRaw(s, c);
                        return true;
                    }
                }
                return false;
            } else if (s instanceof ColorSetting) {
                if (!v.isNumber()) return false;
                ((ColorSetting) s).setSettingValue((int) v.asDouble());
            } else if (s instanceof BindSetting) {
                if (!v.isNumber()) return false;
                ((BindSetting) s).setSettingValue((int) v.asDouble());
            } else if (s instanceof BlockListSetting) {
                if (!v.isString()) return false;
                ((BlockListSetting) s).setSettingValue(v.asString());
            } else if (s instanceof dev.dogehax.settings.impl.EntityListSetting) {
                if (!v.isString()) return false;
                ((dev.dogehax.settings.impl.EntityListSetting) s).setSettingValue(v.asString());
            } else if (s instanceof dev.dogehax.settings.impl.EntityFilterSetting) {
                if (!v.isString()) return false;
                ((dev.dogehax.settings.impl.EntityFilterSetting) s).setSettingValue(v.asString());
            } else if (s instanceof dev.dogehax.settings.impl.ItemFilterSetting) {
                if (!v.isString()) return false;
                ((dev.dogehax.settings.impl.ItemFilterSetting) s).setSettingValue(v.asString());
            } else if (s instanceof dev.dogehax.settings.impl.BlockFilterSetting) {
                if (!v.isString()) return false;
                ((dev.dogehax.settings.impl.BlockFilterSetting) s).setSettingValue(v.asString());
            } else if (s instanceof dev.dogehax.settings.impl.TextSetting) {
                if (!v.isString()) return false;
                ((dev.dogehax.settings.impl.TextSetting) s).setSettingValue(v.asString());
            } else if (s instanceof dev.dogehax.settings.impl.CycleSetting) {
                if (!v.isString()) return false;
                ((dev.dogehax.settings.impl.CycleSetting) s).setSettingValue(v.asString());
            } else {
                return false;
            }
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    // raw types so a ModeSetting accepts its enum value
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void setRaw(Setting s, Object value) {
        s.setSettingValue(value);
    }

    public static String serialize() {
        StringBuilder sb = new StringBuilder(8192);
        sb.append("{\"dogehax\":1,\"client\":\"DogeHax v3\",\"friends\":");
        String friends = friendJson();
        sb.append(friends == null ? "[]" : friends);
        sb.append(",\"modules\":{");
        boolean firstModule = true;
        for (Feature f : DogeHax.featureManager.getFeatures()) {
            if (!firstModule) sb.append(',');
            firstModule = false;
            sb.append(quote(f.getFeatureName())).append(":{\"enabled\":")
                    // the ClickGui enabled flag is screen state, never config
                    .append(f instanceof ClickGuiFeature ? false : f.isEnabled());
            StringBuilder sets = new StringBuilder();
            boolean firstSetting = true;
            for (Setting<?> s : f.settings) {
                if (s instanceof ActionSetting) continue;
                String encoded;
                if (s instanceof BooleanSetting) {
                    encoded = ((BooleanSetting) s).getSettingValue() ? "true" : "false";
                } else if (s instanceof DoubleSetting) {
                    encoded = number(((DoubleSetting) s).getSettingValue());
                } else if (s instanceof ModeSetting<?>) {
                    encoded = quote(((ModeSetting<?>) s).getSettingValue().name());
                } else if (s instanceof ColorSetting) {
                    encoded = Integer.toString(((ColorSetting) s).getSettingValue());
                } else if (s instanceof BindSetting) {
                    encoded = Integer.toString(((BindSetting) s).getKeyCode());
                } else if (s instanceof BlockListSetting) {
                    encoded = quote(((BlockListSetting) s).getSettingValue());
                } else if (s instanceof dev.dogehax.settings.impl.EntityListSetting) {
                    encoded = quote(((dev.dogehax.settings.impl.EntityListSetting) s).getSettingValue());
                } else if (s instanceof dev.dogehax.settings.impl.EntityFilterSetting) {
                    encoded = quote(((dev.dogehax.settings.impl.EntityFilterSetting) s).getSettingValue());
                } else if (s instanceof dev.dogehax.settings.impl.ItemFilterSetting) {
                    encoded = quote(((dev.dogehax.settings.impl.ItemFilterSetting) s).getSettingValue());
                } else if (s instanceof dev.dogehax.settings.impl.BlockFilterSetting) {
                    encoded = quote(((dev.dogehax.settings.impl.BlockFilterSetting) s).getSettingValue());
                } else if (s instanceof dev.dogehax.settings.impl.TextSetting) {
                    encoded = quote(((dev.dogehax.settings.impl.TextSetting) s).getSettingValue());
                } else if (s instanceof dev.dogehax.settings.impl.CycleSetting) {
                    encoded = quote(((dev.dogehax.settings.impl.CycleSetting) s).getSettingValue());
                } else {
                    continue;
                }
                if (!firstSetting) sets.append(',');
                firstSetting = false;
                sets.append(quote(s.getSettingName())).append(':').append(encoded);
            }
            if (sets.length() > 0) {
                sb.append(",\"settings\":{").append(sets).append('}');
            }
            sb.append('}');
        }
        sb.append("}}");
        return sb.toString();
    }

    private static String number(double d) {
        if (d >= Long.MIN_VALUE && d <= Long.MAX_VALUE && d == Math.floor(d) && !Double.isInfinite(d)) {
            return Long.toString((long) d);
        }
        return Double.toString(d);
    }

    private static String friendJson() {
        try {
            StringBuilder fb = new StringBuilder("[");
            boolean first = true;
            for (String f : dev.dogehax.command.impl.FriendCommand.getFriends()) {
                if (!first) fb.append(',');
                first = false;
                fb.append(quote(f));
            }
            fb.append(']');
            return fb.toString();
        } catch (Throwable t) {
            return null;
        }
    }

    // control characters are escaped by hand: the TeaVM Formatter is incomplete, String.format would throw
    private static String quote(String s) {
        StringBuilder sb = new StringBuilder(s.length() + 8);
        sb.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                default -> {
                    if (c < 0x20) {
                        sb.append("\\u");
                        String hex = "0123456789abcdef";
                        sb.append(hex.charAt((c >> 12) & 0xF));
                        sb.append(hex.charAt((c >> 8) & 0xF));
                        sb.append(hex.charAt((c >> 4) & 0xF));
                        sb.append(hex.charAt(c & 0xF));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        sb.append('"');
        return sb.toString();
    }

    public static void exportFile() {
        try {
            byte[] data = serialize().getBytes(StandardCharsets.UTF_8);
            EagRuntime.downloadFileWithName("dogehax.dogex", data);
        } catch (Throwable t) {
            System.err.println("[DogeHax] config export failed: " + t);
        }
    }

    public static void beginImport() {
        beginImport(null);
    }

    public static void beginImport(ImportHandler handler) {
        importing = true;
        importHandler = handler;
        try {
            EagRuntime.displayFileChooser("application/json", "dogex");
        } catch (Throwable t) {
            importing = false;
            importHandler = null;
            System.err.println("[DogeHax] config import picker failed: " + t);
        }
    }

    public static boolean isImporting() {
        return importing;
    }

    // the browser file picker is async, so the result is polled from the tick and the gui frame
    public static void pollImport() {
        if (!importing) return;
        try {
            if (!EagRuntime.fileChooserHasResult()) return;
            importing = false;
            net.lax1dude.eaglercraft.internal.FileChooserResult r = EagRuntime.getFileChooserResult();
            EagRuntime.clearFileChooserResult();
            if (r == null || r.fileData == null || r.fileData.length == 0) return;
            String json = new String(r.fileData, StandardCharsets.UTF_8);
            loadingSlot = true;
            int n;
            try {
                n = apply(json);
            } finally {
                loadingSlot = false;
            }
            if (n > 0) {
                flush();
                chat("Config imported (" + n + " modules)");
            } else {
                chat("No valid DogeHax config in that file");
            }
            ImportHandler handler = importHandler;
            importHandler = null;
            if (handler != null) {
                try {
                    handler.onImport(r.fileName, n);
                } catch (Throwable t) {
                    System.err.println("[DogeHax] config import handler failed: " + t);
                }
            }
        } catch (Throwable t) {
            importing = false;
            importHandler = null;
            System.err.println("[DogeHax] config import failed: " + t);
        }
    }

    public static void chat(String msg) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.ingameGUI == null) return;
        try {
            mc.ingameGUI.getChatGUI().printChatMessage(
                    new net.minecraft.util.text.TextComponentString("[DogeHax] " + msg));
        } catch (Throwable ignored) {
        }
    }

    // parsed JSON node: object, array, string, number, boolean or null
    public static final class JsonValue {
        private static final Object NULL = new Object(); // sentinel for JSON null

        private final Object v;

        JsonValue(Object v) {
            this.v = v;
        }

        public boolean isObject() {
            return v instanceof java.util.Map;
        }

        public boolean isArray() {
            return v instanceof List;
        }

        public boolean isString() {
            return v instanceof String;
        }

        public boolean isNumber() {
            return v instanceof Double;
        }

        public boolean isBoolean() {
            return v instanceof Boolean;
        }

        public boolean isNull() {
            return v == NULL;
        }

        public JsonValue get(String key) {
            if (v instanceof java.util.Map) {
                Object o = ((java.util.Map<?, ?>) v).get(key);
                return o == null ? null : new JsonValue(o);
            }
            return null;
        }

        public JsonValue at(int index) {
            if (v instanceof List && index >= 0 && index < ((List<?>) v).size()) {
                Object o = ((List<?>) v).get(index);
                return o == null ? null : new JsonValue(o);
            }
            return null;
        }

        public String asString() {
            return v instanceof String ? (String) v : "";
        }

        public double asDouble() {
            return v instanceof Double ? (Double) v : 0.0;
        }

        public boolean asBoolean() {
            return Boolean.TRUE.equals(v);
        }
    }

    // minimal recursive-descent JSON parser, only what a config file needs
    static final class JsonParser {
        private final String s;
        private int i;

        private JsonParser(String s) {
            this.s = s;
            this.i = 0;
        }

        static JsonValue parse(String s) {
            JsonParser p = new JsonParser(s);
            p.ws();
            Object v = p.value(0);
            p.ws();
            if (p.i != p.s.length() || v == null) return null;
            return new JsonValue(v);
        }

        private Object value(int depth) {
            if (depth > 32) return null; // a config file never nests that deep
            if (i >= s.length()) return null;
            char c = s.charAt(i);
            switch (c) {
                case '{':
                    return object(depth);
                case '[':
                    return array(depth);
                case '"':
                    return string();
                case 't':
                    return lit("true", Boolean.TRUE);
                case 'f':
                    return lit("false", Boolean.FALSE);
                case 'n':
                    return lit("null", JsonValue.NULL);
                default:
                    return number();
            }
        }

        private Object object(int depth) {
            i++;
            java.util.Map<String, Object> m = new java.util.LinkedHashMap<>();
            ws();
            if (i < s.length() && s.charAt(i) == '}') {
                i++;
                return m;
            }
            while (true) {
                ws();
                if (i >= s.length() || s.charAt(i) != '"') return null;
                String key = string();
                if (key == null) return null;
                ws();
                if (i >= s.length() || s.charAt(i) != ':') return null;
                i++;
                ws();
                Object v = value(depth + 1);
                if (v == null) return null;
                m.put(key, v);
                ws();
                if (i >= s.length()) return null;
                char c = s.charAt(i);
                if (c == ',') {
                    i++;
                    continue;
                }
                if (c == '}') {
                    i++;
                    return m;
                }
                return null;
            }
        }

        private Object array(int depth) {
            i++;
            List<Object> l = new ArrayList<>();
            ws();
            if (i < s.length() && s.charAt(i) == ']') {
                i++;
                return l;
            }
            while (true) {
                ws();
                Object v = value(depth + 1);
                if (v == null) return null;
                l.add(v);
                ws();
                if (i >= s.length()) return null;
                char c = s.charAt(i);
                if (c == ',') {
                    i++;
                    continue;
                }
                if (c == ']') {
                    i++;
                    return l;
                }
                return null;
            }
        }

        private String string() {
            i++;
            StringBuilder sb = new StringBuilder();
            while (i < s.length()) {
                char c = s.charAt(i++);
                if (c == '"') return sb.toString();
                if (c == '\\') {
                    if (i >= s.length()) return null;
                    char e = s.charAt(i++);
                    switch (e) {
                        case '"' -> sb.append('"');
                        case '\\' -> sb.append('\\');
                        case '/' -> sb.append('/');
                        case 'n' -> sb.append('\n');
                        case 'r' -> sb.append('\r');
                        case 't' -> sb.append('\t');
                        case 'b' -> sb.append('\b');
                        case 'f' -> sb.append('\f');
                        case 'u' -> {
                            if (i + 4 > s.length()) return null;
                            try {
                                sb.append((char) Integer.parseInt(s.substring(i, i + 4), 16));
                            } catch (NumberFormatException ex) {
                                return null;
                            }
                            i += 4;
                        }
                        default -> {
                            return null;
                        }
                    }
                } else {
                    sb.append(c);
                }
            }
            return null;
        }

        private Object lit(String word, Object val) {
            if (s.startsWith(word, i)) {
                i += word.length();
                return val;
            }
            return null;
        }

        private Object number() {
            int start = i;
            if (i < s.length() && (s.charAt(i) == '-' || s.charAt(i) == '+')) i++;
            boolean digits = false;
            while (i < s.length()) {
                char c = s.charAt(i);
                if (c >= '0' && c <= '9') {
                    digits = true;
                    i++;
                } else if (c == '.' || c == 'e' || c == 'E' || c == '-' || c == '+') {
                    i++;
                } else {
                    break;
                }
            }
            if (!digits) return null;
            try {
                return Double.parseDouble(s.substring(start, i));
            } catch (NumberFormatException ex) {
                return null;
            }
        }

        private void ws() {
            while (i < s.length()) {
                char c = s.charAt(i);
                if (c == ' ' || c == '\t' || c == '\n' || c == '\r') i++;
                else break;
            }
        }
    }
}
