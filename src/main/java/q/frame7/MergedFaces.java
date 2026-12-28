package q.frame7;

import com.mojang.logging.LogUtils;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.core.BlockPos;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import net.caffeinemc.mods.sodium.client.model.quad.properties.ModelQuadFacing;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.ChunkBuildContext;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.buffers.BakedChunkModelBuilder;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.DefaultTerrainRenderPasses;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.builder.ChunkMeshBufferBuilder;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkMeshFormats;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkVertexEncoder;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.UniformType;
import java.nio.ByteBuffer;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL31C;
import org.lwjgl.system.MemoryUtil;
import org.slf4j.Logger;

public final class MergedFaces {
    private static final Logger LOGGER = LogUtils.getLogger();
    public static final boolean ON = Boolean.parseBoolean(System.getProperty("frame7.merge", "true"));
    public static boolean on() {
        return ON && Backend.openGl();
    }

    public static volatile boolean active = ON;
    private static volatile boolean broken;
    public static volatile double from = Double.parseDouble(System.getProperty("frame7.mergeFrom", "192"));
    public static volatile boolean sweeping = true;
    private static final long BYTES = Long.getLong("frame7.mergeMB", 512L) << 20;
    static final String CELLS = "frame7_Cells";
    public static final net.minecraft.resources.Identifier SHADER = net.minecraft.resources.Identifier.fromNamespaceAndPath("sodium", "blocks/block_layer_opaque");
    private static final int MERGED = 0x80;

    public static final AtomicLong facesIn = new AtomicLong();
    public static final AtomicLong facesOut = new AtomicLong();
    public static final AtomicLong mergedFaces = new AtomicLong();
    public static final AtomicLong mixedLight = new AtomicLong();
    public static final AtomicLong notOpaque = new AtomicLong();
    public static final AtomicLong resent = new AtomicLong();

    public static volatile double unmergeBy = 64.0;
    public static volatile double remergeBy = 64.0;
    private static final double SLOW = 5.0;
    private static volatile double viewBlocks;
    public static final AtomicLong planNanos = new AtomicLong();
    public static volatile boolean remergeAlways;
    public static volatile int perFrame = 2;
    private static final int QUEUED = 64;
    private static final long SWEEP_MS = 100L;

    private static final ConcurrentLinkedQueue<int[]> UPLOADS = new ConcurrentLinkedQueue<>();
    private static volatile int generation;
    private static GpuBuffer cells;
    private static long capacityBytes;
    private static volatile Space space;
    public static final BindGroupLayout LAYOUT = BindGroupLayout.builder().withUniform(CELLS, UniformType.TEXEL_BUFFER, GpuFormat.RGBA32_UINT).build();
    private static volatile boolean full;
    private static boolean reportedFull;

    private static final ConcurrentHashMap<Long, Boolean> BUILT_FAR = new ConcurrentHashMap<>();
    private static final Set<Long> RESENDING = ConcurrentHashMap.newKeySet();
    private static final ConcurrentLinkedQueue<Long> TO_REBUILD = new ConcurrentLinkedQueue<>();
    private static final ConcurrentHashMap<Object, int[]> WAITING = new ConcurrentHashMap<>();
    private static final HashMap<Long, int[]> SHOWN = new HashMap<>();
    private static volatile double cameraX, cameraY, cameraZ;
    private static volatile boolean cameraKnown;
    private static volatile RenderSectionManager manager;
    private static Thread sweeper;

    private static final ThreadLocal<Build> CURRENT = new ThreadLocal<>();

    public interface Sink {
        void frame7$raw(int[] words);

        ChunkVertexEncoder frame7$encoder();

        int frame7$section();
    }

    private static final class Quad {
        final ChunkVertexEncoder.Vertex[] corners = new ChunkVertexEncoder.Vertex[4];
        int bits;
        int cellA = -1, cellB;
        int[] raw;
        int[] canonical;
        int[] sprite;
        int[] spriteAt;
        int diagonal;
        int winding;
        boolean candidate, covered;
        Rect rect;
    }

    private static final class Rect {
        int w, h;
        Quad[] cells;
        int stride;
        boolean written;

        int size() {
            return 1 + this.stride * this.cells.length;
        }
    }

    private record Plan(ChunkMeshBufferBuilder builder, int facing, List<Quad> quads, List<Rect> rects) {
    }

    private static final class Build {
        boolean merging;
        boolean pairing;
        final OpaqueLeaves leaves = new OpaqueLeaves();
        final PlantFaces plants = new PlantFaces();
        int faces;
        ChunkMeshBufferBuilder cutout;
        int generation;
        final Map<ChunkMeshBufferBuilder, Integer> facing = new IdentityHashMap<>();
        final Map<ChunkMeshBufferBuilder, List<Quad>> pending = new IdentityHashMap<>();
        boolean flushing;
        MemorySegment scratch;
        int[] range;
    }

    private static final class Space {
        private final int capacity;
        private int top;
        private final TreeMap<Integer, Integer> free = new TreeMap<>();
        private final java.util.TreeSet<Long> bySize = new java.util.TreeSet<>();
        private long used;

        Space(int capacity) {
            this.capacity = capacity;
        }

        private void addFree(int start, int size) {
            this.free.put(start, size);
            this.bySize.add((long) size << 32 | start);
        }

        private void removeFree(int start, int size) {
            this.free.remove(start);
            this.bySize.remove((long) size << 32 | start);
        }

