package q.frame7;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.logging.LogUtils;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.GpuFence;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.IndexType;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.ShaderSource;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import com.mojang.renderpearl.backend.opengl.GlBuffer;
import com.mojang.renderpearl.backend.opengl.GlStateManager;
import java.util.Arrays;
import java.util.Collection;
import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.caffeinemc.mods.sodium.client.gpu.device.batch.MultiDrawBatch;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.BuilderTaskOutput;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.ChunkBuildOutput;
import net.caffeinemc.mods.sodium.client.render.chunk.data.BuiltSectionMeshParts;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.ChunkRenderList;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.ChunkRenderListIterable;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.DefaultTerrainRenderPasses;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkMeshFormats;
import net.caffeinemc.mods.sodium.client.render.viewport.CameraTransform;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;
import org.lwjgl.opengl.ARBIndirectParameters;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL33C;
import org.lwjgl.opengl.GL43C;
import org.lwjgl.opengl.GL44C;
import org.lwjgl.opengl.GLCapabilities;
import org.lwjgl.system.MemoryUtil;
import org.slf4j.Logger;

public final class HiddenTerrain {
    private static final Logger LOGGER = LogUtils.getLogger();
    public static boolean enabled = true;

    static final String SHADER = "terrain/";
    private static final Identifier ORIGINAL = Identifier.fromNamespaceAndPath("sodium", "blocks/block_layer_opaque");
    private static final Pattern REGION_VALUES = Pattern.compile("#ifdef VULKAN\\s+layout\\(push_constant\\).*?#endif", Pattern.DOTALL);
    private static final String REGION_INPUT = """
        layout(location = 4) in vec3 u_RegionOffset;
        layout(location = 5) in ivec2 frame7_Region;
        #define u_CurrentTime frame7_Region.x
        #define u_RegionID uint(frame7_Region.y)
        """;
    private static final int REGION_BYTES = 24;
    private static final VertexFormat REGION = VertexFormat.builder(1)
        .addAttribute("u_RegionOffset", GpuFormat.RGB32_FLOAT)
        .addAttribute("frame7_Region", REGION_BYTES - 12, GpuFormat.RG32_SINT)
        .build();

    private static final int SECTIONS = 256;
    private static final int COMMAND_BYTES = 16;
    private static final int DRAW_BYTES = 20;
    private static final int GROUP = 64;
    private static final int MAX_BUFFERS = 16;
    private static final int LISTS = MAX_BUFFERS * 2;
    private static final int BOX_ARGUMENTS = LISTS * 2;
    private static final int IN_VIEW = BOX_ARGUMENTS + 4;
    private static final int COUNT_BYTES = (IN_VIEW + 2) * 4;
    static final int ANYWHERE = 31 << 5 | 31 << 15 | 31 << 25;

    static int fewest = 1;
    static int always = 2500;
    static long worth = 200_000L;
    static long pause = 500_000_000L;
    private static final long EVERY = 50_000_000L;
    private static final int SETTLE = 3;
    private static final int REPORTS = 2;
    private static final int REPORT_BYTES = 512;

    private static final int FIRST_OF_SECTION = 1 << 8;
    private static final int SECOND_LAYER = 1 << 9;
    private static final int OWN_PLANTS = 1 << 10;

    public static volatile boolean plantBoxes = Boolean.parseBoolean(System.getProperty("frame7.plantBoxes", "false"));

    private static final Map<RenderPipeline, RenderPipeline> PIPELINES = new IdentityHashMap<>();
    @Nullable
    private static Boolean supported;
    private static boolean failed;
    private static boolean foreign;
    private static int countBuffer;
    private static long countOffset;

    private static int select;
    private static int boxes;
    private static int emptyArray;
    private static int selectFrame;
    private static int selectPhase;
    private static int selectBases;
    private static int boxFrame;

    @Nullable
    private static GpuBuffer commands;
    @Nullable
    private static GpuBuffer pieces;
    @Nullable
    private static GpuBuffer counts;
    @Nullable
    private static GpuBuffer output;
    @Nullable
    private static GpuBuffer boxList;
    private static int commandsEnd;
    private static final int[][] FREE = new int[16][];
    private static final int[] FREE_COUNT = new int[16];
    private static int slots;
    private static int[] freeSlots = new int[16];
    private static int freeSlotCount;

    private static int regionRoom = 64;
    private static long regionData = MemoryUtil.nmemAlloc((long) regionRoom * REGION_BYTES);
    private static int workRoom = 64;
    private static long workData = MemoryUtil.nmemAlloc(workRoom * 16L);
    private static int stagingRoom;
    private static long staging;
    private static final GpuBuffer[] BUFFERS = new GpuBuffer[MAX_BUFFERS];
    private static int buffers;
    private static final int[] SIZES = new int[LISTS];
    private static final int[] BASES = new int[LISTS * 2];
    @Nullable
    private static GpuBufferSlice regionSlice;
    @Nullable
    private static GpuBufferSlice workSlice;
    private static int works;
    private static int frame = 1000;
    private static boolean ready;
    public static boolean hiding;

    @Nullable
    private static GpuBuffer reports;
    private static final GpuFence[] FENCES = new GpuFence[REPORTS];
    private static boolean drew;
    private static long pausedUntil;
    private static boolean wasPaused;
    private static int settle;
    private static long askedAt;
    public static float share = -1;
    public static long searched, paused;
    public static long hidden, shown;
    static long reportsRead;
    public static int draws;

