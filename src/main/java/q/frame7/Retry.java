package q.frame7;

final class Retry {
    private static final int MOST = 3;
    private static final long REST = 5_000_000_000L;
    private static final long FORGET = 600_000_000_000L;

    private int failures;
    private long failedAt;
    private boolean resting;

    boolean isOff() {
        if (this.failures >= MOST) {
            return true;
        }

        return this.resting && (this.resting = System.nanoTime() - this.failedAt < REST);
    }

    String failed() {
        long now = System.nanoTime();
        if (this.failures < MOST && this.failures > 0 && now - this.failedAt > FORGET) {
            this.failures = 0;
        }

        this.failures++;
        this.failedAt = now;
        this.resting = true;
        return this.failures >= MOST ? "failed and is off until the game restarts" : "failed and tries again in 5 seconds";
    }
}