        synchronized int[] take(int size) {
            Long fit = this.bySize.ceiling((long) size << 32);
            if (fit != null) {
                int start = (int) (long) fit, have = (int) (fit >>> 32);
                this.removeFree(start, have);
                if (have > size) {
                    this.addFree(start + size, have - size);
                }
                this.used += size;
                return new int[]{start, size};
            }
            if (this.top + (long) size > this.capacity) {
                return null;
            }
            int start = this.top;
            this.top += size;
            this.used += size;
            return new int[]{start, size};
        }

        synchronized void give(int[] range) {
            int start = range[0], size = range[1];
            this.used -= size;
            var before = this.free.floorEntry(start);
            if (before != null && before.getKey() + before.getValue() == start) {
                this.removeFree(before.getKey(), before.getValue());
                start = before.getKey();
                size += before.getValue();
            }
            Integer after = this.free.get(range[0] + range[1]);
            if (after != null) {
                this.removeFree(range[0] + range[1], after);
                size += after;
            }
            if (start + size == this.top) {
                this.top = start;
            } else {
                this.addFree(start, size);
            }
        }

        synchronized long used() {
            return this.used;
        }
    }

    private static long key(int x, int y, int z) {
        return net.minecraft.core.SectionPos.asLong(x, y, z);
    }

    public static void begin(ChunkBuildContext context, int chunkX, int chunkY, int chunkZ, double camX, double camY, double camZ) {
        Build build = CURRENT.get();
        if (build == null) {
            build = new Build();
            build.scratch = Arena.ofAuto().allocate(80, 8);
            CURRENT.set(build);
        }

        build.pending.clear();
        build.facing.clear();
        build.leaves.start();
        build.faces = 0;
        build.cutout = null;
        build.flushing = false;
        build.range = null;
        build.generation = generation;
        double dx = (chunkX << 4) + 8 - camX, dy = (chunkY << 4) + 8 - camY, dz = (chunkZ << 4) + 8 - camZ;
        boolean far = dx * dx + dy * dy + dz * dz >= from * from;
        boolean possible = on() && active && !broken && RenderCache.enabled && ChunkMeshFormats.getCurrent() == ChunkMeshFormats.COMPACT;
        FlatWater.begin(possible, dx * dx + dy * dy + dz * dz);
        long key = key(chunkX, chunkY, chunkZ);
        RESENDING.remove(key);
        if (possible) {
            BUILT_FAR.put(key, far && !full);
        } else {
            BUILT_FAR.remove(key);
        }
        build.merging = possible && far && !full;
        build.pairing = possible && PlantFaces.ON && (build.merging || PlantFaces.near);
        if (build.pairing) {
            build.cutout = ((BakedChunkModelBuilder) context.buffers.get(DefaultTerrainRenderPasses.CUTOUT)).getVertexBuffer(ModelQuadFacing.UNASSIGNED);
            build.plants.start();
            build.plants.stacks = PlantFaces.stacking && dx * dx + dy * dy + dz * dz >= PlantFaces.stackFrom * PlantFaces.stackFrom;
        }
        if (!build.merging) {
            return;
        }

        for (var pass : new net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass[]{DefaultTerrainRenderPasses.SOLID, DefaultTerrainRenderPasses.CUTOUT}) {
            BakedChunkModelBuilder builder = (BakedChunkModelBuilder) context.buffers.get(pass);
            for (int f = 0; f < 6; f++) {
                build.facing.put(builder.getVertexBuffer(ModelQuadFacing.VALUES[f]), f);
            }
        }
    }

    public static void leaf(BlockStateModel model, BlockPos origin) {
        Build build = CURRENT.get();
        if (OpaqueLeaves.ON && build != null && build.merging) {
            build.leaves.add(model, origin);
        }
    }

    public static boolean defer(ChunkMeshBufferBuilder buffer, ChunkVertexEncoder.Vertex[] vertices, int bits) {
        Build build = CURRENT.get();
        if (build == null || build.flushing) {
            return false;
        }
        build.faces++;
        if (build.pairing && buffer == build.cutout) {
            build.plants.push((Sink) buffer, build.scratch, vertices, bits);
            return true;
        }
        if (!build.merging || !build.facing.containsKey(buffer)) {
            return false;
        }

        Quad q = new Quad();
        for (int i = 0; i < 4; i++) {
            ChunkVertexEncoder.Vertex v = new ChunkVertexEncoder.Vertex();
            ChunkVertexEncoder.Vertex.copyVertexTo(vertices[i], v);
            q.corners[i] = v;
        }
        q.bits = bits;
        build.pending.computeIfAbsent(buffer, k -> new ArrayList<>()).add(q);
        return true;
    }

    public static void flush() {
        Build build = CURRENT.get();
        if (build == null) {
            return;
        }
        FlatWater.flush();
        if (build.pairing) {
            build.pairing = false;
            build.plants.finish((Sink) build.cutout);
            plantsLess.addAndGet(build.plants.less);
        }
        facesBuilt.addAndGet(build.faces);
        if (!build.merging) {
            return;
        }

        build.flushing = true;
        long started = System.nanoTime();
        try {
            List<Plan> plans = new ArrayList<>();
            int total = 0;
            for (var e : build.pending.entrySet()) {
                Plan plan = plan(build, e.getKey(), build.facing.get(e.getKey()), e.getValue());
                plans.add(plan);
                for (Rect r : plan.rects()) {
                    total += r.size();
                }
            }

            Space room = space;
            int[] range = total == 0 || room == null ? null : room.take(total);
            if (total > 0 && range == null) {
                full = true;
            }
            build.range = range;
            int[] data = range == null ? null : new int[2 + total * 4];
            if (data != null) {
                data[0] = range[0];
                data[1] = build.generation;
            }
            int at = range == null ? 0 : range[0];
            for (Plan plan : plans) {
                at = write(plan, data, range == null ? -1 : range[0], at);
            }
            if (data != null) {
                UPLOADS.add(data);
            }
        } finally {
            build.pending.clear();
            build.merging = false;
            planNanos.addAndGet(System.nanoTime() - started);
        }
    }

