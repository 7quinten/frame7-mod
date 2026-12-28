package q.frame7;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.Arrays;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;

public final class Weather {
    public static boolean enabled = true;
    public static boolean verify;
    public static long hits;
    public static long misses;
    public static long checked;
    public static long wrong;

    private static final Biome.Precipitation[] KINDS = Biome.Precipitation.values();
    private static final int NOTHING = Integer.MIN_VALUE;
    private static final int KEEP = 2;

    private static final Long2ObjectOpenHashMap<Chunk> CHUNKS = new Long2ObjectOpenHashMap<>();
    private static ClientLevel level;
    private static Thread thread;
    private static boolean gathering;
    private static long frame;
    private static Chunk current;

    private Weather() {
    }

    private static final class Chunk {
        private final int x;
        private final int z;
        private final LevelChunk[] around = new LevelChunk[9];
        private final int[] height = new int[256];
        private final byte[] kind = new byte[256];
        private long checkedFrame = -1L;

        private Chunk(int x, int z) {
            this.x = x;
            this.z = z;
            Arrays.fill(this.height, NOTHING);
        }
    }

    public static boolean hidden() {
        return enabled && RenderCache.enabled && Compat.weatherHidden();
    }

    public static void begin(ClientLevel level) {
        gathering = enabled && RenderCache.enabled;
        if (!gathering) {
            return;
        }

        thread = Thread.currentThread();
        frame++;
        if (level != Weather.level) {
            CHUNKS.clear();
            current = null;
            Weather.level = level;
        }
    }

    public static void end() {
        gathering = false;
    }

    public static boolean active(ClientLevel level) {
        return gathering && level == Weather.level && Thread.currentThread() == thread;
    }

    public static Biome.Precipitation remembered(int x, int y, int z) {
        Chunk chunk = chunk(x >> 4, z >> 4);
        int column = (z & 15) << 4 | x & 15;
        if (chunk.height[column] == y) {
            hits++;
            return KINDS[chunk.kind[column]];
        }

        misses++;
        return null;
    }

    public static void remember(int x, int y, int z, Biome.Precipitation kind) {
        Chunk chunk = current;
        if (chunk.x != x >> 4 || chunk.z != z >> 4) {
            return;
        }

        int column = (z & 15) << 4 | x & 15;
        chunk.height[column] = y;
        chunk.kind[column] = (byte) kind.ordinal();
    }

    public static void check(Biome.Precipitation remembered, Biome.Precipitation vanilla) {
        checked++;
        if (remembered != vanilla) {
            wrong++;
        }
    }

    public static void chunkChanged(int x, int z) {
        if (CHUNKS.isEmpty()) {
            return;
        }

        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                Chunk chunk = CHUNKS.get(ChunkPos.pack(x + dx, z + dz));
                if (chunk != null) {
                    Arrays.fill(chunk.height, NOTHING);
                }
            }
        }
    }

    private static Chunk chunk(int x, int z) {
        Chunk chunk = current;
        if (chunk == null || chunk.x != x || chunk.z != z) {
            long key = ChunkPos.pack(x, z);
            chunk = CHUNKS.get(key);
            if (chunk == null) {
                if (CHUNKS.size() >= 32) {
                    CHUNKS.values().removeIf(old -> Math.abs(old.x - x) > KEEP || Math.abs(old.z - z) > KEEP);
                }

                chunk = new Chunk(x, z);
                CHUNKS.put(key, chunk);
            }

            current = chunk;
        }

        if (chunk.checkedFrame != frame) {
            chunk.checkedFrame = frame;
            ClientChunkCache source = level.getChunkSource();
            boolean same = true;
            for (int i = 0; i < 9; i++) {
                LevelChunk now = source.getChunk(x + i % 3 - 1, z + i / 3 - 1, ChunkStatus.FULL, false);
                if (now != chunk.around[i]) {
                    chunk.around[i] = now;
                    same = false;
                }
            }

            if (!same) {
                Arrays.fill(chunk.height, NOTHING);
            }
        }

        return chunk;
    }
}
