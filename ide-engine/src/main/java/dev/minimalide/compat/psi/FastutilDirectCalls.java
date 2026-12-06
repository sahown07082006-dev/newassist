package dev.minimalide.compat.psi;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;

public final class FastutilDirectCalls {
    private FastutilDirectCalls() {}

    public static boolean intSetContains(IntSet set, int key) {
        if (set instanceof IntOpenHashSet) return ((IntOpenHashSet) set).contains(key);
        return set.contains(key);
    }

    public static boolean intSetAdd(IntSet set, int key) {
        if (set instanceof IntOpenHashSet) return ((IntOpenHashSet) set).add(key);
        return set.add(key);
    }

    public static boolean intSetRemove(IntSet set, int key) {
        if (set instanceof IntOpenHashSet) return ((IntOpenHashSet) set).remove(key);
        return set.remove(key);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static Object int2ObjectGet(Int2ObjectMap map, int key) {
        if (map instanceof Int2ObjectOpenHashMap) return ((Int2ObjectOpenHashMap) map).get(key);
        return map.get(key);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static Object int2ObjectPut(Int2ObjectMap map, int key, Object value) {
        if (map instanceof Int2ObjectOpenHashMap) return ((Int2ObjectOpenHashMap) map).put(key, value);
        return map.put(key, value);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static Object int2ObjectRemove(Int2ObjectMap map, int key) {
        if (map instanceof Int2ObjectOpenHashMap) return ((Int2ObjectOpenHashMap) map).remove(key);
        return map.remove(key);
    }
}