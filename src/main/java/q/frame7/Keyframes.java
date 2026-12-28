package q.frame7;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.logging.LogUtils;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import it.unimi.dsi.fastutil.ints.Int2ObjectAVLTreeMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntAVLTreeSet;
import it.unimi.dsi.fastutil.ints.IntSortedSet;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.feature.FeatureFrameContext;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.feature.FeatureRenderer;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.renderer.feature.RenderTypeFeatureRenderer;
import net.minecraft.client.renderer.feature.TextFeatureRenderer;
import net.minecraft.client.renderer.feature.phase.FeatureRenderPhase;
import net.minecraft.client.renderer.feature.submit.SubmitNode;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;
import org.slf4j.Logger;

public final class Keyframes {
    static final Logger LOGGER = LogUtils.getLogger();

    public static boolean active = true;
    public static boolean itemInstances = !Boolean.getBoolean("frame7.noKeyItems");
    public static boolean keepPhases = !Boolean.getBoolean("frame7.noKeepPhases");
    public static long itemCopies, itemCorners, itemDraws, waits;
    public static boolean residency = !Boolean.getBoolean("frame7.noResidency");
    public static boolean fastPacking = !Boolean.getBoolean("frame7.noFastPacking");
    private static final boolean PROFILE = Boolean.getBoolean("frame7.keyProfile")
        || System.getProperty("bench.watch", "").contains("q.frame7.Keyframes.times");
    private static final KeyVisibility VISIBILITY = new KeyVisibility();
    public static long returnsTotal;
    public static long reusedTotal;
    public static int lastHidden;
    public static int PER_TICK = 16;
    public static double nearIn = 5.0;
    public static double nearOut = 6.0;
    private static final double REANCHOR = 256.0;
    private static final int EXACT_FRAMES = 2000;
    private static final int FORGET_FRAMES = 2000;
    private static final int MAX_STORES = 512;

    public enum Kind {
        SOLID, SHADOWS, MODELS, NAME_TAGS, TEXTS, CUSTOM, BLOCKS_AND_ITEMS, AFTER_TERRAIN, SEE_THROUGH
    }

    private static final Kind[] TRANSLUCENT = {Kind.SHADOWS, Kind.MODELS, Kind.NAME_TAGS, Kind.TEXTS, Kind.CUSTOM, Kind.BLOCKS_AND_ITEMS};

    public static boolean building;
    private static boolean failed;
    private static boolean on;
    private static long frame;
    private static long tick;
    private static float partial;
    private static final int LEVELS = 5;
    private static double time;
    private static final long[] LEVEL_NOW = new long[LEVELS];
    private static final float[] LEVEL_BLEND = new float[LEVELS];
    static final int PERIOD = 3 * 16 * 1024;
    private static final double ARC = 0.0811;
    public static double tolerance = 0.5;
    public static int swingBoost = 0;
    private static double buildSeconds = 10.0E-6;
    @Nullable
    private static Vec3 anchor;
    @Nullable
    private static Entity cameraEntity;
    private static double frameSeconds = 0.001;
    private static long lastFrameNanos;

