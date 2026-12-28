package mcheli.hud;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/** Optional WGProfiler integration. Resolve once, with no boxing in the render path. */
final class HudProfiler {
    private static final MethodHandle BEGIN;
    private static final MethodHandle END;

    static {
        MethodHandle begin = null;
        MethodHandle end = null;
        try {
            Class<?> hooks = Class.forName("com.wdg.wgprofiler.hooks.ProfilerHooks", false,
                HudProfiler.class.getClassLoader());
            MethodHandles.Lookup lookup = MethodHandles.publicLookup();
            begin = lookup.findStatic(hooks, "beginClientScope",
                MethodType.methodType(long.class, String.class, boolean.class, boolean.class));
            end = lookup.findStatic(hooks, "endClientScope", MethodType.methodType(void.class, long.class));
        } catch (ReflectiveOperationException | LinkageError unavailable) {
            begin = null;
        }
        BEGIN = begin;
        END = end;
    }

    static long begin(String name) {
        if (BEGIN == null) return 0L;
        try {
            return (long) BEGIN.invokeExact(name, true, false);
        } catch (Throwable unavailable) {
            return 0L;
        }
    }

    static void end(long token) {
        if (token == 0L) return;
        try {
            END.invokeExact(token);
        } catch (Throwable unavailable) {
            // Profiling is optional.
        }
    }
}
