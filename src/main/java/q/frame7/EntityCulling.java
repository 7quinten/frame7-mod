package q.frame7;

import com.mojang.logging.LogUtils;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.entity.Entity;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

final class EntityCulling {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static @Nullable MethodHandle culled;
    private static @Nullable MethodHandle forcedVisible;
    private static @Nullable MethodHandle setOutOfCamera;
    private static boolean unknown;

    static {
        if (FabricLoader.getInstance().isModLoaded("entityculling")) {
            try {
                Class<?> cullable = Class.forName("dev.tr7zw.entityculling.access.Cullable");
                MethodHandles.Lookup lookup = MethodHandles.publicLookup();
                MethodType question = MethodType.methodType(boolean.class, Entity.class);
                culled = lookup.findVirtual(cullable, "isCulled", MethodType.methodType(boolean.class)).asType(question);
                forcedVisible = lookup.findVirtual(cullable, "isForcedVisible", MethodType.methodType(boolean.class)).asType(question);
                setOutOfCamera = lookup.findVirtual(cullable, "setOutOfCamera", MethodType.methodType(void.class, boolean.class))
                    .asType(MethodType.methodType(void.class, Entity.class, boolean.class));
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                unknown(e);
            }
        }
    }

    private EntityCulling() {
    }

    private static void unknown(Throwable e) {
        unknown = true;
        setOutOfCamera = null;
        LOGGER.warn("Frame7: unknown Entity Culling version, so far players are drawn the normal way", e);
    }

    static boolean fits() {
        return !unknown;
    }

    static boolean drawn(Entity entity) {
        if (setOutOfCamera == null) {
            return !unknown;
        }

        try {
            if ((boolean) culled.invokeExact(entity) && !(boolean) forcedVisible.invokeExact(entity)) {
                return false;
            }

            setOutOfCamera.invokeExact(entity, false);
            return true;
        } catch (Throwable e) {
            unknown(e);
            return false;
        }
    }
}
