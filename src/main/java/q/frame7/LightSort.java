package q.frame7;

import java.util.Arrays;

public final class LightSort {
    private static final int SHORTEST = 36;
    private static final int LONGEST = 128;
    private static final int DIGIT_BITS = 6;
    private static final int MASK = (1 << DIGIT_BITS) - 1;
    private static final ThreadLocal<LightSort> INSTANCE = ThreadLocal.withInitial(LightSort::new);

    private final int[] count = new int[MASK + 2];
    private final int[] first = new int[LONGEST];
    private final int[] second = new int[LONGEST];

    private LightSort() {
    }

    public static boolean sort(int[] order, int[] keys) {
        int n = order.length;
        return n >= SHORTEST && n <= LONGEST && keys.length == n && RenderCache.enabled && INSTANCE.get().run(order, keys, n);
    }

    private boolean run(int[] order, int[] keys, int n) {
        int[] from = this.first;
        int[] to = this.second;
        int[] count = this.count;
        int min = Integer.MAX_VALUE;
        int max = Integer.MIN_VALUE;
        for (int i = 0; i < n; i++) {
            if (order[i] != i) {
                return false;
            }

            from[i] = i;
            min = Math.min(min, keys[i]);
            max = Math.max(max, keys[i]);
        }

        int bits = Integer.SIZE - Integer.numberOfLeadingZeros(max - min);
        for (int shift = 0; shift < bits; shift += DIGIT_BITS) {
            Arrays.fill(count, 0);
            for (int i = 0; i < n; i++) {
                count[(keys[i] - min >>> shift & MASK) + 1]++;
            }

            for (int i = 1; i <= MASK; i++) {
                count[i] += count[i - 1];
            }

            for (int i = 0; i < n; i++) {
                int number = from[i];
                to[count[keys[number] - min >>> shift & MASK]++] = number;
            }

            int[] swap = from;
            from = to;
            to = swap;
        }

        System.arraycopy(from, 0, order, 0, n);
        return true;
    }
}
