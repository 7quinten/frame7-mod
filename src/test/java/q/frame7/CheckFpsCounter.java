package q.frame7;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

public final class CheckFpsCounter {
    private record Sample(long at, long took) {
    }

    private static double low(ArrayDeque<Sample> samples, double percent) {
        List<Long> sorted = samples.stream().map(Sample::took).sorted(Comparator.reverseOrder()).toList();
        int count = Math.max(1, (int) Math.ceil(sorted.size() * (percent / 100.0)));
        long sum = 0;
        for (int i = 0; i < count; i++) sum += sorted.get(i);
        return 1.0E9 / ((double) sum / count);
    }

    public static void main(String[] args) {
        Random random = new Random(3);
        for (int round = 0; round < 12; round++) {
            long usual = new long[]{125_000, 400_000, 420_000, 1_000_000, 4_166_667, 16_666_667, 33_000_000, 300_000_000}[round % 8];
            FpsCounter counter = new FpsCounter();
            ArrayDeque<Sample> samples = new ArrayDeque<>();
            long now = 1_000_000_000_000L + random.nextInt(), last = -1, updated = 0;
            int updates = 0;
            long mine = 0, theirs = 0, worst = 0;
            for (int i = 0; i < 400_000 && updates < 30; i++) {
                long took = round % 3 == 0 ? usual : (long) (usual * (0.7 + random.nextDouble() * 0.6));
                if (random.nextInt(300) == 0) took += (long) (random.nextDouble() * 12_000_000);
                if (i == 5000) took += 7_000_000_000L;
                now += took;
                long t = System.nanoTime();
                boolean fresh = counter.frame(now);
                t = System.nanoTime() - t;
                if (last != -1) samples.addLast(new Sample(now, now - last));
                last = now;
                while (!samples.isEmpty() && now - samples.peekFirst().at > 5_000_000_000L) samples.removeFirst();
                boolean due = now - updated >= 500_000_000L;
                if (due != fresh) throw new AssertionError("update at frame " + i);
                if (!due) continue;
                updated = now;
                updates++;
                mine += t;
                worst = Math.max(worst, updates > 5 ? t : 0);
                long start = System.nanoTime();
                double[] want;
                if (samples.isEmpty()) {
                    want = new double[4];
                } else {
                    long sum = samples.stream().mapToLong(Sample::took).sum();
                    long at = now;
                    double recent = samples.stream().filter(s -> at - s.at <= 500_000_000L).map(Sample::took).toList().stream().mapToLong(Long::longValue).average().orElse(0);
                    want = new double[]{samples.stream().noneMatch(s -> at - s.at <= 500_000_000L) ? 0 : 1.0E9 / recent, samples.size() * 1_000_000_000L / (double) sum, low(samples, 1.0), low(samples, 0.1)};
                }
                theirs += System.nanoTime() - start;
                double[] got = {counter.smooth, counter.average, counter.low1, counter.low01};
                if (!Arrays.equals(want, got)) throw new AssertionError("round " + round + " frame " + i + ": " + Arrays.toString(want) + " but " + Arrays.toString(got));
            }
            System.out.printf("PASS fps counter at %.0f fps: %d updates the same, %.0f us each (worst %.0f), was %.0f us%n", 1e9 / usual, updates, mine / 1e3 / updates, worst / 1e3, theirs / 1e3 / updates);
        }
    }
}
