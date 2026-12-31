package dev.dogehax.util;

// Open-addressed long -> int map with no boxing. Iteration is dense (0..size-1).
public final class LongIntMap {

    // table values: EMPTY, TOMB, or a dense index (0..size-1)
    private static final int EMPTY = Integer.MIN_VALUE, TOMB = -1;

    private long[] keys;
    private int[] vals;
    private int size;
    private int[] table;
    private int mask;
    private int filled;

    public LongIntMap(int expected) {
        int cap = 16;
        while (cap < expected) cap <<= 1;
        keys = new long[cap];
        vals = new int[cap];
        int t = 16;
        while (t < cap * 4) t <<= 1;
        table = new int[t];
        java.util.Arrays.fill(table, EMPTY);
        mask = t - 1;
    }

    public int size() {
        return size;
    }

    public boolean isEmpty() {
        return size == 0;
    }

    public long keyAt(int i) {
        return keys[i];
    }

    public int valueAt(int i) {
        return vals[i];
    }

    public void setValueAt(int i, int value) {
        vals[i] = value;
    }

    public int get(long key, int fallback) {
        int slot = find(key);
        int idx = table[slot];
        return idx <= TOMB ? fallback : vals[idx];
    }

    public boolean containsKey(long key) {
        return table[find(key)] > TOMB;
    }

    public int put(long key, int value) {
        int slot = find(key);
        int idx = table[slot];
        if (idx > TOMB) {
            int old = vals[idx];
            vals[idx] = value;
            return old;
        }
        if (size == keys.length) growData();
        int i = size++;
        keys[i] = key;
        vals[i] = value;
        if (table[slot] == TOMB) filled--;
        table[slot] = i;
        filled++;
        if (filled * 2 > table.length) rehash();
        return Integer.MIN_VALUE;
    }

    public boolean remove(long key) {
        int i = indexOf(key);
        if (i < 0) return false;
        removeAt(i);
        return true;
    }

    public int indexOf(long key) {
        int idx = table[find(key)];
        return idx <= TOMB ? -1 : idx;
    }

    public void removeAt(int i) {
        table[find(keys[i])] = TOMB;
        int last = --size;
        if (i != last) {
            keys[i] = keys[last];
            vals[i] = vals[last];
            table[find(keys[i])] = i;
        }
    }

    // Drops entries whose value equals the given one.
    public void removeValue(int value) {
        for (int i = size - 1; i >= 0; i--) {
            if (vals[i] == value) removeAt(i);
        }
    }

    public void clear() {
        java.util.Arrays.fill(table, EMPTY);
        size = 0;
        filled = 0;
    }

    private int find(long key) {
        int h = (int) (key ^ (key >>> 32));
        h ^= (h >>> 20) ^ (h >>> 12);
        h ^= (h >>> 7) ^ (h >>> 4);
        int slot = h & mask;
        int firstTomb = -1;
        while (true) {
            int idx = table[slot];
            if (idx == EMPTY) return firstTomb >= 0 ? firstTomb : slot;
            if (idx == TOMB) {
                if (firstTomb < 0) firstTomb = slot;
            } else if (keys[idx] == key) {
                return slot;
            }
            slot = (slot + 1) & mask;
        }
    }

    private void growData() {
        long[] k = new long[keys.length << 1];
        int[] v = new int[k.length];
        System.arraycopy(keys, 0, k, 0, size);
        System.arraycopy(vals, 0, v, 0, size);
        keys = k;
        vals = v;
    }

    private void rehash() {
        int len = table.length;
        while (size * 4 > len) len <<= 1;
        table = new int[len];
        java.util.Arrays.fill(table, EMPTY);
        mask = len - 1;
        filled = size;
        for (int i = 0; i < size; i++) {
            int h = (int) (keys[i] ^ (keys[i] >>> 32));
            h ^= (h >>> 20) ^ (h >>> 12);
            h ^= (h >>> 7) ^ (h >>> 4);
            int slot = h & mask;
            while (table[slot] != EMPTY) slot = (slot + 1) & mask;
            table[slot] = i;
        }
    }

    public long[] keysCopy() {
        long[] out = new long[size];
        System.arraycopy(keys, 0, out, 0, size);
        return out;
    }
}