    public static void end(Object output) {
        Build build = CURRENT.get();
        if (build == null) {
            return;
        }

        build.pending.clear();
        build.merging = false;
        build.pairing = false;
        if (build.range != null) {
            if (output != null && build.generation == generation) {
                WAITING.put(output, build.range);
            } else {
                giveBack(build.range, build.generation);
            }
            build.range = null;
        }
    }

    private static void giveBack(int[] range, int gen) {
        Space room = space;
        if (room != null && gen == generation) {
            room.give(range);
            if (full && room.used() < room.capacity * 3L / 4L) {
                full = false;
            }
        }
    }

    private static Plan plan(Build build, ChunkMeshBufferBuilder builder, int facing, List<Quad> quads) {
        Sink sink = (Sink) builder;
        int axis = facing % 3;
        int a1 = axis == 0 ? 1 : 0, a2 = axis == 2 ? 1 : 2;

        Map<Integer, int[]> cover = new HashMap<>();
        for (Quad q : quads) {
            float plane = coord(q.corners[0], axis);
            boolean flat = true;
            float lo1 = Float.MAX_VALUE, hi1 = -Float.MAX_VALUE, lo2 = Float.MAX_VALUE, hi2 = -Float.MAX_VALUE;
            for (var v : q.corners) {
                flat &= coord(v, axis) == plane;
                lo1 = Math.min(lo1, coord(v, a1));
                hi1 = Math.max(hi1, coord(v, a1));
                lo2 = Math.min(lo2, coord(v, a2));
                hi2 = Math.max(hi2, coord(v, a2));
            }
            if (!flat) {
                continue;
            }

            int[] grid = cover.computeIfAbsent(Float.floatToRawIntBits(plane), k -> new int[256]);
            for (int b = Math.max(0, (int) Math.floor(lo2)); b < Math.min(16, (int) Math.ceil(hi2)); b++) {
                for (int a = Math.max(0, (int) Math.floor(lo1)); a < Math.min(16, (int) Math.ceil(hi1)); a++) {
                    grid[b * 16 + a]++;
                }
            }
            q.candidate = hi1 - lo1 == 1.0F && hi2 - lo2 == 1.0F && lo1 == Math.floor(lo1) && lo2 == Math.floor(lo2) && lo1 >= 0 && lo1 < 16 && lo2 >= 0 && lo2 < 16;
            if (q.candidate) {
                q.cellA = (int) lo1;
                q.cellB = (int) lo2;
                if (OpaqueLeaves.ON && build.leaves.covers(facing, plane, q.cellA, q.cellB)) {
                    q.covered = true;
                }
            }
        }

        Map<List<Integer>, Quad[]> groups = new HashMap<>();
        for (Quad q : quads) {
            if (!q.candidate) {
                continue;
            }

            float plane = coord(q.corners[0], axis);
            q.candidate = cover.get(Float.floatToRawIntBits(plane))[q.cellB * 16 + q.cellA] == 1 && describe(build, sink, q, axis, a1, a2);
            if (!q.candidate) {
                continue;
            }

            List<Integer> key = List.of(Float.floatToRawIntBits(plane), q.bits, q.sprite[0], q.sprite[1], q.sprite[2], q.sprite[3], q.winding);
            groups.computeIfAbsent(key, k -> new Quad[256])[q.cellB * 16 + q.cellA] = q;
        }

        List<Rect> rects = new ArrayList<>();
        for (Quad[] grid : groups.values()) {
            boolean[] used = new boolean[256];
            for (int b = 0; b < 16; b++) {
                for (int a = 0; a < 16; a++) {
                    if (grid[b * 16 + a] == null || used[b * 16 + a]) {
                        continue;
                    }

                    int w = 1;
                    while (a + w < 16 && grid[b * 16 + a + w] != null && !used[b * 16 + a + w]) {
                        w++;
                    }
                    int h = 1;
                    grow:
                    while (b + h < 16) {
                        for (int i = 0; i < w; i++) {
                            if (grid[(b + h) * 16 + a + i] == null || used[(b + h) * 16 + a + i]) {
                                break grow;
                            }
                        }
                        h++;
                    }
                    for (int y = 0; y < h; y++) {
                        for (int x = 0; x < w; x++) {
                            used[(b + y) * 16 + a + x] = true;
                        }
                    }
                    if (w * h < 2) {
                        continue;
                    }

                    Rect rect = new Rect();
                    rect.w = w;
                    rect.h = h;
                    rect.cells = new Quad[w * h];
                    boolean shared = true, covered = true;
                    for (int y = 0; y < h; y++) {
                        for (int x = 0; x < w; x++) {
                            Quad q = grid[(b + y) * 16 + a + x];
                            covered &= q.covered;
                            q.rect = rect;
                            rect.cells[y * w + x] = q;
                            int l0 = q.raw[4] & 0xFFFF;
                            for (int i = 1; i < 4; i++) {
                                shared &= (q.raw[i * 5 + 4] & 0xFFFF) == l0;
                            }
                        }
                    }
                    if (covered) {
                        continue;
                    }
                    for (Quad cell : rect.cells) {
                        cell.covered = false;
                    }
                    rect.stride = shared ? 1 : 2;
                    rects.add(rect);
                }
            }
        }
        return new Plan(builder, facing, quads, rects);
    }