    private HiddenTerrain() {
    }

    public interface Batch {
        long frame7$counts();

        long frame7$bases();

        long frame7$offsets();

        long frame7$sections();

        int frame7$version();

        void frame7$fill();

        void frame7$section(int section);
    }

    public interface Holder {
        Region frame7$region();
    }

    public interface Bounded {
        int frame7$bounds();

        int frame7$solidBounds();

        int frame7$cutoutBounds();
    }

    public interface Renderer {
        RenderPipeline frame7$pipeline(TerrainRenderPass pass);

        @Nullable
        GpuBuffer frame7$indexBuffer();
    }

    public static final class Region {
        private final int[] bounds = new int[SECTIONS];
        private final int[] solidBounds = new int[SECTIONS];
        private final int[] cutoutBounds = new int[SECTIONS];
        private int slot = -1;
        private int first;
        private int room;
        private int size;
        private int solidSize;
        private int solidVersion = -1;
        private int cutoutVersion = -1;
        private boolean split;

        public Region() {
            Arrays.fill(this.bounds, ANYWHERE);
            Arrays.fill(this.solidBounds, ANYWHERE);
            Arrays.fill(this.cutoutBounds, ANYWHERE);
        }

        public void free() {
            if (this.slot >= 0) {
                if (freeSlotCount == freeSlots.length) {
                    freeSlots = Arrays.copyOf(freeSlots, freeSlotCount * 2);
                }

                freeSlots[freeSlotCount++] = this.slot;
                this.slot = -1;
            }

            release(this);
            this.solidVersion = this.cutoutVersion = -1;
        }
    }

    public static int[] bounds(Map<TerrainRenderPass, BuiltSectionMeshParts> meshes) {
        if (ChunkMeshFormats.getCurrent() != ChunkMeshFormats.COMPACT) {
            return new int[]{ANYWHERE, ANYWHERE, ANYWHERE};
        }

        int[] solid = extent(meshes.get(DefaultTerrainRenderPasses.SOLID));
        int[] cutout = extent(meshes.get(DefaultTerrainRenderPasses.CUTOUT));
        int[] both = {
            Math.min(solid[0], cutout[0]), Math.min(solid[1], cutout[1]), Math.min(solid[2], cutout[2]),
            Math.max(solid[3], cutout[3]), Math.max(solid[4], cutout[4]), Math.max(solid[5], cutout[5]),
        };
        return new int[]{pack(both), pack(solid), pack(cutout)};
    }

    private static int[] extent(@Nullable BuiltSectionMeshParts mesh) {
        int lowX = Integer.MAX_VALUE;
        int lowY = Integer.MAX_VALUE;
        int lowZ = Integer.MAX_VALUE;
        int highX = -1;
        int highY = -1;
        int highZ = -1;
        if (mesh != null) {
            var data = mesh.getVertexData().getDirectBuffer();
            long at = MemoryUtil.memAddress(data);
            long end = at + data.remaining();
            for (; at < end; at += 20) {
                int high = MemoryUtil.memGetInt(at);
                int low = MemoryUtil.memGetInt(at + 4);
                int x = (high & 1023) << 10 | low & 1023;
                int y = (high >>> 10 & 1023) << 10 | low >>> 10 & 1023;
                int z = (high >>> 20 & 1023) << 10 | low >>> 20 & 1023;
                lowX = Math.min(lowX, x);
                lowY = Math.min(lowY, y);
                lowZ = Math.min(lowZ, z);
                highX = Math.max(highX, x);
                highY = Math.max(highY, y);
                highZ = Math.max(highZ, z);
            }
        }
        return new int[]{lowX, lowY, lowZ, highX, highY, highZ};
    }

    private static int pack(int[] e) {
        if (e[3] < 0) {
            return ANYWHERE;
        }

        return e[0] >> 15 | last(e[3]) << 5 | e[1] >> 15 << 10 | last(e[4]) << 15 | e[2] >> 15 << 20 | last(e[5]) << 25;
    }

    private static int last(int high) {
        return Math.max(0, (high + 32767 >> 15) - 1);
    }

    public static void newMeshes(RenderRegion region, Collection<BuilderTaskOutput> results) {
        Region ours = ((Holder) region).frame7$region();
        for (BuilderTaskOutput result : results) {
            if (result instanceof ChunkBuildOutput) {
                int section = result.section.getSectionIndex();
                ours.bounds[section] = ((Bounded) result).frame7$bounds();
                ours.solidBounds[section] = ((Bounded) result).frame7$solidBounds();
                ours.cutoutBounds[section] = ((Bounded) result).frame7$cutoutBounds();
            }
        }
    }

    private static boolean usable() {
        if (!enabled || failed || !RenderCache.enabled) {
            return false;
        }

        try {
            if (supported == null) {
                supported = supported();
                LOGGER.info("Frame7: leaving out hidden terrain is {}", supported ? "possible" : "not possible with this graphics card or driver");
                if (supported) {
                    compile();
                }
            }

            return supported && !Compat.shaderPackInUse();
        } catch (ReflectiveOperationException | RuntimeException e) {
            fail(e);
            return false;
        }
    }

