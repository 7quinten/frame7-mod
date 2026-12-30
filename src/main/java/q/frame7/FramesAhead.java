package q.frame7;

public final class FramesAhead {
    private static final long EVERY = 250_000_000L;
    private static final float BUSY_CARD = 0.25F;
    private static final float FREE_CARD = 0.16F;
    private static final long SLOW_FRAME = 4_000_000L;

    public static boolean allowed = true;
    public static int slots = 2;
    public static int depth = 2;
    public static boolean exactFences;
    public static long handovers;
    public static boolean afterHandover;
    public static boolean fenceForLastHandover;
    public static boolean windowReady = true;
    public static long completed;

    public static float waiting;
    public static boolean cardBound;

    private static long windowStart = System.nanoTime();
    private static long waited;
    private static int frames;

    private FramesAhead() {
    }

    public static void widened() {
        slots = 3;
        depth = 3;
        exactFences = true;
    }

    public static void widenedVulkan() {
        slots = 3;
        windowReady = false;
        exactFences = true;
    }

    public static void submitted(long waitNs) {
        waited += waitNs;
        frames++;
        long now = System.nanoTime();
        long span = now - windowStart;
        if (span >= EVERY) {
            waiting = (float) waited / span;
            boolean slow = span / frames > SLOW_FRAME;
            cardBound = slow && waiting > (cardBound ? FREE_CARD : BUSY_CARD);
            windowStart = now;
            waited = 0L;
            frames = 0;
        }

        depth = allowed && slots == 3 && windowReady && RenderCache.enabled && !cardBound ? 3 : 2;
    }
}