    private static int write(Plan plan, int[] data, int start, int at) {
        ChunkMeshBufferBuilder builder = plan.builder();
        Sink sink = (Sink) builder;
        int out = 0;
        for (Quad q : plan.quads()) {
            if (q.covered) {
                continue;
            }
            Rect r = q.rect;
            if (r == null || data == null) {
                builder.push(q.corners, q.bits);
                out++;
                continue;
            }
            if (r.written) {
                continue;
            }

            r.written = true;
            writeMerged(sink, plan.facing(), r, data, 2 + (at - start) * 4, at);
            at += r.size();
            out++;
            mergedFaces.addAndGet(r.cells.length);
            if (r.stride == 2) {
                mixedLight.addAndGet(r.cells.length);
            }
        }
        facesIn.addAndGet(plan.quads().size());
        facesOut.addAndGet(out);
        return at;
    }

    private static float coord(ChunkVertexEncoder.Vertex v, int axis) {
        return axis == 0 ? v.x : axis == 1 ? v.y : v.z;
    }

    private static boolean describe(Build build, Sink sink, Quad q, int axis, int a1, int a2) {
        float umin = Float.MAX_VALUE, umax = -Float.MAX_VALUE, vmin = Float.MAX_VALUE, vmax = -Float.MAX_VALUE;
        for (var v : q.corners) {
            umin = Math.min(umin, v.u);
            umax = Math.max(umax, v.u);
            vmin = Math.min(vmin, v.v);
            vmax = Math.max(vmax, v.v);
        }
        if (umin == umax || vmin == vmax) {
            return false;
        }

        int[] canonical = new int[4];
        int[] sprite = new int[4];
        int seenCorners = 0, seenSprite = 0;
        for (int i = 0; i < 4; i++) {
            var v = q.corners[i];
            if ((v.u != umin && v.u != umax) || (v.v != vmin && v.v != vmax)) {
                return false;
            }
            canonical[i] = (coord(v, a1) != q.cellA ? 1 : 0) | (coord(v, a2) != q.cellB ? 2 : 0);
            sprite[i] = (v.u == umax ? 1 : 0) | (v.v == vmax ? 2 : 0);
            seenCorners |= 1 << canonical[i];
            seenSprite |= 1 << sprite[i];
        }
        if (seenCorners != 15 || seenSprite != 15) {
            return false;
        }

        int[] spriteAt = new int[4];
        for (int i = 0; i < 4; i++) {
            spriteAt[canonical[i]] = sprite[i];
        }
        int s0 = spriteAt[0], s1 = spriteAt[1], s2 = spriteAt[2], s3 = spriteAt[3];
        if ((s0 ^ s1) + (s0 ^ s2) != 3 || (s0 ^ s3) != 3) {
            return false;
        }

        sink.frame7$encoder().write(build.scratch.address(), q.bits, q.corners, sink.frame7$section());
        int[] raw = new int[20];
        for (int i = 0; i < 20; i++) {
            raw[i] = build.scratch.get(ValueLayout.JAVA_INT_UNALIGNED, i * 4L);
        }

        for (int i = 0; i < 4; i++) {
            if ((raw[i * 5 + 2] >>> 24) != 0xFF) {
                notOpaque.incrementAndGet();
                return false;
            }
        }

        int[] texture = new int[4];
        for (int i = 0; i < 4; i++) {
            texture[sprite[i]] = raw[i * 5 + 3];
        }

        int d0 = canonical[0], d2 = canonical[2];
        if ((d0 | d2) != 3 || (d0 & d2) != 0) {
            return false;
        }
        q.diagonal = d0 == 0 || d0 == 3 ? 0 : 1;

        float ax = coord(q.corners[1], a1) - coord(q.corners[0], a1), ay = coord(q.corners[1], a2) - coord(q.corners[0], a2);
        float bx = coord(q.corners[2], a1) - coord(q.corners[0], a1), by = coord(q.corners[2], a2) - coord(q.corners[0], a2);
        q.winding = ax * by - ay * bx > 0 ? 1 : -1;
        q.raw = raw;
        q.canonical = canonical;
        q.sprite = texture;
        q.spriteAt = spriteAt;
        return true;
    }

    private static void writeMerged(Sink sink, int facing, Rect rect, int[] data, int o, int at) {
        Quad first = rect.cells[0];
        System.arraycopy(first.sprite, 0, data, o, 4);
        for (int c = 0; c < rect.cells.length; c++) {
            Quad q = rect.cells[c];
            int[] k = new int[4], l = new int[4];
            for (int i = 0; i < 4; i++) {
                k[q.canonical[i]] = q.raw[i * 5 + 2];
                l[q.canonical[i]] = q.raw[i * 5 + 4] & 0xFFFF;
            }
            int t = o + 4 + c * rect.stride * 4;
            data[t] = k[0] & 0xFFFFFF | (k[3] & 0xFF) << 24;
            data[t + 1] = k[1] & 0xFFFFFF | (k[3] >>> 8 & 0xFF) << 24;
            data[t + 2] = k[2] & 0xFFFFFF | (k[3] >>> 16 & 0xFF) << 24;
            boolean same = l[0] == l[1] && l[0] == l[2] && l[0] == l[3];
            data[t + 3] = q.spriteAt[0] | q.spriteAt[1] << 2 | q.spriteAt[2] << 4 | q.spriteAt[3] << 6 | q.diagonal << 8 | (same ? 1 << 9 : 0) | l[0] << 16;
            if (rect.stride == 2) {
                data[t + 4] = l[0] | l[1] << 16;
                data[t + 5] = l[2] | l[3] << 16;
            }
        }

        int w = rect.w, h = rect.h;
        int[] cornerCell = {0, w - 1, (h - 1) * w, h * w - 1};
        int[] cycle = first.winding > 0 ? new int[]{0, 1, 3, 2} : new int[]{0, 2, 3, 1};
        int material = (first.raw[4] >>> 16) & 0xFF;
        int section = first.raw[4] >>> 24;
        int[] words = new int[20];
        for (int k = 0; k < 4; k++) {
            int corner = cycle[k];
            Quad q = rect.cells[cornerCell[corner]];
            int i = 0;
            while (q.canonical[i] != corner) {
                i++;
            }
            words[k * 5] = q.raw[i * 5];
            words[k * 5 + 1] = q.raw[i * 5 + 1];
            words[k * 5 + 2] = at;
            int fa = (corner & 1) != 0 ? w * 1024 : 0, fb = (corner & 2) != 0 ? h * 1024 : 0;
            words[k * 5 + 3] = fa | fb << 16;
            words[k * 5 + 4] = ((w - 1) | (h - 1) << 4) | facing << 8 | (rect.stride - 1) << 11 | (material | MERGED) << 16 | section << 24;
        }
        sink.frame7$raw(words);
    }

