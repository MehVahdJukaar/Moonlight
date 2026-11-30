package net.mehvahdjukaar.moonlight.core;

import net.mehvahdjukaar.moonlight.api.platform.PlatHelper;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
public class CompatHandler {

    public static final boolean MAP_ATLASES = PlatHelper.isModLoaded("map_atlases") &&
            compareVersions(PlatHelper.getModVersion("map_atlases"), "1.20-2.7.0") >= 0;
    public static final boolean MODERNFIX = PlatHelper.isModLoaded("modernfix");
    public static final boolean YACL = PlatHelper.isModLoaded("yet_another_config_lib_v3");
    public static final boolean CLOTH_CONFIG = PlatHelper.isModLoaded("cloth-config");
    public static final boolean IRIS = PlatHelper.isModLoaded("iris") || PlatHelper.isModLoaded("oculus");
    public static final boolean MONOCLE = PlatHelper.isModLoaded("monocle");
    public static final boolean DIAGONALFENCES = PlatHelper.isModLoaded("diagonalfences");
    public static final boolean POLYMER = PlatHelper.isModLoaded("polymer-core");
    public static final boolean CONFIGURED = PlatHelper.isModLoaded("configured");
    public static final boolean VEIL = PlatHelper.isModLoaded("veil");
    public static final boolean FROZENLIB = PlatHelper.isModLoaded("frozenlib");
    public static final boolean WILDER_WILD = PlatHelper.isModLoaded("wilderwild");
    public static final boolean BREEZY = PlatHelper.isModLoaded("breezy");
    //the companion lib is a separate jar so we cant just check for the mod id
    public static final boolean SABLE = classExists("dev.ryanhcode.sable.companion.SableCompanion");

    private static boolean classExists(String className) {
        try {
            Class.forName(className);
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }

    private static int compareVersions(String version1, String version2) {
        if (version2.contains("-")) {
            version2 = version2.split("-")[1];
        }
        if (version1.contains("-")) {
            version1 = version1.split("-")[1];
        }
        String[] splitVersion1 = version1.split("\\.");
        String[] splitVersion2 = version2.split("\\.");

        int length = Math.max(splitVersion1.length, splitVersion2.length);

        for (int i = 0; i < length; i++) {
            Integer v1 = i < splitVersion1.length ? Integer.parseInt(splitVersion1[i]) : 0;
            Integer v2 = i < splitVersion2.length ? Integer.parseInt(splitVersion2[i]) : 0;

            int comparison = v1.compareTo(v2);
            if (comparison != 0) {
                return comparison;
            }
        }
        return 0;
    }

}