    private static boolean supported() {
        if (!Backend.openGl()) {
            return false;
        }

        GLCapabilities can = GL.getCapabilities();
        var features = RenderSystem.getDevice().getDeviceInfo().features();
        return can.GL_ARB_compute_shader
            && can.GL_ARB_shader_storage_buffer_object
            && can.GL_ARB_shader_image_load_store
            && can.GL_ARB_indirect_parameters
            && can.glDispatchCompute != 0
            && can.glMemoryBarrier != 0
            && can.glMultiDrawElementsIndirectCountARB != 0
            && features.multiDrawIndirect()
            && features.nonZeroFirstInstance();
    }

    private static void fail(Exception e) {
        failed = true;
        ready = false;
        LOGGER.error("Frame7: leaving out hidden terrain failed and is off until the game is started again", e);
    }

    public static void prepare(ChunkRenderListIterable lists, CameraTransform camera) {
        ready = false;
        hiding = false;
        if (!usable()) {
            drew = false;
            return;
        }

        try {
            report();
            long now = System.nanoTime();
            if (now - pausedUntil < 0) {
                draws = size(lists);
                if (draws < always) {
                    paused++;
                    wasPaused = true;
                    return;
                }

                pausedUntil = now;
            }

            if (wasPaused) {
                wasPaused = false;
                frame += 2;
                settle = SETTLE;
                askedAt = now - EVERY;
            }

            ready = collect(lists, camera);
            hiding = ready;
            if (ready) {
                searched++;
            }
        } catch (RuntimeException e) {
            fail(e);
        }
    }

    private static void report() {
        for (int at = 0; at < REPORTS; at++) {
            GpuFence fence = FENCES[at];
            if (fence == null || !fence.awaitCompletion(0L)) {
                continue;
            }

            fence.close();
            FENCES[at] = null;
            try (GpuBufferSlice.MappedView view = reports.map((long) at * REPORT_BYTES, COUNT_BYTES, true, false)) {
                long from = MemoryUtil.memAddress(view.data());
                long inView = Integer.toUnsignedLong(MemoryUtil.memGetInt(from + IN_VIEW * 4L));
                long drawn = Integer.toUnsignedLong(MemoryUtil.memGetInt(from + IN_VIEW * 4L + 4));
                share = inView == 0 ? 0.0F : Math.max(0.0F, 1.0F - (float) drawn / inView);
                hidden = Math.max(0L, inView - drawn) / 6;
                shown = drawn / 6;
                reportsRead++;
                if (draws < always && MergedFaces.weigh(hidden) < worth) {
                    pausedUntil = System.nanoTime() + pause;
                }
            }
        }

        if (!drew) {
            return;
        }

        drew = false;
        if (settle > 0) {
            settle--;
            return;
        }

        long now = System.nanoTime();
        if (now - askedAt < EVERY) {
            return;
        }

        for (int at = 0; at < REPORTS; at++) {
            if (FENCES[at] == null) {
                CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
                if (reports == null) {
                    reports = RenderSystem.getDevice().createBuffer(
                        () -> "Frame7 terrain reports", GpuBuffer.USAGE_MAP_READ | GpuBuffer.USAGE_COPY_DST, (long) REPORTS * REPORT_BYTES
                    );
                }

                GL43C.glMemoryBarrier(GL43C.GL_BUFFER_UPDATE_BARRIER_BIT);
                encoder.copyToBuffer(counts.slice(0, COUNT_BYTES), reports.slice((long) at * REPORT_BYTES, COUNT_BYTES));
                GL43C.glMemoryBarrier(GL44C.GL_CLIENT_MAPPED_BUFFER_BARRIER_BIT);
                FENCES[at] = encoder.createFence();
                askedAt = now;
                return;
            }
        }
    }

    private static int size(ChunkRenderListIterable lists) {
        int size = 0;
        for (Iterator<ChunkRenderList> iterator = lists.iterator(false); iterator.hasNext(); ) {
            RenderRegion region = iterator.next().getRegion();
            Batch solid = batch(region, DefaultTerrainRenderPasses.SOLID);
            Batch cutout = batch(region, DefaultTerrainRenderPasses.CUTOUT);
            size += (solid == null ? 0 : ((MultiDrawBatch) solid).size) + (cutout == null ? 0 : ((MultiDrawBatch) cutout).size);
        }

        return size;
    }