    public static void frame() {
        if (!on()) {
            return;
        }

        ensure();
        CommandEncoder encoder = null;
        for (int[] data; (data = UPLOADS.poll()) != null; ) {
            if (data[1] != generation) {
                continue;
            }
            if (encoder == null) {
                encoder = RenderSystem.getDevice().createCommandEncoder();
            }

            ByteBuffer bytes = MemoryUtil.memAlloc((data.length - 2) * 4);
            try {
                bytes.asIntBuffer().put(data, 2, data.length - 2);
                encoder.writeToBuffer(cells.slice((long) data[0] * 16L, bytes.remaining()), bytes);
            } finally {
                MemoryUtil.memFree(bytes);
            }
        }
        if (full && !reportedFull) {
            reportedFull = true;
            LOGGER.warn("Frame7: no room left for merged faces; new pieces are built without merging");
        }

        var camera = net.minecraft.client.Minecraft.getInstance().gameRenderer.mainCamera().position();
        cameraX = camera.x;
        cameraY = camera.y;
        cameraZ = camera.z;
        cameraKnown = true;
        viewBlocks = net.minecraft.client.Minecraft.getInstance().options.getEffectiveRenderDistance() * 16.0;
        RenderSectionManager m = manager;
        int handed = 0;
        for (Long key; handed < perFrame && (key = TO_REBUILD.poll()) != null; handed++) {
            if (m != null) {
                m.scheduleRebuild(net.minecraft.core.SectionPos.x(key), net.minecraft.core.SectionPos.y(key), net.minecraft.core.SectionPos.z(key), false);
                resent.incrementAndGet();
            }
        }
    }

    private static double sweptX, sweptY, sweptZ;
    private static long sweptAt;
    private static boolean swept;

    private static synchronized void sweep() {
        double near = from;
        if (near <= 0 || !cameraKnown || !active || !sweeping || !RenderCache.enabled) {
            return;
        }

        double x = cameraX, y = cameraY, z = cameraZ;
        long now = System.nanoTime();
        boolean slow = false;
        if (swept) {
            double seconds = Math.max(1.0E-3, (now - sweptAt) / 1.0E9);
            double mx = x - sweptX, my = y - sweptY, mz = z - sweptZ;
            slow = Math.sqrt(mx * mx + my * my + mz * mz) / seconds < SLOW;
        }
        swept = true;
        sweptX = x;
        sweptY = y;
        sweptZ = z;
        sweptAt = now;

        int room = QUEUED - TO_REBUILD.size();
        if (room <= 0) {
            return;
        }

        double inner = inner(near), outer = near + remergeBy;
        java.util.PriorityQueue<long[]> wrong = new java.util.PriorityQueue<>((a, b) -> Double.compare(Double.longBitsToDouble(a[0]), Double.longBitsToDouble(b[0])));
        for (var e : BUILT_FAR.entrySet()) {
            long key = e.getKey();
            if (RESENDING.contains(key)) {
                continue;
            }

            double dx = (net.minecraft.core.SectionPos.x(key) << 4) + 8 - x;
            double dy = (net.minecraft.core.SectionPos.y(key) << 4) + 8 - y;
            double dz = (net.minecraft.core.SectionPos.z(key) << 4) + 8 - z;
            double d = dx * dx + dy * dy + dz * dz;
            if (e.getValue() ? d < inner * inner : (slow || remergeAlways) && !full && d > outer * outer) {
                wrong.add(new long[]{Double.doubleToLongBits(e.getValue() ? d : 1.0E12 - d), key});
            }
        }

        for (long[] w; room > 0 && (w = wrong.poll()) != null; room--) {
            long key = w[1];
            if (RESENDING.add(key)) {
                TO_REBUILD.add(key);
            }
        }
    }

    public static String describe() {
        if (!RenderCache.enabled) {
            return "off (F9)";
        }
        if (!on()) {
            return "off (start flag)";
        }
        int far = 0;
        for (boolean merged : BUILT_FAR.values()) {
            if (merged) {
                far++;
            }
        }
        return String.format(java.util.Locale.ROOT, "%s, from %.0f blocks, %d pieces merged of %d built since joining, axis-aligned faces across all builds %d -> %d, block data %d MB%s",
            broken ? "BROKEN (shader)" : active ? "on" : "off", from, far, BUILT_FAR.size(), facesIn.get(), facesOut.get(), used() >> 20, full ? ", FULL" : "");
    }

