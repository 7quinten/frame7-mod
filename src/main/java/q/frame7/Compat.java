package q.frame7;

import com.mojang.logging.LogUtils;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;

final class Compat {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static Object iris;
    private static Method irisShadersInUse;
    private static boolean irisUnknown;
    private static Field moreCullingConfig;
    private static Field signText;
    private static Field itemFrames;
    private static boolean moreCullingUnknown;
    private static Method sodiumExtraOptions;
    private static Field detailSettings;
    private static Field rainSnow;

    static {
        if (FabricLoader.getInstance().isModLoaded("sodium-extra")) {
            try {
                sodiumExtraOptions = Class.forName("me.flashyreese.mods.sodiumextra.client.SodiumExtraClientMod").getMethod("options");
                detailSettings = sodiumExtraOptions.getReturnType().getField("detailSettings");
                rainSnow = detailSettings.getType().getField("rainSnow");
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                sodiumExtraOptions = null;
            }
        }

        if (FabricLoader.getInstance().isModLoaded("iris")) {
            try {
                Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                iris = api.getMethod("getInstance").invoke(null);
                irisShadersInUse = api.getMethod("isShaderPackInUse");
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                irisUnknown(e);
            }
        }

        if (FabricLoader.getInstance().isModLoaded("moreculling")) {
            try {
                moreCullingConfig = Class.forName("ca.fxco.moreculling.MoreCulling").getField("CONFIG");
                signText = moreCullingConfig.getType().getField("signTextCulling");
                itemFrames = moreCullingConfig.getType().getField("useCustomItemFrameRenderer");
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                moreCullingUnknown = true;
                LOGGER.warn("Frame7: unknown More Culling version, so chests, signs and other objects are drawn the vanilla way", e);
            }
        }
    }

    private Compat() {
    }

    static boolean weatherHidden() {
        if (sodiumExtraOptions == null) {
            return false;
        }

        try {
            Object options = sodiumExtraOptions.invoke(null);
            Object details = options == null ? null : detailSettings.get(options);
            return details != null && !rainSnow.getBoolean(details);
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }

    static boolean shaderPackInUse() throws ReflectiveOperationException {
        if (irisUnknown) {
            return true;
        }
        if (irisShadersInUse == null) {
            return false;
        }

        try {
            return (boolean) irisShadersInUse.invoke(iris);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            irisUnknown(e);
            return true;
        }
    }

    private static void irisUnknown(Throwable e) {
        irisUnknown = true;
        LOGGER.warn("Frame7: unknown Iris version, so most of Frame7 stays off, as with a shader pack", e);
    }

    static void withoutViewCulling(Runnable build) throws ReflectiveOperationException {
        if (moreCullingUnknown) {
            throw new NoSuchFieldException("Unknown More Culling version");
        }

        Object config = moreCullingConfig == null ? null : moreCullingConfig.get(null);
        if (config == null) {
            build.run();
            return;
        }

        boolean signs = signText.getBoolean(config);
        boolean frames = itemFrames.getBoolean(config);
        try {
            signText.setBoolean(config, false);
            itemFrames.setBoolean(config, false);
            build.run();
        } finally {
            signText.setBoolean(config, signs);
            itemFrames.setBoolean(config, frames);
        }
    }
}