    private static boolean collect(ChunkRenderListIterable lists, CameraTransform camera) {
        draws = size(lists);
        if (draws < fewest) {
            return false;
        }

        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        long now = System.currentTimeMillis();
        int count = 0;
        works = 0;
        buffers = 0;
        Arrays.fill(SIZES, 0);
        for (Iterator<ChunkRenderList> iterator = lists.iterator(false); iterator.hasNext(); ) {
            RenderRegion region = iterator.next().getRegion();
            RenderRegion.DeviceResources resources = region.getResources();
            if (resources == null) {
                continue;
            }

            Region ours = ((Holder) region).frame7$region();
            update(encoder, region, ours);
            if (ours.size == 0) {
                continue;
            }

            int buffer = bufferIndex(resources.getGeometryBuffer());
            if (buffer < 0) {
                return false;
            }

            SIZES[buffer * 2] += ours.solidSize;
            SIZES[buffer * 2 + 1] += ours.size - ours.solidSize;
            if (count == regionRoom) {
                regionRoom *= 2;
                regionData = MemoryUtil.nmemRealloc(regionData, (long) regionRoom * REGION_BYTES);
            }

            long at = regionData + (long) count * REGION_BYTES;
            MemoryUtil.memPutFloat(at, region.getOriginX() - camera.intX - SodiumFit.inOffset(camera.fracX));
            MemoryUtil.memPutFloat(at + 4, region.getOriginY() - camera.intY - SodiumFit.inOffset(camera.fracY));
            MemoryUtil.memPutFloat(at + 8, region.getOriginZ() - camera.intZ - SodiumFit.inOffset(camera.fracZ));
            MemoryUtil.memPutInt(at + 12, Math.toIntExact(now - region.getCreationTime()));
            MemoryUtil.memPutInt(at + 16, region.getId());
            MemoryUtil.memPutInt(at + 20, ours.slot);
            for (int from = 0; from < ours.size; from += GROUP) {
                if (works == workRoom) {
                    workRoom *= 2;
                    workData = MemoryUtil.nmemRealloc(workData, workRoom * 16L);
                }

                long work = workData + works++ * 16L;
                MemoryUtil.memPutInt(work, ours.first + from);
                MemoryUtil.memPutInt(work + 4, Math.min(GROUP, ours.size - from));
                MemoryUtil.memPutInt(work + 8, count);
                MemoryUtil.memPutInt(work + 12, buffer);
            }

            count++;
        }

        if (count == 0) {
            return false;
        }

        int total = 0;
        for (int phase = 0; phase < 2; phase++) {
            for (int list = 0; list < buffers * 2; list++) {
                BASES[phase * LISTS + list] = total;
                total += SIZES[list];
            }
        }

        output = atLeast(output, "Frame7 terrain draws", GpuBuffer.USAGE_INDIRECT_PARAMETERS | GpuBuffer.USAGE_COPY_DST, (total + 2L) * DRAW_BYTES, false);
        boxList = atLeast(boxList, "Frame7 terrain boxes", GpuBuffer.USAGE_COPY_DST, (long) count * SECTIONS * 2 * 16, false);
        counts = atLeast(counts, "Frame7 terrain counts", GpuBuffer.USAGE_INDIRECT_PARAMETERS | GpuBuffer.USAGE_COPY_DST | GpuBuffer.USAGE_COPY_SRC, COUNT_BYTES, false);
        long zero = staging(COUNT_BYTES);
        MemoryUtil.memSet(zero, 0, COUNT_BYTES);
        MemoryUtil.memPutInt(zero + BOX_ARGUMENTS * 4 + 4, 1);
        encoder.writeToBuffer(counts.slice(0, COUNT_BYTES), MemoryUtil.memByteBuffer(zero, COUNT_BYTES));
        regionSlice = encoder.transientMemory().uploadGpu(MemoryUtil.memByteBuffer(regionData, count * REGION_BYTES), 256, GpuBuffer.USAGE_VERTEX);
        workSlice = encoder.transientMemory().uploadGpu(MemoryUtil.memByteBuffer(workData, works * 16), 256, GpuBuffer.USAGE_VERTEX);
        frame++;
        return true;
    }

    private static int bufferIndex(GpuBuffer buffer) {
        for (int i = 0; i < buffers; i++) {
            if (BUFFERS[i] == buffer) {
                return i;
            }
        }

        if (buffers == MAX_BUFFERS) {
            return -1;
        }

        BUFFERS[buffers] = buffer;
        return buffers++;
    }

    @Nullable
    private static Batch batch(RenderRegion region, TerrainRenderPass pass) {
        if (region.getStorage(pass) == null) {
            return null;
        }

        MultiDrawBatch batch = region.getCachedBatch(pass);
        return batch.isEmpty() ? null : (Batch) batch;
    }

    private static void update(CommandEncoder encoder, RenderRegion region, Region ours) {
        Batch solid = batch(region, DefaultTerrainRenderPasses.SOLID);
        Batch cutout = batch(region, DefaultTerrainRenderPasses.CUTOUT);
        int solidVersion = solid == null ? 0 : solid.frame7$version();
        int cutoutVersion = cutout == null ? 0 : cutout.frame7$version();
        boolean split = plantBoxes;
        if (ours.slot >= 0 && ours.solidVersion == solidVersion && ours.cutoutVersion == cutoutVersion && ours.split == split) {
            return;
        }

        if (ours.slot < 0) {
            ours.slot = freeSlotCount > 0 ? freeSlots[--freeSlotCount] : slots++;
            pieces = atLeast(pieces, "Frame7 terrain pieces", GpuBuffer.USAGE_COPY_DST | GpuBuffer.USAGE_COPY_SRC, (long) slots * SECTIONS * 2 * 16, true);
        }

        ours.solidVersion = solidVersion;
        ours.cutoutVersion = cutoutVersion;
        ours.split = split;
        ours.solidSize = solid == null ? 0 : ((MultiDrawBatch) solid).size;
        ours.size = ours.solidSize + (cutout == null ? 0 : ((MultiDrawBatch) cutout).size);
        if (ours.size == 0) {
            return;
        }

        if (ours.size > ours.room) {
            release(ours);
            reserve(ours);
        }

        long to = staging(ours.size * COMMAND_BYTES);
        long[] has = new long[4];
        long end;
        if (split) {
            end = write(solid, ours.solidBounds, has, 0, to);
            write(cutout, ours.cutoutBounds, new long[4], SECOND_LAYER | OWN_PLANTS, end);
        } else {
            end = write(solid, ours.bounds, has, 0, to);
            write(cutout, ours.bounds, has, SECOND_LAYER, end);
        }
        encoder.writeToBuffer(
            commands.slice((long) ours.first * COMMAND_BYTES, (long) ours.size * COMMAND_BYTES), MemoryUtil.memByteBuffer(to, ours.size * COMMAND_BYTES)
        );
    }