    public static volatile boolean weighHidden = true;
    static volatile boolean weighPlants = true;
    private static final AtomicLong facesBuilt = new AtomicLong(), plantsLess = new AtomicLong();

    public static long weigh(long faces) {
        if (!on() || !active || broken || !weighHidden) {
            return faces;
        }

        long in = facesIn.get(), out = facesOut.get(), built = facesBuilt.get(), less = plantsLess.get();
        double weight = out <= 0L || in <= out ? 1.0 : (double) in / out;
        if (weighPlants && less > 0L && less < built) {
            weight *= (double) built / (built - less);
        }
        return (long) (faces * weight);
    }

    private static double inner(double near) {
        double by = Math.min(unmergeBy, Math.max(16.0, viewBlocks - near));
        return Math.max(0, near - by);
    }

    public static String misplaced() {
        double near = inner(from);
        int close = 0;
        for (var e : BUILT_FAR.entrySet()) {
            long key = e.getKey();
            double dx = (net.minecraft.core.SectionPos.x(key) << 4) + 8 - cameraX;
            double dy = (net.minecraft.core.SectionPos.y(key) << 4) + 8 - cameraY;
            double dz = (net.minecraft.core.SectionPos.z(key) << 4) + 8 - cameraZ;
            if (e.getValue() && dx * dx + dy * dy + dz * dz < near * near) {
                close++;
            }
        }
        return close + " merged too close, " + RESENDING.size() + " waiting to be rebuilt";
    }

    public static void sweepNow() {
        sweep();
    }

    public static void shown(int x, int y, int z, Object output) {
        int[] range = WAITING.remove(output);
        int[] old = range == null ? SHOWN.remove(key(x, y, z)) : SHOWN.put(key(x, y, z), range);
        if (old != null) {
            giveBack(old, generation);
        }
    }

    public static void dropped(Object output) {
        int[] range = WAITING.remove(output);
        if (range != null) {
            giveBack(range, generation);
        }
    }

    public static void removed(int x, int y, int z) {
        long key = key(x, y, z);
        BUILT_FAR.remove(key);
        RESENDING.remove(key);
        int[] old = SHOWN.remove(key);
        if (old != null) {
            giveBack(old, generation);
        }
    }

    private static void ensure() {
        if (cells == null) {
            long most = (long) GL11C.glGetInteger(GL31C.GL_MAX_TEXTURE_BUFFER_SIZE) * 16L;
            capacityBytes = Math.min(BYTES, most);
            space = new Space((int) Math.min(Integer.MAX_VALUE, capacityBytes / 16));
            cells = RenderSystem.getDevice().createBuffer(() -> "Frame7 merged faces", GpuBuffer.USAGE_UNIFORM_TEXEL_BUFFER | GpuBuffer.USAGE_COPY_DST, capacityBytes);
            LOGGER.info("Frame7: merged faces on, {} MB for their blocks, from {} blocks away", capacityBytes >> 20, from);
        }
        if (sweeper == null) {
            sweeper = new Thread(() -> {
                while (true) {
                    try {
                        Thread.sleep(SWEEP_MS);
                        sweep();
                    } catch (InterruptedException e) {
                        return;
                    } catch (RuntimeException e) {
                        LOGGER.warn("Frame7: merged faces sweep failed", e);
                    }
                }
            }, "Frame7 merge sweep");
            sweeper.setDaemon(true);
            sweeper.start();
        }
    }

    public static long used() {
        Space room = space;
        return room == null ? 0 : room.used() * 16L;
    }

    public static void bind(RenderPass pass) {
        if (on()) {
            ensure();
            pass.setUniform(CELLS, cells);
        }
    }

    public static void reset(RenderSectionManager sections) {
        generation++;
        facesBuilt.set(0L);
        plantsLess.set(0L);
        manager = sections;
        reportedFull = false;
        full = false;
        UPLOADS.clear();
        BUILT_FAR.clear();
        RESENDING.clear();
        TO_REBUILD.clear();
        WAITING.clear();
        SHOWN.clear();
        if (space != null) {
            space = new Space(space.capacity);
        }
    }

    private static final String VERTEX_OUT = "layout(location = 1) out vec2 v_TexCoord;";
    private static final String FRAGMENT_IN = "layout(location = 3) in float " + SodiumFit.FADE + ";";
    private static final String FRAGMENT_FIRST = """
            vec4 color = u_UseRGSS ? sampleRGSS(u_BlockTex, v_TexCoord, u_TexelSize) : sampleNearest(u_BlockTex, v_TexCoord, u_TexelSize);
            color *= v_Color; // Apply per-vertex color modulator
        """;
    private static final String RGSS_HEAD = """
        vec4 sampleRGSS(sampler2D source, vec2 uv, vec2 pixelSize) {
            vec2 du = dFdx(uv);
            vec2 dv = dFdy(uv);
        """;

    private static final String FOG_CALL = "(color, v_FragDistance,";

    private static int count(String s, String part) {
        int n = 0;
        for (int at = s.indexOf(part); at >= 0; at = s.indexOf(part, at + 1)) {
            n++;
        }
        return n;
    }

