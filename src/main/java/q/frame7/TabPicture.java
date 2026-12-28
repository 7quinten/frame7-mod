package q.frame7;

import com.mojang.blaze3d.platform.Window;
import com.mojang.logging.LogUtils;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.GameRenderer;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

public final class TabPicture {
    public static boolean enabled = true;
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int REFRESH = 4;

    private static final GuiPicture PICTURE = new GuiPicture("Frame7 player list");
    private static @Nullable Patches patches;
    private static @Nullable Patches nextPatches;

    private static boolean stale = true;
    private static long refreshAt;
    private static boolean laidOut;
    private static boolean drawThisFrame;
    private static boolean broken;

    private TabPicture() {
    }

    public static void toggled() {
        stale = true;
    }

    public static void changed() {
        refreshAt = 0L;
    }

    public static void extract(GuiGraphicsExtractor graphics, boolean hearts, Consumer<GuiGraphicsExtractor> list) {
        if (!RenderCache.enabled || !enabled || broken || Gnetum.savesHud()) {
            stale = true;
            list.accept(graphics);
            return;
        }

        try {
            Minecraft client = Minecraft.getInstance();
            Window window = client.getWindow();
            boolean atOnce = stale || !PICTURE.fits(window) || client.gui.overlay() != null;
            if (atOnce || !laidOut && RenderCache.tick >= refreshAt) {
                list.accept(PICTURE.canvas(client, graphics));
                nextPatches = Patches.of(PICTURE, window, graphics.guiWidth(), graphics.guiHeight());
                laidOut = true;
                refreshAt = RenderCache.tick + (hearts ? 1 : REFRESH);
                drawThisFrame = atOnce;
            } else {
                drawThisFrame = laidOut;
            }

            if (drawThisFrame) {
                PICTURE.fit(window);
                patches = nextPatches;
                stale = false;
            }

            if (patches != null) {
                graphics.guiRenderState.addGuiElement(patches);
            }
        } catch (Throwable e) {
            fail(e);
            list.accept(graphics);
        }
    }

    public static void draw(GameRenderer gameRenderer) {
        if (!drawThisFrame) {
            return;
        }

        drawThisFrame = false;
        laidOut = false;
        try {
            PICTURE.draw(gameRenderer);
        } catch (Throwable e) {
            fail(e);
        }
    }

    public static void forget() {
        stale = true;
        laidOut = false;
        drawThisFrame = false;
        patches = null;
        nextPatches = null;
    }

    private static void fail(Throwable e) {
        LOGGER.error("Frame7: the saved player list failed and is off until the game restarts", e);
        broken = true;
        drawThisFrame = false;
    }
}
