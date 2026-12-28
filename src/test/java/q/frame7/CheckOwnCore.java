package q.frame7;

import java.util.List;

public final class CheckOwnCore {
    private static long seen(long millis) {
        long processors = 0L;
        double work = 1.0;
        for (long end = System.nanoTime() + millis * 1_000_000L, n = 0; System.nanoTime() < end; n++) {
            work += Math.sqrt(work + n);
            processors |= 1L << OwnCore.processor();
            if (n % 500 == 0) {
                Thread.yield();
            }
        }
        return work < 0 ? -1 : processors;
    }

    private static void expect(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(what);
        }
        System.out.println("PASS " + what);
    }

    public static void main(String[] args) {
        List<Long> pairs = List.of(0b11L, 0b1100L, 0b110000L, 0b11000000L), singles = List.of(1L, 2L, 4L, 8L, 16L, 32L, 64L, 128L);
        expect(OwnCore.without(0xFFL, pairs) == 0xFCL, "both processors of the core are left out");
        expect(OwnCore.without(0xFFL, singles) == 0xFEL, "without hyperthreading only processor 0");
        expect(OwnCore.without(0x3FL, pairs) == 0L, "too few processors: nothing is left out");
        expect(OwnCore.without(0xFCL, pairs) == 0xFCL, "a game that already stays off it keeps what it has");
        OwnCore.apply(false);
        OwnCore.only(1L);
        expect(seen(150) == 1L, "the thread starts out stuck on processor 0");
        OwnCore.apply(true);
        expect(OwnCore.on(), "Windows accepts the change");
        long away = seen(400);
        System.out.println("used while kept away: " + Long.toBinaryString(away));
        expect((away & 0b11L) == 0L, "never on processor 0 or 1 after that");
        OwnCore.apply(false);
        OwnCore.only(1L);
        expect(seen(150) == 1L, "after letting go it may run on processor 0 again");
        OwnCore.apply(false);
    }
}
