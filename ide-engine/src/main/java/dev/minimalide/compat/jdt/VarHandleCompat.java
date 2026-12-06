package dev.minimalide.compat.jdt;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Field;

public final class VarHandleCompat {
    private static final Object U;
    private static final MethodHandle CAS_OBJECT, CAS_INT, CAS_LONG, GET_OBJECT, PUT_OBJECT, GET_INT, PUT_INT,
        OBJECT_FIELD_OFFSET, ARRAY_BASE, ARRAY_SCALE;

    static {
        Object u = null;
        MethodHandle casO = null, casI = null, casL = null, getO = null, putO = null, getI = null, putI = null,
            ofo = null, ab = null, as = null;
        try {
            Class<?> cls = Class.forName("sun.misc.Unsafe");
            Field theUnsafe = cls.getDeclaredField("theUnsafe");
            theUnsafe.setAccessible(true);
            u = theUnsafe.get(null);
            MethodHandles.Lookup l = MethodHandles.lookup();
            casO = l.unreflect(cls.getMethod("compareAndSwapObject", Object.class, long.class, Object.class, Object.class));
            casI = l.unreflect(cls.getMethod("compareAndSwapInt", Object.class, long.class, int.class, int.class));
            casL = l.unreflect(cls.getMethod("compareAndSwapLong", Object.class, long.class, long.class, long.class));
            getO = l.unreflect(cls.getMethod("getObjectVolatile", Object.class, long.class));
            putO = l.unreflect(cls.getMethod("putObjectVolatile", Object.class, long.class, Object.class));
            getI = l.unreflect(cls.getMethod("getIntVolatile", Object.class, long.class));
            putI = l.unreflect(cls.getMethod("putIntVolatile", Object.class, long.class, int.class));
            ofo = l.unreflect(cls.getMethod("objectFieldOffset", Field.class));
            ab = l.unreflect(cls.getMethod("arrayBaseOffset", Class.class));
            as = l.unreflect(cls.getMethod("arrayIndexScale", Class.class));
        } catch (Throwable notAvailable) {
            u = null;
        }
        U = u;
        CAS_OBJECT = casO; CAS_INT = casI; CAS_LONG = casL;
        GET_OBJECT = getO; PUT_OBJECT = putO; GET_INT = getI; PUT_INT = putI;
        OBJECT_FIELD_OFFSET = ofo; ARRAY_BASE = ab; ARRAY_SCALE = as;
    }

    private final Field field;
    private final long offset;
    private final long arrayBase;
    private final long arrayScale;

    private VarHandleCompat(Field field, long offset, long arrayBase, long arrayScale) {
        this.field = field;
        this.offset = offset;
        this.arrayBase = arrayBase;
        this.arrayScale = arrayScale;
    }

    public static MethodHandles.Lookup lookup() { return null; }

    public static MethodHandles.Lookup privateLookupIn(Class<?> target, MethodHandles.Lookup lookup) { return null; }

    public static VarHandleCompat forField(MethodHandles.Lookup ignored, Class<?> owner, String name, Class<?> type) {
        Field f = findField(owner, name);
        try { f.setAccessible(true); } catch (RuntimeException ignore) {}
        long off = -1;
        if (U != null) {
            try { off = (long) OBJECT_FIELD_OFFSET.invoke(U, f); } catch (Throwable ignore) { off = -1; }
        }
        return new VarHandleCompat(f, off, -1, -1);
    }

    public static VarHandleCompat forArray(Class<?> arrayClass) {
        long base = -1, scale = -1;
        if (U != null) {
            try {
                base = (int) ARRAY_BASE.invoke(U, arrayClass);
                scale = (int) ARRAY_SCALE.invoke(U, arrayClass);
            } catch (Throwable ignore) {
                base = -1; scale = -1;
            }
        }
        return new VarHandleCompat(null, -1, base, scale);
    }

    private static Field findField(Class<?> owner, String name) {
        for (Class<?> k = owner; k != null; k = k.getSuperclass()) {
            try { return k.getDeclaredField(name); } catch (NoSuchFieldException ignore) {}
        }
        throw new IllegalStateException("no field '" + name + "' in " + owner.getName());
    }