    private static long write(@Nullable Batch batch, int[] bounds, long[] has, int layer, long to) {
        if (batch == null) {
            return to;
        }

        long sizes = batch.frame7$counts();
        long bases = batch.frame7$bases();
        long offsets = batch.frame7$offsets();
        long sections = batch.frame7$sections();
        int size = ((MultiDrawBatch) batch).size;
        int last = -1;
        for (int i = 0; i < size; i++, to += COMMAND_BYTES) {
            if (MemoryUtil.memGetLong(offsets + i * 8L) != 0) {
                throw new IllegalStateException("Terrain with its own index buffer");
            }

            int section = MemoryUtil.memGetInt(sections + i * 4L);
            int first = 0;
            if (section != last) {
                last = section;
                long bit = 1L << section;
                first = (has[section >> 6] & bit) == 0 ? FIRST_OF_SECTION : 0;
                has[section >> 6] |= bit;
            }

            MemoryUtil.memPutInt(to, MemoryUtil.memGetInt(sizes + i * 4L));
            MemoryUtil.memPutInt(to + 4, MemoryUtil.memGetInt(bases + i * 4L));
            MemoryUtil.memPutInt(to + 8, section | first | layer);
            MemoryUtil.memPutInt(to + 12, bounds[section]);
        }

        return to;
    }

    private static long staging(int bytes) {
        if (bytes > stagingRoom) {
            stagingRoom = Math.max(bytes, stagingRoom * 2);
            staging = MemoryUtil.nmemRealloc(staging, stagingRoom);
        }

        return staging;
    }

    private static void reserve(Region region) {
        int order = Math.max(5, 32 - Integer.numberOfLeadingZeros(region.size - 1));
        region.room = 1 << order;
        if (FREE_COUNT[order] > 0) {
            region.first = FREE[order][--FREE_COUNT[order]];
            return;
        }

        region.first = commandsEnd;
        commandsEnd += region.room;
        commands = atLeast(commands, "Frame7 terrain list", GpuBuffer.USAGE_COPY_DST | GpuBuffer.USAGE_COPY_SRC, (long) commandsEnd * COMMAND_BYTES, true);
    }

    private static void release(Region region) {
        if (region.room == 0) {
            return;
        }

        int order = Integer.numberOfTrailingZeros(region.room);
        if (FREE[order] == null) {
            FREE[order] = new int[16];
        } else if (FREE_COUNT[order] == FREE[order].length) {
            FREE[order] = Arrays.copyOf(FREE[order], FREE_COUNT[order] * 2);
        }

        FREE[order][FREE_COUNT[order]++] = region.first;
        region.room = 0;
    }

    private static GpuBuffer atLeast(@Nullable GpuBuffer buffer, String name, int usage, long bytes, boolean keep) {
        if (buffer != null && buffer.size() >= bytes) {
            return buffer;
        }

        GpuBuffer larger = RenderSystem.getDevice().createBuffer(() -> name, usage, Math.max(1 << 16, bytes * 2));
        if (keep) {
            CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
            long zeros = MemoryUtil.nmemCalloc(1, larger.size());
            encoder.writeToBuffer(larger.slice(), MemoryUtil.memByteBuffer(zeros, (int) larger.size()));
            MemoryUtil.nmemFree(zeros);
            if (buffer != null) {
                encoder.copyToBuffer(buffer.slice(), larger.slice(0, buffer.size()));
            }
        }

        if (buffer != null) {
            buffer.close();
        }

        return larger;
    }

    public static boolean isReady() {
        return ready;
    }

    public static boolean draw(RenderPass pass, Renderer renderer, GpuBufferSlice globals, GpuBuffer times, GpuSampler sampler) {
        if (!ready) {
            return false;
        }

        ready = false;
        GpuBuffer indices = renderer.frame7$indexBuffer();
        CompiledRenderPipeline solid = pipeline(renderer, DefaultTerrainRenderPasses.SOLID);
        CompiledRenderPipeline cutout = pipeline(renderer, DefaultTerrainRenderPasses.CUTOUT);
        if (indices == null || solid == null || cutout == null) {
            fail(new IllegalStateException("No shader for terrain"));
            return false;
        }

        bindGlobals(globals);
        choose(0);
        for (int phase = 0; phase < 2; phase++) {
            if (phase == 1) {
                testBoxes(globals);
                choose(1);
            }

            layer(pass, solid, DefaultTerrainRenderPasses.SOLID, phase, indices, globals, times, sampler);
            layer(pass, cutout, DefaultTerrainRenderPasses.CUTOUT, phase, indices, globals, times, sampler);
        }

        drew = true;
        return true;
    }

