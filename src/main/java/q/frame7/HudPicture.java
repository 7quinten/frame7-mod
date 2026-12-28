package q.frame7;

import com.mojang.blaze3d.platform.Window;
import com.mojang.logging.LogUtils;
import java.util.Arrays;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

public final class HudPicture {
    private static final Logger LOGGER = LogUtils.getLogger();
    public static boolean enabled = true;
    public static int refreshMicros = 8_000;
    public static int slowMicros = 6_000;

    private enum Mode {
        VANILLA,
        LAY_OUT,
        SHOW
    }

    private static final GuiPicture PICTURE = new GuiPicture("Frame7 HUD");
    private static final Watch WATCH = new Watch();
    private static Mode mode = Mode.VANILLA;
    private static @Nullable GuiGraphicsExtractor canvas;

    private static @Nullable Patches patches;
    private static @Nullable Patches nextPatches;
    private static boolean stale = true;
    private static boolean laidOut;
    private static boolean drawThisFrame;
    private static boolean shownThisFrame;
    private static boolean shownLastFrame;
    private static boolean broken;
    private static long laidOutAt;
    private static long lastFrame;
    private static double frameNanos;
    private static boolean slowFrames;

    private HudPicture() {
    }

    public static void begin() {
        mode = Mode.VANILLA;
        Minecraft client = Minecraft.getInstance();
        if (!RenderCache.enabled || !enabled || broken || client.gui.overlay() != null || Gnetum.savesHud()) {
            forget();
            return;
        }

        long now = System.nanoTime();
        if (slow(now)) {
            forget();
            lastFrame = now;
            return;
        }

        long refresh = refreshMicros * 1000L;
        boolean changed = WATCH.changed(client);
        boolean atOnce = changed || stale || !shownLastFrame || !PICTURE.fits(client.getWindow());
        if (atOnce || !laidOut && now - laidOutAt >= refresh) {
            mode = Mode.LAY_OUT;
            laidOutAt = now;
            drawThisFrame = atOnce || now - lastFrame > refresh / 2;
        } else {
            mode = Mode.SHOW;
            drawThisFrame = laidOut;
        }

        lastFrame = now;
    }

    private static boolean slow(long now) {
        if (lastFrame != 0L) {
            long took = Math.min(now - lastFrame, 50_000_000L);
            frameNanos = frameNanos == 0.0 ? took : frameNanos * 0.9 + took * 0.1;
        }

        long limit = slowMicros * 1000L;
        if (limit <= 0L) {
            slowFrames = false;
        } else if (slowFrames) {
            slowFrames = frameNanos > limit * 0.8;
        } else {
            slowFrames = frameNanos > limit;
        }

        return slowFrames;
    }

    public static @Nullable GuiGraphicsExtractor target(GuiGraphicsExtractor screen) {
        return switch (mode) {
            case VANILLA -> screen;
            case LAY_OUT -> {
                if (canvas == null) {
                    canvas = PICTURE.canvas(Minecraft.getInstance(), screen);
                }

                yield canvas;
            }
            case SHOW -> null;
        };
    }

    public static void end(GuiGraphicsExtractor screen, DeltaTracker deltaTracker) {
        Mode done = mode;
        if (done == Mode.LAY_OUT && canvas != null) {
            FpsText.layOut(canvas, deltaTracker);
        }

        mode = Mode.VANILLA;
        canvas = null;
        if (done == Mode.VANILLA) {
            return;
        }

        Window window = Minecraft.getInstance().getWindow();
        if (done == Mode.LAY_OUT) {
            if (!Patches.canSave(PICTURE.state)) {
                LOGGER.warn("Frame7: a mod adds something to the HUD that can't be saved, so the HUD is drawn the normal way until the game restarts");
                broken = true;
                forget();
                return;
            }

            nextPatches = Patches.of(PICTURE, window, screen.guiWidth(), screen.guiHeight());
            laidOut = true;
        }

        if (drawThisFrame) {
            PICTURE.fit(window);
            patches = nextPatches;
            stale = false;
        }

        if (patches != null) {
            screen.guiRenderState.addGuiElement(patches);
        }

        shownThisFrame = true;
    }

    static boolean shown() {
        return shownThisFrame;
    }

    public static void draw(GameRenderer gameRenderer) {
        shownLastFrame = shownThisFrame;
        shownThisFrame = false;
        if (!shownLastFrame) {
            WATCH.clear();
        }

        if (!drawThisFrame) {
            return;
        }

        drawThisFrame = false;
        laidOut = false;
        try {
            PICTURE.draw(gameRenderer);
        } catch (Throwable e) {
            LOGGER.error("Frame7: the saved HUD failed and is off until the game restarts", e);
            broken = true;
        }
    }

    public static void forget() {
        stale = true;
        laidOut = false;
        drawThisFrame = false;
        patches = null;
        nextPatches = null;
        FpsText.forget();
    }

    private static final class Watch {
        private static final int SLOTS = 10;

        private @Nullable Entity camera;
        private @Nullable Screen screen;
        private @Nullable GameType gameType;
        private boolean playerList;
        private boolean text;
        private int slot;
        private float health;
        private float absorption;
        private int food;
        private final ItemStack[] stacks = new ItemStack[SLOTS];
        private final int[] counts = new int[SLOTS];

        boolean changed(Minecraft client) {
            boolean changed = false;
            Entity camera = client.getCameraEntity();
            Screen screen = client.gui.screen();
            GameType gameType = client.gameMode == null ? null : client.gameMode.getPlayerMode();
            boolean playerList = client.options.keyPlayerList.isDown();
            boolean text = FpsText.possible(client);
            if (camera != this.camera || screen != this.screen || gameType != this.gameType || playerList != this.playerList || text != this.text) {
                this.camera = camera;
                this.screen = screen;
                this.gameType = gameType;
                this.playerList = playerList;
                this.text = text;
                changed = true;
            }

            LocalPlayer self = client.player;
            Player player = camera instanceof Player watched ? watched : self;
            if (player == null) {
                return changed;
            }

            int slot = player.getInventory().getSelectedSlot();
            float health = player.getHealth();
            float absorption = player.getAbsorptionAmount();
            int food = player.getFoodData().getFoodLevel();
            if (slot != this.slot || health != this.health || absorption != this.absorption || food != this.food) {
                this.slot = slot;
                this.health = health;
                this.absorption = absorption;
                this.food = food;
                changed = true;
            }

            for (int i = 0; i < SLOTS; i++) {
                ItemStack stack = i < SLOTS - 1 ? player.getInventory().getItem(i) : player.getOffhandItem();
                int count = stack.getCount();
                if (stack != this.stacks[i] || count != this.counts[i]) {
                    this.stacks[i] = stack;
                    this.counts[i] = count;
                    changed = true;
                }
            }

            return changed;
        }

        void clear() {
            if (this.camera != null) {
                this.camera = null;
                this.screen = null;
                Arrays.fill(this.stacks, null);
            }
        }
    }
}
