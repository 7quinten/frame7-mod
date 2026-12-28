package q.frame7;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class ParticleCollisions {
    public static boolean enabled = true;
    public static boolean verify;
    public static long kept;
    public static long scanned;
    public static long blocked;
    public static long checked;
    public static long wrong;

    private static final int FREE = 1;
    private static final int AIR = 2;
    private static final int BLOCKED = 3;
    private static final int AHEAD = 3;

    private static final int CACHE = 32;
    private static final long[] CACHE_KEY = new long[CACHE];
    private static final long[] CACHE_ROUND = new long[CACHE];
    private static final BlockGetter[] CACHE_CHUNK = new BlockGetter[CACHE];
    private static Level cacheLevel;
    private static long round = 1L;
    private static boolean ticking;

    private static final BlockPos.MutableBlockPos POS = new BlockPos.MutableBlockPos();

    private ParticleCollisions() {
    }

    public static final class Memo {
        private Level level;
        private int verdict;
        private int x0, y0, z0, x1, y1, z1;
        private int chunks;
        private final int[] chunkX = new int[4];
        private final int[] chunkZ = new int[4];
        private final BlockGetter[] chunk = new BlockGetter[4];
        private int sections;
        private final LevelChunkSection[] section = new LevelChunkSection[8];
        private final int[] edits = new int[8];
    }

    public static boolean free(Memo memo, Level level, AABB box, Vec3 movement) {
        double minX = box.minX, minY = box.minY, minZ = box.minZ, maxX = box.maxX, maxY = box.maxY, maxZ = box.maxZ;
        if (movement.x < 0.0) {
            minX += movement.x;
        } else if (movement.x > 0.0) {
            maxX += movement.x;
        }
        if (movement.y < 0.0) {
            minY += movement.y;
        } else if (movement.y > 0.0) {
            maxY += movement.y;
        }
        if (movement.z < 0.0) {
            minZ += movement.z;
        } else if (movement.z > 0.0) {
            maxZ += movement.z;
        }

        int x0 = Mth.floor(minX - 1.0E-7) - 1;
        int x1 = Mth.floor(maxX + 1.0E-7) + 1;
        int y0 = Mth.floor(minY - 1.0E-7) - 1;
        int y1 = Mth.floor(maxY + 1.0E-7) + 1;
        int z0 = Mth.floor(minZ - 1.0E-7) - 1;
        int z1 = Mth.floor(maxZ + 1.0E-7) + 1;
        if (memo.level == level) {
            boolean same = memo.x0 == x0 && memo.y0 == y0 && memo.z0 == z0 && memo.x1 == x1 && memo.y1 == y1 && memo.z1 == z1;
            if (same && memo.verdict == BLOCKED) {
                blocked++;
                return false;
            }
            boolean inside = memo.verdict == AIR
                ? x0 >= memo.x0 && y0 >= memo.y0 && z0 >= memo.z0 && x1 <= memo.x1 && y1 <= memo.y1 && z1 <= memo.z1
                : same;
            if (inside && unchanged(memo, level)) {
                kept++;
                return true;
            }
        }

        scanned++;
        return scan(memo, level, x0, y0, z0, x1, y1, z1, movement.y);
    }

    private static boolean scan(Memo memo, Level level, int x0, int y0, int z0, int x1, int y1, int z1, double dy) {
        memo.level = level;
        memo.x0 = x0;
        memo.y0 = y0;
        memo.z0 = z0;
        memo.x1 = x1;
        memo.y1 = y1;
        memo.z1 = z1;
        memo.chunks = 0;
        memo.sections = 0;
        memo.verdict = BLOCKED;
        if ((x1 - x0 + 1) * (y1 - y0 + 1) * (z1 - z0 + 1) > 64) {
            return false;
        }

        boolean allAir = true;
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                int column = chunk(memo, level, x >> 4, z >> 4);
                if (column < 0) {
                    return false;
                }
                BlockGetter chunk = memo.chunk[column];
                for (int y = y0; y <= y1; y++) {
                    if (chunk == null) {
                        continue;
                    }
                    POS.set(x, y, z);
                    BlockState state = chunk.getBlockState(POS);
                    int type = (x == x0 || x == x1 ? 1 : 0) + (y == y0 || y == y1 ? 1 : 0) + (z == z0 || z == z1 ? 1 : 0);
                    if (!state.isAir()) {
                        allAir = false;
                        boolean skipped = type == 3 || type == 1 && !state.hasLargeCollisionShape() || type == 2 && !state.is(Blocks.MOVING_PISTON);
                        if (!skipped) {
                            return false;
                        }
                    }
                    if (!section(memo, chunk, y)) {
                        return false;
                    }
                }
            }
        }

        memo.verdict = FREE;
        if (allAir && dy != 0.0) {
            memo.verdict = AIR;
            for (int k = 0; k < AHEAD; k++) {
                int y = dy > 0.0 ? memo.y1 + 1 : memo.y0 - 1;
                int sections = memo.sections;
                if (!airLayer(memo, level, x0, x1, z0, z1, y)) {
                    memo.sections = sections;
                    break;
                }
                if (dy > 0.0) {
                    memo.y1 = y;
                } else {
                    memo.y0 = y;
                }
            }
        }
        return true;
    }

    private static boolean airLayer(Memo memo, Level level, int x0, int x1, int z0, int z1, int y) {
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                int column = chunk(memo, level, x >> 4, z >> 4);
                if (column < 0) {
                    return false;
                }
                BlockGetter chunk = memo.chunk[column];
                if (chunk == null) {
                    continue;
                }
                POS.set(x, y, z);
                if (!chunk.getBlockState(POS).isAir() || !section(memo, chunk, y)) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean unchanged(Memo memo, Level level) {
        for (int i = 0; i < memo.chunks; i++) {
            if (lookup(level, memo.chunkX[i], memo.chunkZ[i]) != memo.chunk[i]) {
                return false;
            }
        }
        for (int i = 0; i < memo.sections; i++) {
            if (((SectionEdits) memo.section[i]).frame7$edits() != memo.edits[i]) {
                return false;
            }
        }
        return true;
    }

    private static int chunk(Memo memo, Level level, int chunkX, int chunkZ) {
        for (int i = 0; i < memo.chunks; i++) {
            if (memo.chunkX[i] == chunkX && memo.chunkZ[i] == chunkZ) {
                return i;
            }
        }
        BlockGetter chunk = lookup(level, chunkX, chunkZ);
        if (chunk != null && !(chunk instanceof ChunkAccess) || memo.chunks == 4) {
            return -1;
        }
        memo.chunkX[memo.chunks] = chunkX;
        memo.chunkZ[memo.chunks] = chunkZ;
        memo.chunk[memo.chunks] = chunk;
        return memo.chunks++;
    }

    public static void ticking(boolean on) {
        ticking = on;
        round++;
    }

    private static BlockGetter lookup(Level level, int chunkX, int chunkZ) {
        if (!ticking) {
            return level.getChunkForCollisions(chunkX, chunkZ);
        }
        long key = (long) chunkX << 32 | chunkZ & 0xFFFFFFFFL;
        int slot = (chunkX * 31 + chunkZ) & (CACHE - 1);
        if (cacheLevel == level && CACHE_ROUND[slot] == round && CACHE_KEY[slot] == key) {
            return CACHE_CHUNK[slot];
        }
        if (cacheLevel != level) {
            cacheLevel = level;
            round++;
        }
        BlockGetter chunk = level.getChunkForCollisions(chunkX, chunkZ);
        CACHE_KEY[slot] = key;
        CACHE_ROUND[slot] = round;
        CACHE_CHUNK[slot] = chunk;
        return chunk;
    }

    private static boolean section(Memo memo, BlockGetter getter, int y) {
        ChunkAccess chunk = (ChunkAccess) getter;
        int index = chunk.getSectionIndex(y);
        if (index < 0 || index >= chunk.getSectionsCount()) {
            return true;
        }
        LevelChunkSection section = chunk.getSection(index);
        for (int i = 0; i < memo.sections; i++) {
            if (memo.section[i] == section) {
                return true;
            }
        }
        if (memo.sections == 8) {
            return false;
        }
        memo.section[memo.sections] = section;
        memo.edits[memo.sections++] = ((SectionEdits) section).frame7$edits();
        return true;
    }
}
