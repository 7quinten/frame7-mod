package q.frame7;

import com.mojang.logging.LogUtils;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.fabricmc.loader.api.FabricLoader;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

final class Gnetum {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static @Nullable MethodHandle enabled;
    private static boolean unknown;
    private static boolean told;

    static {
        if (FabricLoader.getInstance().isModLoaded("gnetum")) {
            try {
                Class<?> settings = Class.forName("me.decce.gnetum.GnetumConfig");
                MethodHandles.Lookup lookup = MethodHandles.publicLookup();
                enabled = MethodHandles.foldArguments(
                    lookup.findVirtual(settings, "isEnabled", MethodType.methodType(boolean.class)),
                    lookup.findStaticGetter(Class.forName("me.decce.gnetum.Gnetum"), "config", settings)
                );
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                unknown(e);
            }
        }
    }

    private Gnetum() {
    }

    private static void unknown(Throwable e) {
        unknown = true;
        enabled = null;
        LOGGER.warn("Frame7: unknown Gnetum version, so the HUD and the player list are left to it", e);
    }

    static boolean savesHud() {
        if (enabled == null) {
            return unknown;
        }

        try {
            boolean on = (boolean) enabled.invokeExact();
            if (on && !told) {
                told = true;
                LOGGER.info("Frame7: Gnetum saves the HUD already, so the saved HUD and player list of Frame7 stay off while it does");
            }

            return on;
        } catch (Throwable e) {
            unknown(e);
            return true;
        }
    }
}