    private static final Int2ObjectOpenHashMap<Keyed> PLAYERS = new Int2ObjectOpenHashMap<>();
    private static final List<Keyed> TAKEN = new ArrayList<>();
    private static final List<Keyed> FORCED = new ArrayList<>();
    private static final List<Keyed> WAITING = new ArrayList<>();
    public static int lastWaiting;
    @SuppressWarnings("unchecked")
    private static final List<Keyed>[] EARLY = new List[]{new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), new ArrayList<>()};
    private static final List<Job> JOBS = new ArrayList<>();
    private static final List<Job> SPARE_JOBS = new ArrayList<>();
    private static final List<Keyed> REJECTED = new ArrayList<>();
    private static final List<Keyed> CHANGED = new ArrayList<>();
    public static boolean rebuildChanged = true;
    public static long changedTotal;
    private static final Map<Kind, Int2ObjectAVLTreeMap<Map<StoreKey, KeyStore>>> STORES = new EnumMap<>(Kind.class);
    private static int storeCount;
    private static final SubmitNodeStorage NOTHING = new SubmitNodeStorage();
    private static final int FACING_AT = 128 + KeyVisibility.BYTES;
    private static final int KEYS_BYTES = FACING_AT + 48;
    private static final long KEYS = MemoryUtil.nmemAlloc(KEYS_BYTES);

    @Nullable
    private static FeatureRenderDispatcher dispatcher;
    @Nullable
    private static StagedVertexBuffer buffer;
    @Nullable
    private static GpuBufferSlice keys;
    private static boolean anySeeThrough;

    public static int lastKeyed;
    public static int lastBuilt;
    public static int lastForced;
    public static long builtTotal;
    public static long rejectedTotal;
    private static final long[] TIMES = new long[6];
    private static final String[] TIME_NAMES = {"submit", "sort", "write", "copy", "upload", "frames"};

    public static String timesPerBuilt() {
        if (!PROFILE) {
            return "disabled";
        }
        long built = Math.max(1L, builtTotal);
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < 5; i++) {
            out.append(TIME_NAMES[i]).append(' ').append(String.format(java.util.Locale.ROOT, "%.1f", TIMES[i] / 1000.0 / built)).append(' ');
        }
        out.append("frames ").append(TIMES[5]);
        return out.toString();
    }

    public static final Object times = new Object() {
        @Override public String toString() {
            return timesPerBuilt();
        }
    };

    static {
        for (Kind kind : Kind.values()) {
            STORES.put(kind, new Int2ObjectAVLTreeMap<>());
        }
    }

    private Keyframes() {
    }

    private static final class Keyed {
        final AbstractClientPlayer player;
        final List<Entry> entries = new ArrayList<>();
        final long[] slots = {-1L, -1L, -1L};
        final double[] at = new double[9];
        long takenFrame = -1L;
        int owner = -1;
        final KeyVisibility.Visit visit = new KeyVisibility.Visit();
        boolean returning;
        long exactUntil;
        int level = -1;
        int runningPerTick = -1;
        double distance;

        Keyed(AbstractClientPlayer player) {
            this.player = player;
        }

        boolean has(long key) {
            return this.slots[slot(key, this.level)] == key;
        }

        boolean recent() {
            return residency && this.visit.recent(tick, lastFrameNanos);
        }

        void evict() {
            release();
            if (this.owner >= 0) {
                VISIBILITY.release(this.owner);
                this.owner = -1;
            }
        }

        void release() {
            for (Entry entry : this.entries) {
                entry.store.release(entry.first, entry.corners);
            }

            this.entries.clear();
            Arrays.fill(this.slots, -1L);
        }
    }

    private record Entry(KeyStore store, int first, int corners) {
    }

    private record Output(KeyStore store, StagedVertexBuffer.Draw draw, int corners, @Nullable Vector3f pivot) {
    }

    static int slot(long key, int level) {
        return (int) ((key >> level) % 3);
    }

    private static final class Job {
        Keyed keyed;
        long key;
        int level;
        double x;
        double y;
        double z;
        boolean ok;
        final SubmitNodeStorage storage = new SubmitNodeStorage();
        final List<FeatureRenderPhase<?>> phases = new ArrayList<>();
        final List<Kind> kinds = new ArrayList<>();
        final it.unimi.dsi.fastutil.ints.IntArrayList orders = new it.unimi.dsi.fastutil.ints.IntArrayList();
        final List<Output> outputs = new ArrayList<>();

        void reset(Keyed keyed, long key) {
            this.keyed = keyed;
            this.key = key;
            this.level = keyed.level;
            this.ok = true;
            this.phases.clear();
            this.kinds.clear();
            this.orders.clear();
            this.outputs.clear();
        }
    }

    public static void beginFrame(Minecraft client, Camera camera, DeltaTracker deltaTracker) {
        frame = Seen.Frame.number;
        long nanos = System.nanoTime();
        if (lastFrameNanos != 0L) {
            frameSeconds += (Mth.clamp((nanos - lastFrameNanos) * 1.0E-9, 1.0E-4, 0.05) - frameSeconds) * 0.05;
        }

        lastFrameNanos = nanos;
        TAKEN.clear();
        boolean wanted = usable(client);
        if (!wanted) {
            if (on) {
                releaseAll();
            }

            on = false;
            keys = null;
            return;
        }

        on = true;
        cameraEntity = camera.entity();
        tick = RenderCache.tick;
        partial = deltaTracker.getGameTimeDeltaPartialTick(true);
        time = (tick + (double) partial) * PER_TICK;
        for (int level = 0; level < LEVELS; level++) {
            int step = 1 << level;
            long at = (long) Math.floor(time / step) * step;
            LEVEL_NOW[level] = at;
            LEVEL_BLEND[level] = (float) ((time - at) / step);
        }
        Vec3 position = camera.position();
        if (anchor == null || anchor.distanceToSqr(position) > REANCHOR * REANCHOR) {
            releaseAll();
            anchor = new Vec3(Math.floor(position.x), Math.floor(position.y), Math.floor(position.z));
        }
    }

    private static boolean usable(Minecraft client) {
        if (!active || !Instanced.enabled || failed || !EntityCulling.fits() || !RenderCache.enabled || client.level == null || client.gameRenderer.useImprovedTransparency()) {
            return false;
        }

        if (!Backend.openGl()) {
            return false;
        }

        try {
            return !Compat.shaderPackInUse();
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }

    public static boolean take(Entity entity, double camX, double camY, double camZ) {
        if (!on || !(entity instanceof AbstractClientPlayer player) || entity instanceof LocalPlayer || entity == cameraEntity) {
            return false;
        }

        if (entity.tickCount < 2 || entity.isCurrentlyGlowing() || entity.isRemoved() || entity.displayFireAnimation()) {
            return false;
        }

        Keyed keyed = PLAYERS.get(entity.getId());
        if (keyed != null && keyed.player != player) {
            keyed.evict();
            PLAYERS.remove(entity.getId());
            keyed = null;
        }

        double near = keyed != null && keyed.takenFrame == frame - 1 ? nearIn : nearOut;
        double distanceSquared = entity.distanceToSqr(camX, camY, camZ);
        if (distanceSquared < near * near) {
            return false;
        }

        if (keyed == null) {
            keyed = new Keyed(player);
            PLAYERS.put(entity.getId(), keyed);
        }

        if (keyed.exactUntil > frame || !EntityCulling.drawn(entity)) {
            return false;
        }

        if (keyed.owner < 0) {
            keyed.owner = VISIBILITY.acquire();
            if (keyed.owner < 0) {
                return false;
            }
        }

        keyed.returning = keyed.takenFrame != frame - 1 && !keyed.entries.isEmpty();
        if (keyed.returning && (!keyed.recent() || !keyed.visit.samePosition(player.getX(), player.getY(), player.getZ()))) {
            keyed.release();
            keyed.returning = false;
        }
        keyed.visit.record(tick, lastFrameNanos, player.getX(), player.getY(), player.getZ());
        keyed.takenFrame = frame;
        keyed.distance = Math.sqrt(distanceSquared);
        TAKEN.add(keyed);
        return true;
    }

    public static void build(Minecraft client, LevelRenderState state, SubmitNodeStorage main) {
        lastKeyed = 0;
        lastBuilt = 0;
        lastForced = 0;
        lastHidden = 0;
        lastWaiting = 0;
        if (!on) {
            return;
        }

        try {
            work(client, state, main);
        } catch (Throwable e) {
            fail(e);
            building = false;
            for (Keyed keyed : TAKEN) {
                drawNormally(client, keyed, state, main);
            }
        }
    }

    private static void work(Minecraft client, LevelRenderState state, SubmitNodeStorage main) {
        lastKeyed = TAKEN.size();
        VISIBILITY.beginFrame();
        Iterator<Keyed> iterator = PLAYERS.values().iterator();
        while (iterator.hasNext()) {
            Keyed keyed = iterator.next();
            if (keyed.takenFrame != frame) {
                if (keyed.owner >= 0) {
                    if (!keyed.entries.isEmpty() && keyed.recent() && !keyed.player.isRemoved()
                        && !keyed.player.isCurrentlyGlowing() && !keyed.player.displayFireAnimation() && keyed.player != cameraEntity
                        && ((Seen) keyed.player).frame7$seen() == (frame << 1)) {
                        lastHidden++;
                        continue;
                    }
                    keyed.evict();
                }

                if (frame - keyed.takenFrame > FORGET_FRAMES || keyed.player.isRemoved()) {
                    iterator.remove();
                }
            }
        }

        SPARE_JOBS.addAll(JOBS);
        JOBS.clear();
        if (TAKEN.isEmpty()) {
            keys = null;
            anySeeThrough = false;
            return;
        }
        FORCED.clear();
        for (List<Keyed> early : EARLY) {
            early.clear();
        }

        double tickSeconds = client.level.tickRateManager().millisecondsPerTick() / 1000.0;
        int most = Math.min(PER_TICK, floorPow2(tickSeconds / frameSeconds / 2.0));
        int least = Math.min(2, most);
        double pixels = pixelsPerBlock(client);
        long lastOfTick = (tick + 1) * PER_TICK;
        for (Keyed keyed : TAKEN) {
            int previous = keyed.level;
            keyed.level = level(keyed, pixels, least, most);
            long now = LEVEL_NOW[keyed.level];
            long next = now + (1L << keyed.level);
            long after = next + (1L << keyed.level);
            if (keyed.returning) {
                returnsTotal++;
                if (KeyVisibility.reusable(previous, keyed.level, keyed.has(now), keyed.has(next))) {
                    reusedTotal++;
                } else {
                    keyed.release();
                }
            }
            if (!keyed.has(now) || !keyed.has(next)) {
                FORCED.add(keyed);
            } else if (after <= lastOfTick && !keyed.has(after)) {
                EARLY[keyed.level].add(keyed);
            }
        }

        CHANGED.clear();
        WAITING.clear();
        if (!FORCED.isEmpty()) {
            FORCED.sort(BY_DISTANCE);
            int budget = Math.max(MIN_BUDGET, (int) (BUDGET_SHARE * frameSeconds / buildSeconds));
            for (Keyed keyed : FORCED) {
                long now = LEVEL_NOW[keyed.level];
                long next = now + (1L << keyed.level);
                boolean hasNow = keyed.has(now);
                boolean hasNext = keyed.has(next);
                if (budget <= 0) {
                    if (!hasNow && !hasNext) {
                        WAITING.add(keyed);
                    }

                    continue;
                }

                if (!hasNow) {
                    job(keyed, now);
                    budget--;
                }

                if (!hasNext) {
                    job(keyed, next);
                    budget--;
                }

                lastForced++;
            }
        }

        for (int level = 0; level < LEVELS; level++) {
            List<Keyed> early = EARLY[level];
            if (early.isEmpty()) {
                continue;
            }

            int step = 1 << level;
            long next = LEVEL_NOW[level] + step;
            double framesLeft = Math.max(1.0, (next - time) / PER_TICK * tickSeconds / frameSeconds);
            int quota = Math.min(early.size(), (int) Math.ceil(early.size() / framesLeft));
            for (int i = 0; i < quota; i++) {
                job(early.get(i), next + step);
            }
        }

        for (Keyed keyed : WAITING) {
            drawNormally(client, keyed, state, main);
        }

        lastWaiting = WAITING.size();
        waits += lastWaiting;
        if (!JOBS.isEmpty()) {
            REJECTED.clear();
            if (PROFILE) TIMES[5]++;
            long runStart = System.nanoTime();
            run(client, state);
            buildSeconds += ((System.nanoTime() - runStart) * 1.0E-9 / JOBS.size() - buildSeconds) * 0.1;
            for (Keyed keyed : REJECTED) {
                drawNormally(client, keyed, state, main);
            }

            rebuildChanged(client, state, main);
        }

        long uploadStart = PROFILE ? System.nanoTime() : 0L;
        pass++;
        ACTIVE_STORES.clear();
        BACK_TO_FRONT.clear();
        for (Keyed keyed : TAKEN) {
            long now = LEVEL_NOW[keyed.level];
            if (!keyed.entries.isEmpty() && (keyed.has(now) || keyed.has(now + (1L << keyed.level)))) {
                VISIBILITY.show(keyed.owner);
                boolean sorted = false;
                for (int i = 0; i < keyed.entries.size(); i++) {
                    KeyStore store = keyed.entries.get(i).store;
                    if (store.lastPass != pass) {
                        store.lastPass = pass;
                        ACTIVE_STORES.add(store);
                        if (store.sorted) store.beginOrder();
                    }
                    sorted |= store.sorted;
                }
                if (sorted) BACK_TO_FRONT.add(keyed);
            }
        }
        if (ACTIVE_STORES.isEmpty()) {
            keys = null;
            anySeeThrough = false;
            return;
        }

        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        order();
        anySeeThrough = false;
        for (KeyStore store : ACTIVE_STORES) {
            store.upload(encoder);
            if (store.sorted) store.finishOrder(encoder);
            store.prepare();
            anySeeThrough |= store.kind == Kind.SEE_THROUGH;
        }

        keys = keys(encoder, state.cameraRenderState);
        if (PROFILE) TIMES[4] += System.nanoTime() - uploadStart;
    }

    private static void rebuildChanged(Minecraft client, LevelRenderState state, SubmitNodeStorage main) {
        if (CHANGED.isEmpty()) {
            return;
        }

        SPARE_JOBS.addAll(JOBS);
        JOBS.clear();
        for (Keyed keyed : CHANGED) {
            if (keyed.exactUntil > frame || keyed.entries.isEmpty()) {
                continue;
            }

            long now = LEVEL_NOW[keyed.level];
            long next = now + (1L << keyed.level);
            if (!keyed.has(now)) {
                job(keyed, now);
            }

            if (!keyed.has(next)) {
                job(keyed, next);
            }
        }

        CHANGED.clear();
        if (JOBS.isEmpty()) {
            return;
        }

        changedTotal += JOBS.size();
        REJECTED.clear();
        run(client, state);
        CHANGED.clear();
        for (Keyed keyed : REJECTED) {
            drawNormally(client, keyed, state, main);
        }
    }

    private static long pass;
    private static final List<KeyStore> ACTIVE_STORES = new ArrayList<>();
    private static final List<Keyed> BACK_TO_FRONT = new ArrayList<>();

    private static void order() {
        if (BACK_TO_FRONT.isEmpty()) return;
        BACK_TO_FRONT.sort(BY_DISTANCE.reversed());
        for (Keyed keyed : BACK_TO_FRONT) {
            for (Entry entry : keyed.entries) {
                if (entry.store.sorted) {
                    entry.store.addOrdered(entry.first, entry.corners);
                }
            }
        }
    }

    private static final java.util.Set<String> REASONS = new java.util.HashSet<>();

    private static void reject(Job job, String reason) {
        job.ok = false;
        if (REASONS.size() < 50 && REASONS.add(reason)) {
            LOGGER.info("Frame7: keyframe refused: {}", reason);
        }
    }

    private static final java.util.Comparator<Keyed> BY_DISTANCE = (a, b) -> Double.compare(a.distance, b.distance);
    private static final int MIN_BUDGET = 4;
    private static final double TELEPORT = 6.0;
    private static final double BUDGET_SHARE = 0.25;

    private static double pixelsPerBlock(Minecraft client) {
        double fov = Math.toRadians(client.options.fov().get());
        return client.getWindow().getHeight() / (2.0 * Math.tan(fov / 2.0));
    }

    private static int level(Keyed keyed, double pixels, int least, int most) {
        double needed = Math.sqrt(ARC * pixels / (tolerance * Math.max(1.0, keyed.distance)));
        int up = ceilPow2(needed);
        int down = ceilPow2(needed / 0.85);
        int current = keyed.runningPerTick;
        int perTick = current < 0 || up > current ? up : down < current ? down : current;
        keyed.runningPerTick = perTick;
        if (swingBoost > 0 && keyed.player.isSwinging()) {
            perTick <<= swingBoost;
        }

        perTick = Math.max(least, Math.min(most, perTick));
        return Integer.numberOfTrailingZeros(PER_TICK / perTick);
    }

    private static int ceilPow2(double value) {
        int whole = (int) Math.min(PER_TICK, Math.ceil(value));
        return whole <= 1 ? 1 : Integer.highestOneBit(whole - 1) << 1;
    }

    private static int floorPow2(double value) {
        return value < 2.0 ? 1 : Integer.highestOneBit((int) Math.min(PER_TICK, value));
    }

    private static void job(Keyed keyed, long key) {
        Job job = SPARE_JOBS.isEmpty() ? new Job() : SPARE_JOBS.removeLast();
        job.reset(keyed, key);
        JOBS.add(job);
    }

    private static GpuBufferSlice keys(CommandEncoder encoder, CameraRenderState cameraState) {
        Vec3 camera = cameraState.pos;
        for (int level = 0; level < LEVELS; level++) {
            long now = LEVEL_NOW[level];
            long next = now + (1L << level);
            long at = KEYS + level * 16L;
            MemoryUtil.memPutInt(at, tag(now));
            MemoryUtil.memPutInt(at + 4, slot(now, level));
            MemoryUtil.memPutInt(at + 8, slot(next, level));
            MemoryUtil.memPutInt(at + 12, tag(next));
        }

        for (int i = 0; i < 8; i++) {
            MemoryUtil.memPutFloat(KEYS + 80 + i * 4L, i < LEVELS ? LEVEL_BLEND[i] : 0.0F);
        }

        MemoryUtil.memPutFloat(KEYS + 112, (float) (anchor.x - camera.x));
        MemoryUtil.memPutFloat(KEYS + 116, (float) (anchor.y - camera.y));
        MemoryUtil.memPutFloat(KEYS + 120, (float) (anchor.z - camera.z));
        MemoryUtil.memPutFloat(KEYS + 124, 0.0F);
        for (int i = 0; i < VISIBILITY.words.length; i++) {
            MemoryUtil.memPutInt(KEYS + 128 + i * 4L, VISIBILITY.words[i]);
        }
        FACING.set(cameraState.orientation);
        for (int column = 0; column < 3; column++) {
            for (int row = 0; row < 3; row++) {
                MemoryUtil.memPutFloat(KEYS + FACING_AT + column * 16L + row * 4L, FACING.get(column, row));
            }
            MemoryUtil.memPutFloat(KEYS + FACING_AT + column * 16L + 12L, 0.0F);
        }
        return encoder.transientMemory().uploadGpu(MemoryUtil.memByteBuffer(KEYS, KEYS_BYTES), 256, GpuBuffer.USAGE_UNIFORM);
    }

    private static final Matrix3f FACING = new Matrix3f();

    static int tag(long key) {
        return (int) Math.floorMod(key, (long) PERIOD);
    }

    private static void run(Minecraft client, LevelRenderState state) {
        FeatureRenderDispatcher own = dispatcher(client);
        StagedVertexBuffer staged = buffer;
        EntityRenderDispatcher entities = client.getEntityRenderDispatcher();
        CameraRenderState camera = state.cameraRenderState;
        Vec3 at = anchor;
        building = true;
        FeatureRenderDispatcher.PreparedFrame prepared = null;
        boolean drained = false;
        long t0 = PROFILE ? System.nanoTime() : 0L;
        try {
            PoseStack pose = new PoseStack();
            for (Job job : JOBS) {
                float keyPartial = (float) ((job.key - tick * PER_TICK) / (double) PER_TICK);
                EntityRenderState extracted = entities.extractEntity(job.keyed.player, keyPartial);
                job.x = extracted.x;
                job.y = extracted.y;
                job.z = extracted.z;
                entities.submit(extracted, camera, extracted.x - at.x, extracted.y - at.y, extracted.z - at.z, pose, job.storage);
            }

            FeatureFrameContext context = new FeatureFrameContext(
                client.gameRenderer.gameRenderState().optionsRenderState,
                client.font,
                client.getModelManager().getBlockStateModelSet(),
                client.getBlockColors(),
                client.getTextureManager(),
                client.getAtlasManager(),
                client.gameRenderer.lightmap(),
                staged
            );
            long t1 = PROFILE ? System.nanoTime() : 0L;
            if (PROFILE) TIMES[0] += t1 - t0;
            FeatureRenderDispatcher.PreparedFrame frame = own.preparedFrame.begin(context, NOTHING);
            prepared = frame;
            for (Job job : JOBS) {
                SubmitNodeStorage storage = job.storage;
                storage.drainPhases(phase -> {
                    Kind kind = null;
                    int order = 0;
                    if (phase == storage.seeThrough()) {
                        kind = Kind.SEE_THROUGH;
                    } else {
                        for (Int2ObjectMap.Entry<SubmitNodeCollection> entry : storage.getSubmitsPerOrder().int2ObjectEntrySet()) {
                            kind = kindOf(entry.getValue(), phase);
                            if (kind != null) {
                                order = entry.getIntKey();
                                break;
                            }
                        }
                    }
                    if (kind == null) {
                        reject(job, "phase " + phase);
                    }
                    job.phases.add(phase);
                    job.kinds.add(kind);
                    job.orders.add(order);
                    phase.sortInto(new FeatureRenderDispatcher.PhaseSubmitGrouper(frame, phase));
                });
            }

            drained = true;
            for (FeatureRenderer<?> renderer : own.featureRenderers.values()) {
                renderer.beginPrepare(context);
            }

            if (PROFILE) TIMES[1] += System.nanoTime() - t1;

            for (Job job : JOBS) {
                if (job.keyed.exactUntil > Keyframes.frame) continue;
                for (int i = 0; i < job.phases.size(); i++) {
                    List<FeatureRenderDispatcher.PreparedGroup<?>> groups = frame.groupsByPhase.get(job.phases.get(i));
                    if (groups == null || !job.ok) {
                        continue;
                    }

                    for (FeatureRenderDispatcher.PreparedGroup<?> group : groups) {
                        FeatureRenderer<?> renderer = own.featureRenderers.getOrThrow(group.featureType);
                        if (!(renderer instanceof RenderTypeFeatureRenderer<?> typed)) {
                            reject(job, "renderer " + renderer.getClass().getName());
                            break;
                        }

                        long w = PROFILE ? System.nanoTime() : 0L;
                        if (itemInstances && group.featureType == ItemFeatureRenderer.TYPE && !group.strictlyOrdered
                            && job.kinds.get(i) == Kind.SOLID && Instanced.usable()
                            && captureItems(job, job.orders.getInt(i), frame.allSubmits, group, staged)) {
                            if (PROFILE) TIMES[2] += System.nanoTime() - w;
                            continue;
                        }
                        if (group.featureType == TextFeatureRenderer.TYPE && facingText
                            && captureFacing(job, job.kinds.get(i), job.orders.getInt(i), typed, context, frame.allSubmits, group, staged, camera)) {
                            if (PROFILE) TIMES[2] += System.nanoTime() - w;
                            continue;
                        }
                        typed.currentGroup = new RenderTypeFeatureRenderer.Group(staged, !group.strictlyOrdered);
                        buildPart(typed, context, frame.allSubmits.subList(group.fromInclusive, group.toInclusive + 1));
                        staged.finishLastVertexBuilder();
                        Instanced.Group built = (Instanced.Group) (Object) typed.currentGroup;
                        typed.currentGroup = null;
                        capture(job, job.kinds.get(i), job.orders.getInt(i), built, null);
                        if (PROFILE) TIMES[2] += System.nanoTime() - w;
                    }
                }

                if (job.ok) {
                    long c = PROFILE ? System.nanoTime() : 0L;
                    accept(job);
                    if (PROFILE) TIMES[3] += System.nanoTime() - c;
                    lastBuilt++;
                    builtTotal++;
                } else {
                    job.keyed.release();
                    job.keyed.exactUntil = Keyframes.frame + EXACT_FRAMES;
                    REJECTED.add(job.keyed);
                    rejectedTotal++;
                }
            }

            for (FeatureRenderer<?> renderer : own.featureRenderers.values()) {
                renderer.finishPrepare(context);
            }
        } finally {
            building = false;
            staged.finishLastVertexBuilder();
            for (StagedVertexBuffer.Draw draw : staged.draws) {
                draw.freeVertexData();
            }

            for (FeatureRenderer<?> renderer : own.featureRenderers.values()) {
                if (renderer instanceof RenderTypeFeatureRenderer<?> typed) {
                    typed.currentGroup = null;
                }
            }

            if (prepared != null) {
                prepared.close();
            } else {
                staged.endDraw();
            }

            BOXES.clear();
            if (!drained || !keepPhases) {
                for (Job job : JOBS) {
                    job.storage.drainPhases(phase -> phase.sortInto((submit, strictlyOrdered) -> {}));
                }
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static <S extends SubmitNode> void buildPart(RenderTypeFeatureRenderer<S> renderer, FeatureFrameContext context, List<SubmitNode> submits) {
        renderer.buildGroup(context, (List<S>) (List<?>) submits);
    }

    @Nullable
    private static Kind kindOf(SubmitNodeCollection collection, FeatureRenderPhase<?> phase) {
        if (phase == collection.solid) {
            return Kind.SOLID;
        } else if (phase == collection.shadows) {
            return Kind.SHADOWS;
        } else if (phase == collection.translucentModels) {
            return Kind.MODELS;
        } else if (phase == collection.nameTags) {
            return Kind.NAME_TAGS;
        } else if (phase == collection.texts) {
            return Kind.TEXTS;
        } else if (phase == collection.translucentCustomGeometry) {
            return Kind.CUSTOM;
        } else if (phase == collection.translucentBlocksAndItems) {
            return Kind.BLOCKS_AND_ITEMS;
        } else if (phase == collection.afterTerrain) {
            return Kind.AFTER_TERRAIN;
        }

        return null;
    }

    private static final Map<StagedVertexBuffer.Draw, RenderType> BOXES = new java.util.IdentityHashMap<>();

    public static void noteBoxes(StagedVertexBuffer.Draw draw, RenderType renderType) {
        BOXES.put(draw, renderType);
    }

    private static boolean captureItems(Job job, int order, List<SubmitNode> submits,
        FeatureRenderDispatcher.PreparedGroup<?> group, StagedVertexBuffer staged) {
        int first = job.outputs.size();
        for (int i = group.fromInclusive; i <= group.toInclusive; i++) {
            ItemFeatureRenderer.Submit s = (ItemFeatureRenderer.Submit) submits.get(i);
            KeyItems.Mesh mesh = KeyItems.get(s);
            RenderType type = mesh == null ? null : mesh.type(s);
            KeyStore own = mesh == null ? null : store(Kind.SOLID, order, type, KeyShaders.itemLayout(), Instanced.derived(type.pipeline()), mesh);
            if (own == null || own.broken) {
                while (job.outputs.size() > first) job.outputs.removeLast();
                return false;
            }
            StagedVertexBuffer.Draw draw = staged.appendDraw(KeyItems.COPY, type.primitiveTopology());
            ItemMeshes.writeCopy(Instanced.append(staged, draw, 1, mesh.indices), s);
            job.outputs.add(new Output(own, draw, 1, null));
        }
        for (int i = first; i < job.outputs.size(); i++) {
            itemCopies++;
            itemCorners += job.outputs.get(i).store.mesh.indices / 6 * 4;
        }
        return true;
    }

    public static boolean facingText = true;
    private static final List<Matrix4f> FLAT = new ArrayList<>();
    private static final Matrix3f TURN = new Matrix3f();
    private static final Matrix3f REST = new Matrix3f();

    private static boolean captureFacing(
        Job job, Kind kind, int order, RenderTypeFeatureRenderer<?> typed, FeatureFrameContext context, List<SubmitNode> submits,
        FeatureRenderDispatcher.PreparedGroup<?> group, StagedVertexBuffer staged, CameraRenderState camera
    ) {
        TURN.set(camera.orientation).transpose();
        FLAT.clear();
        for (int i = group.fromInclusive; i <= group.toInclusive; i++) {
            Matrix4f flat = flat(((TextFeatureRenderer.Submit) submits.get(i)).pose());
            if (flat == null) {
                return false;
            }

            FLAT.add(flat);
        }

        for (int i = group.fromInclusive; i <= group.toInclusive && job.ok; i++) {
            TextFeatureRenderer.Submit text = (TextFeatureRenderer.Submit) submits.get(i);
            Matrix4fc pose = text.pose();
            typed.currentGroup = new RenderTypeFeatureRenderer.Group(staged, !group.strictlyOrdered);
            buildPart(typed, context, List.of(new TextFeatureRenderer.Submit(FLAT.get(i - group.fromInclusive), text.displayMode(), text.lightCoords(), text.content())));
            staged.finishLastVertexBuilder();
            Instanced.Group built = (Instanced.Group) (Object) typed.currentGroup;
            typed.currentGroup = null;
            capture(job, kind, order, built, new Vector3f(pose.m30(), pose.m31(), pose.m32()));
        }

        return true;
    }

    @Nullable
    private static Matrix4f flat(Matrix4fc pose) {
        TURN.mul(pose.get3x3(REST), REST);
        float most = Math.max(Math.abs(REST.m00), Math.max(Math.abs(REST.m11), Math.abs(REST.m22))) * 1.0E-4F;
        if (Math.abs(REST.m01) > most || Math.abs(REST.m02) > most || Math.abs(REST.m10) > most
            || Math.abs(REST.m12) > most || Math.abs(REST.m20) > most || Math.abs(REST.m21) > most) {
            return null;
        }

        return new Matrix4f().scaling(REST.m00, REST.m11, REST.m22);
    }

    private static void capture(Job job, Kind kind, int order, Instanced.Group group, @Nullable Vector3f pivot) {
        List<StagedVertexBuffer.Draw> draws = group.frame7$draws();
        for (int i = 0; i < draws.size() && job.ok; i++) {
            StagedVertexBuffer.Draw draw = draws.get(i);
            RenderType renderType;
            KeyShaders.Layout layout;
            com.mojang.renderpearl.api.pipeline.RenderPipeline base;
            if (((Instanced.Holder) draw).frame7$drawing() != null) {
                renderType = BOXES.get(draw);
                if (renderType == null) {
                    reject(job, "instanced draw " + draw.format);
                    return;
                }

                layout = KeyShaders.boxLayout(draw.format);
                base = Instanced.derived(renderType.pipeline());
            } else {
                if (draw.primitiveTopology != PrimitiveTopology.QUADS) {
                    reject(job, "draw " + draw.primitiveTopology);
                    return;
                }

                if (draw.isEmpty()) {
                    continue;
                }

                renderType = group.frame7$renderType(i);
                layout = renderType == null ? null : pivot != null ? KeyShaders.facingLayout(draw.format) : KeyShaders.layout(draw.format, kind == Kind.SHADOWS);
                if (layout == null || renderType.format() != draw.format) {
                    reject(job, "type " + renderType + " format " + draw.format + " layout " + layout);
                    return;
                }

                base = renderType.pipeline();
            }

            if (base == null || draw.vertexCount == 0) {
                if (base == null) {
                    reject(job, "no base pipeline for " + renderType);
                }
                continue;
            }

            KeyStore store = store(kind, order, renderType, layout, base, null);
            if (store == null || store.broken) {
                reject(job, "store " + renderType);
                return;
            }

            job.outputs.add(new Output(store, draw, draw.vertexCount, pivot));
        }
    }

    @Nullable
    private static KeyStore store(Kind kind, int order, RenderType renderType, KeyShaders.Layout layout, com.mojang.renderpearl.api.pipeline.RenderPipeline base, KeyItems.Mesh mesh) {
        Map<StoreKey, KeyStore> stores = STORES.get(kind).computeIfAbsent(order, o -> new java.util.LinkedHashMap<>());
        StoreKey key = new StoreKey(renderType, layout, mesh);
        KeyStore store = stores.get(key);
        if (store == null) {
            if (storeCount >= MAX_STORES || (mesh != null && storeCount >= MAX_STORES - 64)) {
                return null;
            }

            boolean sorted = kind == Kind.SEE_THROUGH || kind == Kind.MODELS || kind == Kind.BLOCKS_AND_ITEMS;
            store = new KeyStore(kind, renderType, layout, base, sorted);
            store.mesh = mesh;
            stores.put(key, store);
            storeCount++;
        }

        return store;
    }

    private record StoreKey(RenderType renderType, KeyShaders.Layout layout, KeyItems.Mesh mesh) {
    }

    private static void accept(Job job) {
        Keyed keyed = job.keyed;
        List<Output> outputs = job.outputs;
        boolean same = keyed.entries.size() == outputs.size();
        for (int i = 0; same && i < outputs.size(); i++) {
            Entry entry = keyed.entries.get(i);
            same = entry.store == outputs.get(i).store && entry.corners == outputs.get(i).corners;
        }

        boolean fresh = !same;
        if (fresh) {
            if (rebuildChanged && !keyed.entries.isEmpty()) {
                CHANGED.add(keyed);
            }

            keyed.release();
            for (Output output : outputs) {
                keyed.entries.add(new Entry(output.store, output.store.allocate(output.corners), output.corners));
            }
        }

        int slot = slot(job.key, job.level);
        for (int other = 0; other < 3 && !fresh; other++) {
            if (other != slot && keyed.slots[other] != -1L) {
                double dx = keyed.at[other * 3] - job.x;
                double dy = keyed.at[other * 3 + 1] - job.y;
                double dz = keyed.at[other * 3 + 2] - job.z;
                if (dx * dx + dy * dy + dz * dz > TELEPORT * TELEPORT) {
                    fresh = true;
                    Arrays.fill(keyed.slots, -1L);
                }
            }
        }

        keyed.at[slot * 3] = job.x;
        keyed.at[slot * 3 + 1] = job.y;
        keyed.at[slot * 3 + 2] = job.z;
        int tag = tag(job.key);
        for (int i = 0; i < outputs.size(); i++) {
            Output output = outputs.get(i);
            Entry entry = keyed.entries.get(i);
            int at = entry.first;
            int size = output.store.layout.sourceBytes;
            for (ByteBufferBuilder.Result result : output.draw.vertexBufferSlices) {
                ByteBuffer bytes = result.byteBuffer();
                int corners = bytes.remaining() / size;
                output.store.write(at, corners, MemoryUtil.memAddress(bytes), slot, tag, KeyVisibility.packed(keyed.owner, job.level), fresh, output.pivot);
                at += corners;
            }
        }

        keyed.slots[slot] = job.key;
    }

    private static void drawNormally(Minecraft client, Keyed keyed, LevelRenderState state, SubmitNodeStorage main) {
        try {
            EntityRenderDispatcher entities = client.getEntityRenderDispatcher();
            EntityRenderState extracted = entities.extractEntity(keyed.player, partial);
            Vec3 camera = state.cameraRenderState.pos;
            entities.submit(extracted, state.cameraRenderState, extracted.x - camera.x, extracted.y - camera.y, extracted.z - camera.z, new PoseStack(), main);
        } catch (Throwable e) {
            LOGGER.error("Frame7: drawing a player the normal way failed", e);
        }
    }

    private static FeatureRenderDispatcher dispatcher(Minecraft client) {
        if (dispatcher == null) {
            buffer = new StagedVertexBuffer(() -> "Frame7 keyframes", 1 << 20);
            dispatcher = new FeatureRenderDispatcher(
                client.gameRenderer.renderBuffers(),
                client.getModelManager(),
                client.getAtlasManager(),
                client.font,
                client.gameRenderer.gameRenderState()
            );
            dispatcher.stagedVertexBuffer = buffer;
        }

        return dispatcher;
    }

    public static void drawSolid(RenderPass renderPass) {
        draw(renderPass, Kind.SOLID);
    }

    public static void drawTranslucent(RenderPass renderPass) {
        if (!on || keys == null) {
            return;
        }

        IntSortedSet orders = new IntAVLTreeSet();
        for (Kind kind : TRANSLUCENT) {
            orders.addAll(STORES.get(kind).keySet());
        }

        for (int order : orders) {
            for (Kind kind : TRANSLUCENT) {
                if (kind != Kind.BLOCKS_AND_ITEMS) {
                    draw(renderPass, kind, order);
                }
            }
        }

        for (int order : orders) {
            draw(renderPass, Kind.BLOCKS_AND_ITEMS, order);
        }
    }

    public static void drawAfterTerrain(RenderPass renderPass) {
        draw(renderPass, Kind.AFTER_TERRAIN);
    }

    public static void drawSeeThrough(RenderPass renderPass) {
        draw(renderPass, Kind.SEE_THROUGH);
    }

    public static boolean hasSeeThrough() {
        return on && keys != null && anySeeThrough;
    }

    private static void draw(RenderPass renderPass, Kind kind) {
        if (!on || keys == null) {
            return;
        }

        for (int order : STORES.get(kind).keySet()) {
            draw(renderPass, kind, order);
        }
    }

    private static void draw(RenderPass renderPass, Kind kind, int order) {
        GpuBufferSlice slice = keys;
        Map<StoreKey, KeyStore> stores = STORES.get(kind).get(order);
        if (!on || slice == null || stores == null) {
            return;
        }

        try {
            for (KeyStore store : stores.values()) {
                if (store.lastPass == pass && !store.isEmpty()) {
                    store.draw(renderPass, slice);
                }
            }
        } catch (Throwable e) {
            fail(e);
        }
    }

    private static void releaseAll() {
        for (Keyed keyed : PLAYERS.values()) {
            keyed.entries.clear();
            Arrays.fill(keyed.slots, -1L);
        }

        PLAYERS.clear();
        ACTIVE_STORES.clear();
        BACK_TO_FRONT.clear();
        VISIBILITY.clear();
        keys = null;
        for (Int2ObjectAVLTreeMap<Map<StoreKey, KeyStore>> byOrder : STORES.values()) {
            for (Map<StoreKey, KeyStore> stores : byOrder.values()) {
                for (KeyStore store : stores.values()) {
                    store.clear();
                }
            }
        }
    }

    public static void clear() {
        releaseAll();
        for (var stores : STORES.get(Kind.SOLID).values()) {
            stores.values().removeIf(store -> {
                if (store.mesh == null) return false;
                store.close();
                storeCount--;
                return true;
            });
        }
        KeyItems.clear();
        anchor = null;
    }

    static void fail(Throwable e) {
        if (!failed) {
            failed = true;
            LOGGER.error("Frame7: keyframes for far players failed and are off until restart", e);
        }
    }
}
