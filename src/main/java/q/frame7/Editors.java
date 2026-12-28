package q.frame7;

import com.mojang.logging.LogUtils;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.entity.Display;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

final class Editors {
    private static final Logger LOGGER = LogUtils.getLogger();
    static final boolean INSTALLED = FabricLoader.getInstance().isModLoaded("axiom");
    @Nullable
    private static MethodHandle selectedDisplay = find();

    private Editors() {
    }

    @Nullable
    private static MethodHandle find() {
        if (!INSTALLED) {
            return null;
        }

        try {
            Class<?> gizmos = Class.forName("com.moulberry.axiom.displayentity.DisplayEntityManipulator");
            return MethodHandles.publicLookup().findStatic(gizmos, "getActiveDisplayEntity", MethodType.methodType(Display.class));
        } catch (ReflectiveOperationException | LinkageError e) {
            LOGGER.warn("Frame7: unknown Axiom version, a display may only move once its gizmo is released", e);
            return null;
        }
    }

    static boolean holds(Display display) {
        if (selectedDisplay == null) {
            return false;
        }

        try {
            Display selected = (Display) selectedDisplay.invokeExact();
            return selected != null && display.getRootVehicle() == selected;
        } catch (Throwable e) {
            LOGGER.warn("Frame7: Axiom's selected display can't be read", e);
            selectedDisplay = null;
            return false;
        }
    }
}
