package q.frame7;

import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL11C;

public final class FewerSwitches {
    private static final float PER_REFRESH = Float.parseFloat(System.getProperty("frame7.perRefresh", "2"));
    private static final float START = 2.0F;
    private static final float STOP = 1.5F;
    private static final float FLOOR = 1.1F;
    private static final long PACE_EVERY = 200_000_000L;
    private static final long REFRESH_EVERY = 1_000_000_000L;

    public static boolean enabled = "true".equals(System.getProperty("frame7.fewerSwitches"));
    public static long shown;
    public static long unseen;

    private static boolean noVsync;
    private static boolean active;
    private static boolean skipped;
    private static long between;
    private static long refreshAt;
    private static long due;
    private static long paceFrom;
    private static int paceFrames;
    private static long paceShowing;

    private FewerSwitches() {
    }

    public static void configured(boolean immediate) {
        noVsync = immediate;
        refreshAt = 0L;
    }

    public static void showing(long nanos) {
        paceShowing += nanos;
    }

    public static boolean skip() {
        skipped = false;
        if (!enabled || !noVsync || !RenderCache.enabled) {
            active = false;
            return false;
        }

        long now = System.nanoTime();
        if (refreshAt == 0L || now - refreshAt > REFRESH_EVERY) {
            refreshAt = now;
            var monitor = Minecraft.getInstance().getWindow().findBestMonitor();
            float rate = monitor == null ? 0.0F : monitor.currentMode().getRefreshRate();
            between = rate > 1.0F ? (long) (1.0E9F / rate / PER_REFRESH) : 0L;
        }

        paceFrames++;
        long span = now - paceFrom;
        if (span > PACE_EVERY) {
            double perSwitch = (double) between * paceFrames;
            active = perSwitch / Math.max(span - paceShowing, 1L) >= (active ? STOP : START) && perSwitch / span >= FLOOR;
            paceFrom = now;
            paceFrames = 0;
            paceShowing = 0L;
        }

        if (!active || now - due >= 0L || due - now > between) {
            due = active && now - due >= 0L && now - due <= between ? due + between : now + between;
            shown++;
            return false;
        }

        skipped = true;
        unseen++;
        return true;
    }

    public static boolean leftOut() {
        if (skipped) {
            GL11C.glFlush();
        }

        return skipped;
    }

    public static String state() {
        return !enabled ? "every frame" : !active ? "every frame (clean is on, but not possible or not useful here)"
            : String.format(java.util.Locale.ROOT, "clean, at most %.0f per second; since the start %d shown, %d drawn only", 1.0E9 / between, shown, unseen);
    }
}
