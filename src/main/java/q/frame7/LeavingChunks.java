package q.frame7;

import it.unimi.dsi.fastutil.ints.Int2ObjectLinkedOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.ChunkPos;
import org.jspecify.annotations.Nullable;

public final class LeavingChunks {
    public static boolean enabled = true;
    private static final long LEAST = 300_000L;
    private static final long LONGEST = 100_000_000L;

    private static final Int2ObjectLinkedOpenHashMap<Runnable> WAITING = new Int2ObjectLinkedOpenHashMap<>();
    @Nullable
    private static ClientLevel level;
    private static long since;
    private static long lastFrame;
    public static long spread;

    private LeavingChunks() {
    }

    public static boolean later(ChunkPos pos, Runnable work) {
        ClientLevel now = Minecraft.getInstance().level;
        if (!enabled || !RenderCache.enabled || now == null) {
            return false;
        }

        check(now);
        if (WAITING.isEmpty()) {
            since = System.nanoTime();
        }

        Runnable before = WAITING.put(place(now, pos.x(), pos.z()), work);
        if (before != null) {
            before.run();
        }

        return true;
    }

    public static void arriving(int x, int z) {
        ClientLevel now = Minecraft.getInstance().level;
        if (!WAITING.isEmpty() && now != null) {
            check(now);
            Runnable work = WAITING.remove(place(now, x, z));
            if (work != null) {
                work.run();
            }
        }
    }

    public static void all() {
        ClientLevel now = Minecraft.getInstance().level;
        if (now != null) {
            check(now);
        }

        while (!WAITING.isEmpty()) {
            WAITING.removeFirst().run();
        }
    }

    public static void frame() {
        long now = System.nanoTime();
        long budget = Math.max(LEAST, (now - lastFrame) / 10);
        lastFrame = now;
        if (WAITING.isEmpty()) {
            return;
        }

        ClientLevel current = Minecraft.getInstance().level;
        if (current == null) {
            WAITING.clear();
            level = null;
            return;
        }

        check(current);
        boolean everything = !enabled || !RenderCache.enabled || now - since > LONGEST;
        while (!WAITING.isEmpty() && (everything || System.nanoTime() - now < budget)) {
            WAITING.removeFirst().run();
            spread++;
        }
    }

    private static void check(ClientLevel now) {
        if (now != level) {
            WAITING.clear();
            level = now;
        }
    }

    private static int place(ClientLevel level, int x, int z) {
        return level.getChunkSource().storage.getIndex(x, z);
    }
}
