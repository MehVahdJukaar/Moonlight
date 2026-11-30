package net.mehvahdjukaar.moonlight.api.util;

import net.mehvahdjukaar.moonlight.core.CompatHandler;
import net.mehvahdjukaar.moonlight.core.integration.BreezyCompat;
import net.mehvahdjukaar.moonlight.core.integration.FrozenLibCompat;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.function.UnaryOperator;

//Hello there random wind mod. Use modifyProvider to hook in
public class WindHelper {

    private static IWindProvider provider = defaultProvider();


    private static IWindProvider defaultProvider() {
        if (CompatHandler.FROZENLIB) {
            return FrozenLibCompat::getWind;
        }
        if (CompatHandler.BREEZY) {
            return BreezyCompat::getWind;
        }
        return IWindProvider.NONE;
    }

    /**
     * replaces or wraps the current wind provider, call it on mod init.
     * wrap the old one if you only want to add to it (gusts and such) so you dont override other wind mods
     */
    public static void modifyProvider(UnaryOperator<IWindProvider> modifier) {
        provider = modifier.apply(provider);
    }

    public static boolean hasWind() {
        return provider != IWindProvider.NONE;
    }

    public static Vec3 getWind(Level level, Vec3 pos) {
        return provider.getWind(level, pos);
    }

    //same push wilder wild gives vanilla particles. scale this around 0.001 for light stuff
    public static Vec3 getParticleWind(Level level, double x, double y, double z, double scale) {
        if (!hasWind()) {
            return Vec3.ZERO;
        }
        BlockPos pos = BlockPos.containing(x, y, z);
        var fluid = level.getFluidState(pos);
        if (!fluid.isEmpty() && pos.getY() + fluid.getHeight(level, pos) >= y) {
            return Vec3.ZERO;
        }


        Vec3 wind = getWind(level, new Vec3(x, y, z));
        double s = scale;
        if (CompatHandler.WILDER_WILD) {
            s *= FrozenLibCompat.getParticleWindIntensity();
        }
        return new Vec3(wind.x * s, wind.y * s * 0.05, wind.z * s);
    }
}