    public static String patch(String source, boolean vertex) {
        if (!on()) {
            return source;
        }

        String out = vertex ? patchVertex(source) : patchFragment(source);
        String dump = System.getProperty("frame7.mergeDump");
        if (dump != null) {
            try {
                java.nio.file.Files.writeString(java.nio.file.Path.of(dump, "merge-" + (vertex ? "vsh" : "fsh") + "-" + System.nanoTime() + ".txt"), source + "\n===== PATCHED\n" + out);
            } catch (java.io.IOException e) {
                LOGGER.warn("Frame7: couldn't write {}", dump, e);
            }
        }
        if (out == null) {
            LOGGER.warn("Frame7: the terrain {} shader isn't what merged faces expect; merging is off", vertex ? "vertex" : "fragment");
            active = false;
            broken = true;
            return source;
        }
        return out;
    }

    private static String patchVertex(String s) {
        int end = s.lastIndexOf('}');
        if (!s.contains(VERTEX_OUT) || end < 0 || !s.contains("vec3 position =")) {
            return null;
        }

        if (count(s, PlantFaces.POSITION) != 1) {
            return null;
        }
        s = FlatWater.widen(s, "out");
        if (s == null) {
            return null;
        }
        s = s.replace(VERTEX_OUT, VERTEX_OUT + "\n" + FlatWater.SPAN);
        s = s.replace(PlantFaces.POSITION, FlatWater.VERTEX_FIRST + (PlantFaces.ON ? PlantFaces.ORIENT : "") + PlantFaces.POSITION);
        end = s.lastIndexOf('}');
        s = s.substring(0, end) + "\n" + FlatWater.VERTEX_LAST + PlantFaces.STACK_VERTEX + """
                if ((_material_params & 128u) != 0u) {
                    uvec4 frame7_bytes = uvec4(round(_vert_color * 255.0));
                    uint frame7_at = frame7_bytes.x | (frame7_bytes.y << 8u) | (frame7_bytes.z << 16u) | (frame7_bytes.w << 24u);
                    uint frame7_info = a_LightAndData.x | (a_LightAndData.y << 8u);

                    // A long edge next to several short ones can leave hairline gaps where the sky shows through: the
                    // face is made a hundredth of a pixel bigger on every side (at the screen's usual sizes)
                    uint frame7_facing = (frame7_info >> 8u) & 7u;
                    vec3 frame7_a1 = frame7_facing == 0u || frame7_facing == 3u ? vec3(0.0, 1.0, 0.0) : vec3(1.0, 0.0, 0.0);
                    vec3 frame7_a2 = frame7_facing == 2u || frame7_facing == 5u ? vec3(0.0, 1.0, 0.0) : vec3(0.0, 0.0, 1.0);
                    vec2 frame7_side = mix(vec2(-1.0), vec2(1.0), greaterThan(uvec2(a_TexCoord & 32767u), uvec2(0u)));
                    float frame7_grow = max(length(position), 1.0) * 1.0e-5;
                    vec3 frame7_position = position + (frame7_side.x * frame7_a1 + frame7_side.y * frame7_a2) * frame7_grow;
                    gl_Position = u_ProjectionMatrix * u_ModelViewMatrix * vec4(frame7_position, 1.0);

                    v_Color = vec4(frame7_position, 2.0 + float(frame7_info));
                    v_FragDistance = vec2(float(frame7_at & 4095u), float(frame7_at >> 12u));
                    v_TexCoord = vec2(a_TexCoord & 32767u) / 1024.0 + frame7_side * frame7_grow;
                }
            """ + FlatWater.END + "}\n" + s.substring(end + 1);
        return s;
    }

