package q.frame7;

import com.mojang.logging.LogUtils;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import org.jspecify.annotations.Nullable;

public final class FpsCounter {
    private static final long WINDOW = 5_000_000_000L;
    private static final long RECENT = 500_000_000L;
    private static final long EVERY = 500_000_000L;

    public double smooth;
    public double average;
    public double low1;
    public double low01;

    private long[] ended = new long[1 << 12];
    private long[] took = new long[1 << 12];
    private long[] slowest = new long[1 << 12];
    private int first;
    private int size;
    private long sum;
    private long lastFrame = -1L;
    private long lastUpdate;

    public boolean frame(long now) {
        if (this.lastFrame != -1L) {
            if (this.size == this.ended.length) {
                this.grow();
            }

            int at = this.first + this.size++ & this.ended.length - 1;
            this.ended[at] = now;
            this.took[at] = now - this.lastFrame;
            this.sum += now - this.lastFrame;
        }

        this.lastFrame = now;
        while (this.size > 0 && now - this.ended[this.first] > WINDOW) {
            this.sum -= this.took[this.first];
            this.first = this.first + 1 & this.ended.length - 1;
            this.size--;
        }

        if (now - this.lastUpdate < EVERY) {
            return false;
        }

        this.lastUpdate = now;
        if (this.size == 0) {
            this.smooth = this.average = this.low1 = this.low01 = 0.0;
            return true;
        }

        this.average = this.size * 1_000_000_000L / (double) this.sum;
        int mask = this.ended.length - 1;
        for (int i = 0; i < this.size; i++) {
            this.slowest[i] = this.took[this.first + i & mask];
        }

        int most = count(this.size, 1.0);
        this.low1 = this.low(this.size, most);
        this.low01 = this.low(most, count(this.size, 0.1));
        long recent = 0L;
        int frames = 0;
        for (int i = this.size - 1; i >= 0 && now - this.ended[this.first + i & mask] <= RECENT; i--) {
            recent += this.took[this.first + i & mask];
            frames++;
        }

        this.smooth = frames == 0 ? 0.0 : 1.0E9 / ((double) recent / frames);
        return true;
    }

    private static int count(int size, double percent) {
        return Math.max(1, (int) Math.ceil(size * (percent / 100.0)));
    }

    private double low(int size, int count) {
        toFront(this.slowest, size, count);
        long time = 0L;
        for (int i = 0; i < count; i++) {
            time += this.slowest[i];
        }

        return 1.0E9 / ((double) time / count);
    }

    static void toFront(long[] values, int size, int count) {
        int from = 0;
        int to = size - 1;
        while (from < to) {
            long middle = values[from + to >>> 1];
            int i = from;
            int j = to;
            while (i <= j) {
                while (values[i] > middle) {
                    i++;
                }

                while (values[j] < middle) {
                    j--;
                }

                if (i <= j) {
                    long swap = values[i];
                    values[i++] = values[j];
                    values[j--] = swap;
                }
            }

            if (count - 1 <= j) {
                to = j;
            } else if (count - 1 >= i) {
                from = i;
            } else {
                return;
            }
        }
    }

    private void grow() {
        int length = this.ended.length;
        long[] ended = new long[length * 2];
        long[] took = new long[length * 2];
        for (int i = 0; i < this.size; i++) {
            ended[i] = this.ended[this.first + i & length - 1];
            took[i] = this.took[this.first + i & length - 1];
        }

        this.ended = ended;
        this.took = took;
        this.slowest = new long[length * 2];
        this.first = 0;
    }

    public static boolean enabled = true;
    private static final FpsCounter COUNTER = new FpsCounter();
    private static VarHandle @Nullable [] shown;
    private static boolean unknown;

    public static boolean replace(Object counter) {
        if (!enabled || unknown) {
            return false;
        }

        if (shown == null) {
            try {
                MethodHandles.Lookup lookup = MethodHandles.privateLookupIn(counter.getClass(), MethodHandles.lookup());
                String[] names = {"cachedSmoothFps", "cachedAverageFps", "cachedOnePercentLowFps", "cachedPointOnePercentLowFps"};
                VarHandle[] found = new VarHandle[names.length];
                for (int i = 0; i < names.length; i++) {
                    found[i] = lookup.findVarHandle(counter.getClass(), names[i], double.class);
                }

                shown = found;
            } catch (ReflectiveOperationException e) {
                unknown = true;
                LogUtils.getLogger().info("Frame7: Sodium Extra's fps counter is a version it doesn't know, so it is left alone");
                return false;
            }
        }

        if (COUNTER.frame(System.nanoTime())) {
            shown[0].set(counter, COUNTER.smooth);
            shown[1].set(counter, COUNTER.average);
            shown[2].set(counter, COUNTER.low1);
            shown[3].set(counter, COUNTER.low01);
        }

        return true;
    }
}
