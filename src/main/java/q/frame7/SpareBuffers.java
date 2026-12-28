package q.frame7;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import java.util.List;

public final class SpareBuffers {
    private static final long WINDOW = 1_000_000_000L;

    private long windowStart = System.nanoTime();
    private int fewest = Integer.MAX_VALUE;
    private int surplus;

    public boolean tidy(List<GpuBuffer> spares) {
        if (!RenderCache.enabled) {
            return false;
        }

        this.fewest = Math.min(this.fewest, spares.size());
        long now = System.nanoTime();
        if (now - this.windowStart >= WINDOW) {
            this.windowStart = now;
            this.surplus = this.fewest;
            this.fewest = Integer.MAX_VALUE;
        }

        if (this.surplus > 0 && !spares.isEmpty()) {
            this.surplus--;
            spares.remove(0).close();
        }

        return true;
    }
}
