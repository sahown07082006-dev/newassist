package dev.minimalide.compat.jdt;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public abstract class ClassValue<T> {
    private static final Object NULL_SENTINEL = new Object();
    private final Map<Class<?>, Object> cache = new ConcurrentHashMap<>();

    protected ClassValue() {}

    protected abstract T computeValue(Class<?> type);

    @SuppressWarnings("unchecked")
    public T get(Class<?> type) {
        Object existing = cache.get(type);
        if (existing == null) {
            T computed = computeValue(type);
            Object boxed = (computed == null) ? NULL_SENTINEL : computed;
            Object prev = cache.putIfAbsent(type, boxed);
            existing = (prev != null) ? prev : boxed;
        }
        return existing == NULL_SENTINEL ? null : (T) existing;
    }

    public void remove(Class<?> type) {
        cache.remove(type);
    }
}