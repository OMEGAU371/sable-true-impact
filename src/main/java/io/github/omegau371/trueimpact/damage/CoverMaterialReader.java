package io.github.omegau371.trueimpact.damage;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Set;

/**
 * Public zero-argument APIs only. Cache the access paths, never a position's material:
 * applying a new cover can leave both block and block entity unchanged.
 */
final class CoverMaterialReader {
    private CoverMaterialReader() {}

    private interface Reader {
        Object read(Object instance) throws ReflectiveOperationException;
    }

    private static final ClassValue<Reader> READERS = new ClassValue<>() {
        @Override protected Reader computeValue(Class<?> type) {
            Method storage = getter(type, "getMaterialItemStorage");
            if (storage != null) {
                // Copycats+ 3.x getMaterial() only sees the default part. Never select
                // that part arbitrarily when a second material is present.
                Method materials = getter(storage.getReturnType(), "getAllMaterials");
                return instance -> {
                    Object all = invoke(materials, invoke(storage, instance));
                    return all instanceof Set<?> states && states.size() == 1 ? states.iterator().next() : null;
                };
            }
            Method camo = getter(type, "getCamo");
            if (camo != null) {
                Method second = getter(type, "getCamoTwo");
                return instance -> {
                    Object first = framedState(invoke(camo, instance));
                    if (first == null || second == null) return first;
                    return first.equals(framedState(invoke(second, instance))) ? first : null;
                };
            }
            Method single = getter(type, "getMaterial");
            return instance -> invoke(single, instance);
        }
    };

    // FramedBlocks 10.x CamoContainer.getContent() is generic. Only block
    // content exposes getState(); fluid/empty content must not supply a block.
    private static final ClassValue<Reader> CONTAINERS = new ClassValue<>() {
        @Override protected Reader computeValue(Class<?> type) {
            Method content = getter(type, "getContent");
            return container -> invoke(content, container);
        }
    };
    private static final ClassValue<Reader> CONTENTS = new ClassValue<>() {
        @Override protected Reader computeValue(Class<?> type) {
            Method state = getter(type, "getState");
            return content -> invoke(state, content);
        }
    };

    private static Object framedState(Object container) throws ReflectiveOperationException {
        if (container == null) return null;
        Object content = CONTAINERS.get(container.getClass()).read(container);
        return content == null ? null : CONTENTS.get(content.getClass()).read(content);
    }

    private static Method getter(Class<?> type, String name) {
        try {
            Method method = type.getMethod(name);
            return Modifier.isStatic(method.getModifiers()) ? null : method;
        } catch (NoSuchMethodException absent) {
            return null;
        }
    }

    private static Object invoke(Method method, Object instance) throws ReflectiveOperationException {
        return method == null || instance == null ? null : method.invoke(instance);
    }

    static Object read(Object entity) {
        if (entity == null) return null;
        try {
            return READERS.get(entity.getClass()).read(entity);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            return null;
        }
    }
}