    private static String patchFragment(String s) {
        if (!s.contains(FRAGMENT_IN) || !s.contains(FRAGMENT_FIRST) || !s.contains(RGSS_HEAD) || count(s, FOG_CALL) != 1) {
            return null;
        }

        int rgss = s.indexOf(RGSS_HEAD);
        int rgssEnd = s.indexOf("\n}\n", rgss) + 3;
        String given = s.substring(rgss, rgssEnd).replace(RGSS_HEAD, """
            vec4 frame7_sampleRGSS(sampler2D source, vec2 uv, vec2 pixelSize, vec2 du, vec2 dv) {
            """);
        s = s.substring(0, rgssEnd) + "\n" + given + s.substring(rgssEnd);

        s = s.replace(FRAGMENT_IN, FRAGMENT_IN + "\n" + FlatWater.SPAN + """

            uniform usamplerBuffer frame7_Cells;
            #ifndef OIT_ALPHA_ONLY
            uniform sampler2D u_LightTex;
            #endif
            vec2 frame7_FragDistance;

            #ifndef OIT_ALPHA_ONLY
            vec2 frame7_decode(uint raw) {
                uvec2 t = uvec2(raw & 65535u, raw >> 16u);
                vec2 bias = mix(vec2(-1.0), vec2(1.0), bvec2(t >> 15u));
                return (bias * u_TexCoordShrink) + vec2(t & 32767u) / 32768.0;
            }

            vec4 frame7_light(uint light) {
                return textureLod(u_LightTex, vec2(float(light & 255u), float(light >> 8u)) / vec2(256.0), 0.0);
            }

            vec4 frame7_rgb(uint c) {
                return vec4(vec3(uvec3(c, c >> 8u, c >> 16u) & 255u) / 255.0, 1.0);
            }

            // Sodium's own, because it can depend on its fog setting
            vec2 frame7_distance(vec3 p) {
                return getFragDistance(p);
            }
            #endif
            """);
        s = s.replace(FOG_CALL, "(color, frame7_FragDistance,");

        String merged = """
                vec4 color;
                frame7_FragDistance = v_FragDistance;
            #ifndef OIT_ALPHA_ONLY
                // Merged faces: v_Color is the position with 2 + the face's size and facing as its last value, and
                // v_FragDistance the place of its data
                vec2 frame7_dx = dFdx(v_TexCoord);
                vec2 frame7_dy = dFdy(v_TexCoord);
            """ + PlantFaces.STACK_FRAGMENT + """
                if (v_Color.w > 1.5) {
                    uint frame7_info = uint(round(v_Color.w - 2.0));
                    uint frame7_base = uint(round(v_FragDistance.x)) | (uint(round(v_FragDistance.y)) << 12u);
                    uvec4 frame7_head = texelFetch(frame7_Cells, int(frame7_base));
                    uint frame7_w = (frame7_info & 15u) + 1u;
                    vec2 frame7_size = vec2(float(frame7_w), float(((frame7_info >> 4u) & 15u) + 1u));
                    uint frame7_facing = (frame7_info >> 8u) & 7u;
                    uint frame7_stride = ((frame7_info >> 11u) & 1u) + 1u;
                    vec2 frame7_f = v_TexCoord;
                    vec2 frame7_cell = clamp(floor(frame7_f), vec2(0.0), frame7_size - 1.0);
                    vec2 frame7_l = frame7_f - frame7_cell;
                    int frame7_at = int(frame7_base + 1u + frame7_stride * (uint(frame7_cell.y) * frame7_w + uint(frame7_cell.x)));
                    uvec4 frame7_c = texelFetch(frame7_Cells, frame7_at);
                    uint frame7_map = frame7_c.w;

                    // How much each corner of this block's face counts here: the block's own triangle
                    float frame7_x = frame7_l.x, frame7_y = frame7_l.y;
                    vec4 frame7_wt;
                    if ((frame7_map & 256u) == 0u) {
                        frame7_wt = frame7_x >= frame7_y ? vec4(1.0 - frame7_x, frame7_x - frame7_y, 0.0, frame7_y) : vec4(1.0 - frame7_y, 0.0, frame7_y - frame7_x, frame7_x);
                    } else {
                        frame7_wt = frame7_x + frame7_y <= 1.0 ? vec4(1.0 - frame7_x - frame7_y, frame7_x, frame7_y, 0.0) : vec4(0.0, 1.0 - frame7_y, 1.0 - frame7_x, frame7_x + frame7_y - 1.0);
                    }

                    // The texture: its corners, and which of them is at each corner of the block
                    vec2 frame7_lo = frame7_decode(frame7_head.x);
                    vec2 frame7_span = frame7_decode(frame7_head.w) - frame7_lo;
                    vec2 frame7_s0 = vec2(float(frame7_map & 1u), float((frame7_map >> 1u) & 1u));
                    vec2 frame7_ja = (vec2(float((frame7_map >> 2u) & 1u), float((frame7_map >> 3u) & 1u)) - frame7_s0) * frame7_span;
                    vec2 frame7_jb = (vec2(float((frame7_map >> 4u) & 1u), float((frame7_map >> 5u) & 1u)) - frame7_s0) * frame7_span;
                    vec2 frame7_uvAt = frame7_lo + frame7_s0 * frame7_span + frame7_ja * frame7_x + frame7_jb * frame7_y;
                    vec2 du = frame7_ja * frame7_dx.x + frame7_jb * frame7_dx.y;
                    vec2 dv = frame7_ja * frame7_dy.x + frame7_jb * frame7_dy.y;

                    // Corner colours, the fourth spread over the top bytes of the other three
                    uint frame7_c3 = (frame7_c.x >> 24u) | ((frame7_c.y >> 24u) << 8u) | ((frame7_c.z >> 24u) << 16u);
                    vec4 frame7_col;
                    if ((frame7_map & 512u) != 0u) {
                        frame7_col = (frame7_wt.x * frame7_rgb(frame7_c.x) + frame7_wt.y * frame7_rgb(frame7_c.y)
                            + frame7_wt.z * frame7_rgb(frame7_c.z) + frame7_wt.w * frame7_rgb(frame7_c3)) * frame7_light(frame7_map >> 16u);
                    } else {
                        uvec4 frame7_lights = texelFetch(frame7_Cells, frame7_at + 1);
                        frame7_col = frame7_wt.x * frame7_rgb(frame7_c.x) * frame7_light(frame7_lights.x & 65535u)
                            + frame7_wt.y * frame7_rgb(frame7_c.y) * frame7_light(frame7_lights.x >> 16u)
                            + frame7_wt.z * frame7_rgb(frame7_c.z) * frame7_light(frame7_lights.y & 65535u)
                            + frame7_wt.w * frame7_rgb(frame7_c3) * frame7_light(frame7_lights.y >> 16u);
                    }
                    // The fog: from this pixel's own distance. Sodium's, spread over the block's corners, differs from it by
                    // far less than a colour step (at most a quarter block divided by the distance)
                    frame7_FragDistance = frame7_distance(v_Color.xyz);
                    color = u_UseRGSS ? frame7_sampleRGSS(u_BlockTex, frame7_uvAt, u_TexelSize, du, dv) : sampleNearest(u_BlockTex, frame7_uvAt, u_TexelSize, du, dv, sqrt(du * du + dv * dv));
                    color *= frame7_col;
                } else
            #endif
                {
                    color = u_UseRGSS ? sampleRGSS(u_BlockTex, v_TexCoord, u_TexelSize) : sampleNearest(u_BlockTex, v_TexCoord, u_TexelSize);
                    color *= v_Color; // Apply per-vertex color modulator
                }
            """;
        s = s.replace(FRAGMENT_FIRST, FlatWater.FRAGMENT + merged + FlatWater.END);
        return FlatWater.widen(s, "in");
    }

    private MergedFaces() {
    }
}
