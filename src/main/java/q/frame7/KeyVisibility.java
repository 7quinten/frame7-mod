package q.frame7;

import java.util.Arrays;
import java.util.BitSet;

final class KeyVisibility {
    static final int CAPACITY = 1024;
    static final int BYTES = CAPACITY / 8;
    private final BitSet occupied = new BitSet(CAPACITY);
    final int[] words = new int[CAPACITY / Integer.SIZE];

    int acquire() {
        int id = occupied.nextClearBit(0);
        if (id >= CAPACITY) {
            return -1;
        }
        occupied.set(id);
        return id;
    }

    void release(int id) {
        occupied.clear(id);
        words[id >>> 5] &= ~(1 << (id & 31));
    }

    void beginFrame() {
        Arrays.fill(words, 0);
    }

    void show(int id) {
        words[id >>> 5] |= 1 << (id & 31);
    }

    void clear() {
        occupied.clear();
        beginFrame();
    }

    static int packed(int id, int level) {
        return (id << 3) | level;
    }

    static boolean reusable(int previousLevel, int level, boolean hasNow, boolean hasNext) {
        return previousLevel == level && hasNow && hasNext;
    }

    static final class Visit {
        private long lastTick = -1;
        private long lastNanos;
        private double x, y, z;

        void record(long tick, long nanos, double x, double y, double z) {
            this.lastTick = tick;
            this.lastNanos = nanos;
            this.x = x;
            this.y = y;
            this.z = z;
        }

        boolean samePosition(double x, double y, double z) {
            return this.x == x && this.y == y && this.z == z;
        }

        boolean recent(long tick, long nanos) {
            long elapsedNanos = nanos - this.lastNanos;
            return this.lastTick == tick && elapsedNanos >= 0 && elapsedNanos < 50_000_000L;
        }
    }
}
