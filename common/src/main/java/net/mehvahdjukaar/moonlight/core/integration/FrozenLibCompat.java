package net.mehvahdjukaar.moonlight.core.integration;

import net.mehvahdjukaar.moonlight.core.CompatHandler;
import net.mehvahdjukaar.moonlight.core.Moonlight;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

public class FrozenLibCompat {

    private static final MethodHandle GET_WIND_MANAGER;
    private static final MethodHandle GET_SERVER_WIND;

    static {
        MethodHandle manager = null;
        MethodHandle wind = null;
        try {
            var lookup = MethodHandles.publicLookup();
            Class<?> c = Class.forName("net.frozenblock.lib.wind.api.WindManager");
            manager = lookup.findStatic(c, "getWindManager", MethodType.methodType(c, ServerLevel.class));
            wind = lookup.findVirtual(c, "getWindMovement", MethodType.methodType(Vec3.class, BlockPos.class));
        } catch (ReflectiveOperationException e) {
            Moonlight.LOGGER.error("Failed to find FrozenLib wind. Wind compat will be off", e);
        }
        GET_WIND_MANAGER = manager;
        GET_SERVER_WIND = wind;
    }

    public static Vec3 getWind(Level level, Vec3 pos) {
        try {
            if (level instanceof ServerLevel sl) {
                if (GET_SERVER_WIND == null) return Vec3.ZERO;
                return (Vec3) GET_SERVER_WIND.invoke(GET_WIND_MANAGER.invoke(sl), BlockPos.containing(pos));
            }
            if (Client.GET_WIND == null) return Vec3.ZERO;
            return (Vec3) Client.GET_WIND.invoke(level, pos, 1.5, 7.0, 5.0);
        } catch (Throwable e) {
            throw new RuntimeException(e);
        }
    }

    public static double getParticleWindIntensity() {
        try {
            if (Client.PARTICLE_INTENSITY == null) return 1;
            return (double) Client.PARTICLE_INTENSITY.invoke();
        } catch (Throwable e) {
            throw new RuntimeException(e);
        }
    }

    //must be client only
    private static class Client {

        private static final MethodHandle GET_WIND;
        private static final MethodHandle PARTICLE_INTENSITY;

        static {
            var lookup = MethodHandles.publicLookup();
            MethodHandle wind = null;
            try {
                wind = lookup.findStatic(Class.forName("net.frozenblock.lib.wind.client.impl.ClientWindManager"), "getWindMovement",
                        MethodType.methodType(Vec3.class, Level.class, Vec3.class, double.class, double.class, double.class));
            } catch (ReflectiveOperationException e) {
                Moonlight.LOGGER.error("Failed to find FrozenLib client wind. Wind compat will be off", e);
            }
            MethodHandle intensity = null;
            if (CompatHandler.WILDER_WILD) {
                try {
                    intensity = lookup.findStatic(Class.forName("net.frozenblock.wilderwild.config.WWAmbienceAndMiscConfig"),
                            "getParticleWindIntensity", MethodType.methodType(double.class));
                } catch (ReflectiveOperationException e) {
                    Moonlight.LOGGER.error("Failed to find Wilder Wild particle wind config", e);
                }
            }
            GET_WIND = wind;
            PARTICLE_INTENSITY = intensity;
        }
    }
}
