package io.github.omegau371.trueimpact.sable;

import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.server.level.ServerLevel;
import org.slf4j.LoggerFactory;

/** Optional Simulated integration. Read sessions on the server thread, never in native callbacks. */
final class PhysicsStaffCompat {
    private static final String HANDLER =
        "dev.simulated_team.simulated.content.physics_staff.PhysicsStaffServerHandler";
    private static boolean initialized;
    private static Method get;
    private static Field sessions;
    private static Field target;

    static Set<Integer> dragged(ServerLevel level) {
        try {
            if (!initialized) {
                initialized = true;
                Class<?> handler = Class.forName(HANDLER, false, PhysicsStaffCompat.class.getClassLoader());
                sessions = handler.getDeclaredField("draggingSessions");
                target = Class.forName(HANDLER + "$DragSession").getDeclaredField("subLevel");
                sessions.setAccessible(true);
                target.setAccessible(true);
                get = handler.getMethod("get", ServerLevel.class);
            }
            if (get == null) return Set.of();
            Map<?, ?> active = (Map<?, ?>) sessions.get(get.invoke(null, level));
            if (active.isEmpty()) return Set.of();
            Set<Integer> ids = new HashSet<>();
            for (Object session : active.values()) {
                if (target.get(session) instanceof ServerSubLevel body) ids.add(body.getRuntimeId());
            }
            return Set.copyOf(ids);
        } catch (ClassNotFoundException absent) {
            // Simulated is optional.
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            get = null;
            LoggerFactory.getLogger(PhysicsStaffCompat.class).warn("Staff protection unavailable", failure);
        }
        return Set.of();
    }
}
