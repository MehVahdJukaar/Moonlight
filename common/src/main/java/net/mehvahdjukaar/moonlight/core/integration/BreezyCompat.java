package net.mehvahdjukaar.moonlight.core.integration;

import net.mehvahdjukaar.moonlight.core.Moonlight;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

public class BreezyCompat {

    private static final MethodHandle GET_CLIENT_CACHE;
    private static final MethodHandle GET_WIND_AT_HEIGHT;

    static {
        MethodHandle cache = null;
        MethodHandle atHeight = null;
        try {
            var lookup = MethodHandles.publicLookup();
            Class<?> data = Class.forName("codyhuh.breezy.common.network.NewWindSavedData");
            cache = lookup.findStaticGetter(Class.forName("codyhuh.breezy.common.network.BreezyNetworking"), "CLIENT_CACHE", data);

            atHeight = lookup.findVirtual(data, "getWindAtHeight", MethodType.methodType(double.class, int.class, Level.class));
        } catch (ReflectiveOperationException e) {
            Moonlight.LOGGER.error("Failed to find Breezy wind. Wind compat will be off", e);
        }
        GET_CLIENT_CACHE = cache;
        GET_WIND_AT_HEIGHT = atHeight;
    }

    public static Vec3 getWind(Level level, Vec3 pos) {
        if (GET_WIND_AT_HEIGHT == null) return Vec3.ZERO;
        try {
            Object data = GET_CLIENT_CACHE.invoke();
            if (data == null) {
                return Vec3.ZERO;
            }
            double angle = (double) GET_WIND_AT_HEIGHT.invoke(data, Mth.floor(pos.y), level);
            //breezy only has direction. weak so it doesnt count as a storm
            double a = Math.toRadians(angle - 90);
            return new Vec3(-Math.sin(a) * 0.2, 0, Math.cos(a) * 0.2);
        } catch (Throwable e) {
            throw new RuntimeException(e);
        }
    }
}