    private long arrayByteOffset(int index) { return arrayBase + (long) index * arrayScale; }

    private static RuntimeException rethrow(Throwable t) {
        if (t instanceof RuntimeException) return (RuntimeException) t;
        if (t instanceof Error) throw (Error) t;
        return new IllegalStateException(t);
    }

    public static int getAndAddInt(Object owner, long offset, int delta) {
        if (U == null) throw new UnsupportedOperationException("sun.misc.Unsafe is unavailable");
        try {
            while (true) {
                int current = (int) GET_INT.invoke(U, owner, offset);
                if ((boolean) CAS_INT.invoke(U, owner, offset, current, current + delta)) return current;
            }
        } catch (Throwable t) { throw rethrow(t); }
    }

    public boolean compareAndSet(Object owner, int expected, int update) {
        if (U != null) { try { return (boolean) CAS_INT.invoke(U, owner, offset, expected, update); } catch (Throwable t) { throw rethrow(t); } }
        synchronized (owner) {
            try { if (field.getInt(owner) == expected) { field.setInt(owner, update); return true; } return false; }
            catch (IllegalAccessException e) { throw new IllegalStateException(e); }
        }
    }

    public boolean compareAndSet(Object owner, long expected, long update) {
        if (U != null) { try { return (boolean) CAS_LONG.invoke(U, owner, offset, expected, update); } catch (Throwable t) { throw rethrow(t); } }
        synchronized (owner) {
            try { if (field.getLong(owner) == expected) { field.setLong(owner, update); return true; } return false; }
            catch (IllegalAccessException e) { throw new IllegalStateException(e); }
        }
    }

    public boolean compareAndSet(Object owner, Object expected, Object update) {
        if (U != null) { try { return (boolean) CAS_OBJECT.invoke(U, owner, offset, expected, update); } catch (Throwable t) { throw rethrow(t); } }
        synchronized (owner) {
            try { if (field.get(owner) == expected) { field.set(owner, update); return true; } return false; }
            catch (IllegalAccessException e) { throw new IllegalStateException(e); }
        }
    }

    public Object getVolatile(Object owner) {
        if (U != null) { try { return GET_OBJECT.invoke(U, owner, offset); } catch (Throwable t) { throw rethrow(t); } }
        synchronized (owner) {
            try { return field.get(owner); } catch (IllegalAccessException e) { throw new IllegalStateException(e); }
        }
    }

    public void setVolatile(Object owner, Object value) {
        if (U != null) { try { PUT_OBJECT.invoke(U, owner, offset, value); return; } catch (Throwable t) { throw rethrow(t); } }
        synchronized (owner) {
            try { field.set(owner, value); } catch (IllegalAccessException e) { throw new IllegalStateException(e); }
        }
    }

    public boolean compareAndSet(Object[] array, int index, Object expected, Object update) {
        if (U != null) { try { return (boolean) CAS_OBJECT.invoke(U, array, arrayByteOffset(index), expected, update); } catch (Throwable t) { throw rethrow(t); } }
        synchronized (array) { if (array[index] == expected) { array[index] = update; return true; } return false; }
    }

    public Object getVolatile(Object[] array, int index) {
        if (U != null) { try { return GET_OBJECT.invoke(U, array, arrayByteOffset(index)); } catch (Throwable t) { throw rethrow(t); } }
        synchronized (array) { return array[index]; }
    }

    public void setVolatile(Object[] array, int index, Object value) {
        if (U != null) { try { PUT_OBJECT.invoke(U, array, arrayByteOffset(index), value); return; } catch (Throwable t) { throw rethrow(t); } }
        synchronized (array) { array[index] = value; }
    }

    public int getVolatile(int[] array, int index) {
        if (U != null) { try { return (int) GET_INT.invoke(U, array, arrayByteOffset(index)); } catch (Throwable t) { throw rethrow(t); } }
        synchronized (array) { return array[index]; }
    }

    public void setVolatile(int[] array, int index, int value) {
        if (U != null) { try { PUT_INT.invoke(U, array, arrayByteOffset(index), value); return; } catch (Throwable t) { throw rethrow(t); } }
        synchronized (array) { array[index] = value; }
    }
}