    private static void layer(
        RenderPass pass,
        CompiledRenderPipeline pipeline,
        TerrainRenderPass terrain,
        int phase,
        GpuBuffer indices,
        GpuBufferSlice globals,
        GpuBuffer times,
        GpuSampler sampler
    ) {
        int layer = terrain == DefaultTerrainRenderPasses.SOLID ? 0 : 1;
        boolean bound = false;
        for (int buffer = 0; buffer < buffers; buffer++) {
            int size = SIZES[buffer * 2 + layer];
            if (size == 0) {
                continue;
            }

            if (!bound) {
                bound = true;
                pass.setPipeline(pipeline);
                pass.setIndexBuffer(indices, IndexType.INT);
                pass.setUniform("u_Globals", globals);
                pass.setUniform("u_SectionTimeInfo", times);
                MergedFaces.bind(pass);
                pass.setUniform("u_LightTex", Minecraft.getInstance().gameRenderer.lightmap(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
                pass.setUniform("u_BlockTex", terrain.getAtlas(), sampler);
                pass.setVertexBuffer(1, regionSlice);
            }

            int list = phase * LISTS + buffer * 2 + layer;
            int most = Math.max(2, size);
            pass.setVertexBuffer(0, BUFFERS[buffer].slice());
            countBuffer = ((GlBuffer) counts).handle();
            countOffset = list * 4L;
            try {
                pass.drawIndexedIndirect(output.slice((long) BASES[list] * DRAW_BYTES, (long) most * DRAW_BYTES), most);
            } finally {
                countBuffer = 0;
            }
        }
    }

    public static boolean drawList(int mode, int type, long offset, int most) {
        if (countBuffer == 0) {
            return false;
        }

        GlStateManager._glBindBuffer(ARBIndirectParameters.GL_PARAMETER_BUFFER_ARB, countBuffer);
        ARBIndirectParameters.glMultiDrawElementsIndirectCountARB(mode, type, offset, countOffset, most, 0);
        return true;
    }

    public static boolean wasForeign() {
        boolean was = foreign;
        foreign = false;
        return was;
    }

    private static void storage(int binding, GpuBuffer buffer) {
        GL33C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, binding, ((GlBuffer) buffer).handle());
    }

    private static void storage(int binding, GpuBufferSlice slice) {
        GL33C.glBindBufferRange(GL43C.GL_SHADER_STORAGE_BUFFER, binding, ((GlBuffer) slice.buffer()).handle(), slice.offset(), slice.length());
    }

    private static void choose(int phase) {
        foreign = true;
        GlStateManager._glUseProgram(select);
        if (phase == 0) {
            storage(0, commands);
            storage(1, regionSlice);
            storage(2, workSlice);
            storage(3, pieces);
            storage(4, counts);
            storage(5, output);
            storage(6, boxList);
            GL33C.glUniform1ui(selectFrame, frame);
            GL33C.glUniform1uiv(selectBases, BASES);
        } else {
            GL43C.glMemoryBarrier(GL43C.GL_SHADER_STORAGE_BARRIER_BIT);
        }

        GL33C.glUniform1ui(selectPhase, phase);
        GL43C.glDispatchCompute(works, 1, 1);
        GL43C.glMemoryBarrier(GL43C.GL_SHADER_STORAGE_BARRIER_BIT | GL43C.GL_COMMAND_BARRIER_BIT);
    }

    private static void testBoxes(GpuBufferSlice globals) {
        foreign = true;
        GlStateManager._glUseProgram(boxes);
        GlStateManager._glBindVertexArray(emptyArray);
        bindGlobals(globals);
        GL33C.glUniform1ui(boxFrame, frame);
        GlStateManager._enableDepthTest();
        GlStateManager._depthFunc(GL33C.GL_GEQUAL);
        GlStateManager._depthMask(false);
        GlStateManager._colorMask(0, 0);
        GlStateManager._disableCull();
        GlStateManager._disablePolygonOffset();
        GlStateManager._polygonMode(GL33C.GL_FRONT_AND_BACK, GL33C.GL_FILL);
        GlStateManager._glBindBuffer(GL43C.GL_DRAW_INDIRECT_BUFFER, ((GlBuffer) counts).handle());
        GL43C.glDrawArraysIndirect(GL33C.GL_TRIANGLES, BOX_ARGUMENTS * 4L);
    }

    private static void bindGlobals(GpuBufferSlice globals) {
        int globalsBuffer = ((GlBuffer) globals.buffer()).handle();
        GL33C.glBindBufferRange(GL33C.GL_UNIFORM_BUFFER, GLOBALS_BINDING, globalsBuffer, globals.offset(), globals.length());
        DriverState.hasUniformBuffer(GLOBALS_BINDING, globalsBuffer, globals.offset(), globals.length());
    }

    private static final int GLOBALS_BINDING = 30;

    @Nullable
    private static CompiledRenderPipeline pipeline(Renderer renderer, TerrainRenderPass pass) {
        return RenderSystem.getCompiledPipelineNullable(PIPELINES.computeIfAbsent(renderer.frame7$pipeline(pass), HiddenTerrain::derive));
    }

    private static RenderPipeline derive(RenderPipeline from) {
        Map<ShaderType, Identifier> shaders = new EnumMap<>(from.getShaders());
        shaders.put(ShaderType.VERTEX, Identifier.fromNamespaceAndPath("frame7", SHADER + ORIGINAL.getPath()));
        VertexFormat[] formats = new VertexFormat[16];
        formats[0] = ChunkMeshFormats.COMPACT.getVertexFormat();
        formats[1] = REGION;
        ColorTargetState[] targets = from.getColorTargetStates().toArray(new ColorTargetState[0]);
        RenderPipeline.Snippet copy = new RenderPipeline.Snippet(
            shaders,
            Optional.of(from.getShaderDefines()),
            Optional.of(from.getBindGroupLayouts()),
            targets,
            targets.length,
            Optional.ofNullable(from.getDepthStencilState()),
            Optional.of(from.getPolygonMode()),
            Optional.of(from.isCull()),
            formats,
            Optional.of(from.getPrimitiveTopology()),
            0
        );
        return RenderPipeline.builder(copy).withLocation(Identifier.fromNamespaceAndPath("frame7", SHADER + from.getLocation().getPath())).build();
    }

    @Nullable
    static String source(ShaderSource sources) {
        String original = sources.getShader(ORIGINAL, ShaderType.VERTEX);
        if (original == null) {
            return null;
        }

        Matcher values = REGION_VALUES.matcher(original);
        return values.find() ? original.substring(0, values.start()) + REGION_INPUT + original.substring(values.end()) : null;
    }

    private static void compile() {
        select = program(shader(GL43C.GL_COMPUTE_SHADER, SELECT));
        boxes = program(shader(GL33C.GL_VERTEX_SHADER, BOX_CORNERS), shader(GL33C.GL_FRAGMENT_SHADER, BOX_PIXELS));
        selectFrame = GL33C.glGetUniformLocation(select, "frame");
        selectPhase = GL33C.glGetUniformLocation(select, "phase");
        selectBases = GL33C.glGetUniformLocation(select, "bases");
        boxFrame = GL33C.glGetUniformLocation(boxes, "frame");
        emptyArray = GL33C.glGenVertexArrays();
    }

    private static int shader(int type, String source) {
        int shader = GL33C.glCreateShader(type);
        GL33C.glShaderSource(shader, source);
        GL33C.glCompileShader(shader);
        if (GL33C.glGetShaderi(shader, GL33C.GL_COMPILE_STATUS) == 0) {
            throw new IllegalStateException("Shader " + type + ": " + GL33C.glGetShaderInfoLog(shader));
        }

        return shader;
    }

    private static int program(int... shaders) {
        int program = GL33C.glCreateProgram();
        for (int shader : shaders) {
            GL33C.glAttachShader(program, shader);
        }

        GL33C.glLinkProgram(program);
        if (GL33C.glGetProgrami(program, GL33C.GL_LINK_STATUS) == 0) {
            throw new IllegalStateException("Program: " + GL33C.glGetProgramInfoLog(program));
        }

        for (int shader : shaders) {
            GL33C.glDeleteShader(shader);
        }

        return program;
    }

    private static final String PIECE = "struct Piece { uint seen; uint drawn; uint visible; uint tested; };";

    private static final String BOX = """
        layout(std430, binding = 1) readonly buffer Regions { uint region[]; };

        void box(uint at, uint section, uint bounds, out vec3 low, out vec3 high) {
            vec3 origin = uintBitsToFloat(uvec3(region[at * 6u], region[at * 6u + 1u], region[at * 6u + 2u]))
                + vec3((uvec3(section) >> uvec3(5u, 0u, 2u)) & uvec3(7u, 3u, 7u)) * 16.0 - 8.0""" + SodiumFit.BOX_CAMERA + """
                ;
            low = origin + vec3((uvec3(bounds) >> uvec3(0u, 10u, 20u)) & 31u);
            high = origin + vec3(((uvec3(bounds) >> uvec3(5u, 15u, 25u)) & 31u) + 1u);
            float more = 0.01 + length(max(abs(low), abs(high))) * 0.0001;
            low -= more;
            high += more;
        }
        """;

    private static final String SELECT = """
        #version 430 core
        layout(local_size_x = 64) in;

        struct Command { uint count; int base; uint section; uint bounds; };
        """ + PIECE + """
        layout(std430, binding = 0) readonly buffer Source { Command source[]; };
        layout(std430, binding = 2) readonly buffer Work { uvec4 work[]; };
        layout(std430, binding = 3) buffer Pieces { Piece pieces[]; };
        layout(std430, binding = 4) buffer Counts { uint counts[]; };
        layout(std430, binding = 5) writeonly buffer Draws { uint draws[]; };
        layout(std430, binding = 6) writeonly buffer Boxes { uvec4 boxes[]; };
        layout(std140, binding = 30) uniform Globals { mat4 projection; mat4 modelView; """ + SodiumFit.BOX_GLOBALS + """
         };
        uniform uint frame;
        uniform uint phase;
        uniform uint bases[64];

        """ + BOX + """

        // What passed its last test is drawn without a new one. It is tested itself in the first frame after that, and then in 1 of 8
        const uint KEEP = 1000u;
        const uint AGAIN = 7u;

        shared uint taken[4];
        shared uint tested[2];
        shared uint start[3];
        shared uint inView[2];

        // False if the box lies wholly outside one side of the view, or behind the camera
        bool onScreen(vec3 low, vec3 high) {
            mat4 view = projection * modelView;
            uint outside = 31u;
            for (int c = 0; c < 8; c++) {
                vec4 q = view * vec4((c & 1) == 0 ? low.x : high.x, (c & 2) == 0 ? low.y : high.y, (c & 4) == 0 ? low.z : high.z, 1.0);
                outside &= (q.x < -q.w ? 1u : 0u) | (q.x > q.w ? 2u : 0u) | (q.y < -q.w ? 4u : 0u) | (q.y > q.w ? 8u : 0u) | (q.w <= 0.0 ? 16u : 0u);
            }

            return outside == 0u;
        }

        uint before(uint low, uint high, uint at) {
            return at < 32u ? uint(bitCount(low & ((1u << at) - 1u))) : uint(bitCount(low) + bitCount(high & ((1u << (at - 32u)) - 1u)));
        }

        void main() {
            uvec4 job = work[gl_WorkGroupID.x];
            uint i = gl_LocalInvocationID.x;
            if (i < 4u) {
                taken[i] = 0u;
            }

            if (i < 2u) {
                tested[i] = 0u;
                inView[i] = 0u;
            }

            memoryBarrierShared();
            barrier();
            bool take = false;
            bool test = false;
            uint layer = 0u;
            uint key = 0u;
            Command command = Command(0u, 0, 0u, 0u);
            if (i < job.y) {
                command = source[job.x + i];
                uint section = command.section & 255u;
                key = (region[job.z * 6u + 5u] * 256u + section) * 2u + ((command.section >> 10) & 1u);
                layer = (command.section >> 9) & 1u;
                if (phase == 0u) {
                    vec3 low, high;
                    box(job.z, section, command.bounds, low, high);
                    bool near = all(lessThan(low, vec3(1.5))) && all(greaterThan(high, vec3(-1.5)));
                    // Off screen: neither drawn nor tested, so that a piece keeps what its last test said. The lists can be
                    // wider than the view (see SteadyLists)
                    bool shown = near || onScreen(low, high);
                    take = shown && (near || frame - pieces[key].visible <= KEEP);
                    // Counted for the processor, to see whether the search pays
                    if (shown) {
                        atomicAdd(inView[0], command.count);
                        if (take) {
                            atomicAdd(inView[1], command.count);
                        }
                    }

                    if ((command.section & 256u) != 0u) {
                        test = !near && shown && (!take || pieces[key].drawn != frame - 1u || ((key + frame) & AGAIN) == 0u);
                        if (take) {
                            pieces[key].drawn = frame;
                        }

                        if (test) {
                            pieces[key].tested = frame;
                        }
                    }
                } else {
                    bool seen = pieces[key].seen == frame;
                    take = seen && pieces[key].drawn != frame;
                    if (take) {
                        atomicAdd(inView[1], command.count);
                    }
                    // Only this step writes it and only the other one reads it, so all draws of a piece agree
                    if ((command.section & 256u) != 0u && pieces[key].tested == frame) {
                        pieces[key].visible = seen ? frame : 0u;
                    }
                }
            }

            if (take) {
                atomicOr(taken[layer * 2u + (i >> 5)], 1u << (i & 31u));
            }

            if (test) {
                atomicOr(tested[i >> 5], 1u << (i & 31u));
            }

            memoryBarrierShared();
            barrier();
            uint list = phase * 32u + job.w * 2u;
            if (i < 2u) {
                uint size = uint(bitCount(taken[i * 2u]) + bitCount(taken[i * 2u + 1u]));
                start[i] = size == 0u ? 0u : atomicAdd(counts[list + i], size);
            } else if (i == 2u) {
                uint size = uint(bitCount(tested[0]) + bitCount(tested[1]));
                start[2] = size == 0u ? 0u : atomicAdd(counts[64], size * 18u) / 18u;
            } else if (i == 3u) {
                if (inView[0] != 0u) {
                    atomicAdd(counts[68], inView[0]);
                }

                if (inView[1] != 0u) {
                    atomicAdd(counts[69], inView[1]);
                }
            }

            memoryBarrierShared();
            barrier();
            if (take) {
                uint to = (bases[list + layer] + start[layer] + before(taken[layer * 2u], taken[layer * 2u + 1u], i)) * 5u;
                draws[to] = command.count;
                draws[to + 1u] = 1u;
                draws[to + 2u] = 0u;
                draws[to + 3u] = uint(command.base);
                draws[to + 4u] = job.z;
            }

            if (test) {
                boxes[start[2] + before(tested[0], tested[1], i)] = uvec4(job.z, command.section & 255u, command.bounds, key);
            }
        }
        """;

    private static final String BOX_CORNERS = """
        #version 430 core
        layout(std140, binding = 30) uniform Globals { mat4 projection; mat4 modelView; """ + SodiumFit.BOX_GLOBALS + """
         };
        layout(std430, binding = 6) readonly buffer Boxes { uvec4 boxes[]; };
        flat out uint key;

        """ + BOX + """

        void main() {
            uvec4 one = boxes[gl_VertexID / 18];
            int at = gl_VertexID % 18;
            int side = at / 6;
            int corner = at % 6;
            corner = corner < 3 ? corner : 6 - corner;
            vec3 low, high;
            box(one.x, one.y, one.z, low, high);
            // Only the three sides that can face the camera
            vec3 position;
            int u = (side + 1) % 3;
            int v = (side + 2) % 3;
            position[side] = low[side] > 0.0 ? low[side] : high[side];
            position[u] = (corner & 1) == 0 ? low[u] : high[u];
            position[v] = (corner & 2) == 0 ? low[v] : high[v];
            key = one.w;
            gl_Position = projection * modelView * vec4(position, 1.0);
        }
        """;

    private static final String BOX_PIXELS = """
        #version 430 core
        layout(early_fragment_tests) in;
        """ + PIECE + """
        layout(std430, binding = 3) buffer Pieces { Piece pieces[]; };
        uniform uint frame;
        flat in uint key;

        void main() {
            if (pieces[key].seen != frame) {
                pieces[key].seen = frame;
            }
        }
        """;
}
