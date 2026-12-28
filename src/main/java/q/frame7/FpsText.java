package q.frame7;

import com.mojang.logging.LogUtils;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

public final class FpsText {
    private static final Logger LOGGER = LogUtils.getLogger();
    public static boolean enabled = true;
    public static long saved;

    private static final @Nullable MethodHandle DRAW = find();
    private static boolean inPicture;
    private static boolean drawing;
    private static boolean broken;

    private FpsText() {
    }

    private static @Nullable MethodHandle find() {
        if (!FabricLoader.getInstance().isModLoaded("sodium-extra")) {
            return null;
        }

        try {
            return MethodHandles.publicLookup().findStatic(
                Class.forName("me.flashyreese.mods.sodiumextra.client.SodiumExtraClientMod"), "onHudRender",
                MethodType.methodType(void.class, GuiGraphicsExtractor.class, DeltaTracker.class)
            );
        } catch (ReflectiveOperationException | LinkageError e) {
            LOGGER.info("Frame7: Sodium Extra's text can't be saved in this version of it, so it is drawn the normal way");
            return null;
        }
    }

    static boolean possible(Minecraft client) {
        return enabled && DRAW != null && !broken && client.gui.screen() == null && !client.debugEntries.isOverlayVisible();
    }

    static void layOut(GuiGraphicsExtractor canvas, DeltaTracker deltaTracker) {
        inPicture = false;
        if (!possible(Minecraft.getInstance())) {
            return;
        }

        drawing = true;
        try {
            DRAW.invokeExact(canvas, deltaTracker);
            inPicture = true;
        } catch (Throwable e) {
            broken = true;
            LOGGER.error("Frame7: saving Sodium Extra's text failed, it is drawn the normal way from now on", e);
        } finally {
            drawing = false;
        }
    }

    static void forget() {
        inPicture = false;
    }

    public static boolean alreadyShown() {
        if (drawing || !inPicture || !HudPicture.shown()) {
            return false;
        }

        saved++;
        return true;
    }
}
