package q.frame7;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.logging.LogUtils;
import com.mojang.renderpearl.api.commands.RenderPass;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.longs.LongSets;
import it.unimi.dsi.fastutil.objects.Reference2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ReferenceLinkedOpenHashSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.SkullBlockRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.blockentity.state.SkullBlockRenderState;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.GlowItemFrame;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.AbstractSkullBlock;
import net.minecraft.world.level.block.SkullBlock;
import net.minecraft.world.level.block.entity.BannerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.block.entity.ShelfBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.level.block.entity.SkullBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

public final class Retained {
    public static boolean enabled = true;
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int REST = 10;
    private static final int LONG_REST = 100;
    private static final int CALM = 200;
    private static final int MAX_RESTLESS = 5;
    private static final double SHARE = 0.1;
    private static final double URGENT_SHARE = 0.2;
    private static final long MIN_BUDGET = 100_000L;
    private static final long MAX_BUDGET = 2_000_000L;
    private static final double SMOOTH_BANNER_DISTANCE = 10.0;
    private static final double FORGET_DISTANCE = 96.0;
    private static final int MAX_MEMBERS = 8192;
    private static final EquipmentSlot[] SLOTS = {
        EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD
    };
    private static final BlockEntity[] NOTHING = new BlockEntity[0];

    private static final int BANNERS = 0;
    private static final int SIGNS = 1;
    private static final int ITEMS = 2;
    private static final int STANDS = 3;
    private static final int OTHERS = 4;
    private static final int DISPLAYS = 5;

    private static volatile Layer[] layers = new Layer[0];
    @Nullable
    private static ClientLevel level;
    private static boolean active;
    private static final Retry RETRY = new Retry();
    private static boolean wasScoping;
    private static final Map<BlockEntity[], OutOfReach> REMAINING = new Reference2ObjectOpenHashMap<>();
    private static Vec3 cameraPosition = Vec3.ZERO;
    private static long lastFrameAt;
    private static double averageFrameNanos = 5_000_000.0;
    private static long longestWorkNanos;

    private Retained() {
    }

    public static void changed(Object thing) {
        Retainable tracked = (Retainable) thing;
        long now = RenderCache.tick;
        long until = tracked.frame7$restUntil();
        int restless = tracked.frame7$restless();
        if (now >= until) {
            restless = until > 0L && now - until < CALM ? Math.min(restless + 1, MAX_RESTLESS) : 0;
            tracked.frame7$restless((byte) restless);
        }

        tracked.frame7$restUntil(Math.max(until, now + ((long) REST << restless)));
        if (tracked.frame7$state() != Retainable.NONE) {
            layerOf(thing).leave(tracked);
        }
    }

    public static void lightChanged(SectionPos section) {
        for (Layer layer : layers) {
            if (layer.sections.contains(section.asLong())) {
                layer.stale = true;
            }
        }
    }

    public static void clear() {
        active = false;
        for (Layer layer : layers) {
            layer.clear();
        }

        HeadAtlas.clear();
        Instanced.clear();
        MapAtlas.clear();
        REMAINING.clear();
    }

    private static Layer layerOf(Object thing) {
        return layers[switch (thing) {
            case BannerBlockEntity ignored -> BANNERS;
            case SignBlockEntity ignored -> SIGNS;
            case ShelfBlockEntity ignored -> ITEMS;
            case ItemFrame ignored -> ITEMS;
            case ArmorStand ignored -> STANDS;
            case SkullBlockEntity ignored -> STANDS;
            case Display ignored -> DISPLAYS;
            default -> OTHERS;
        }];
    }

    public static boolean isDrawn(Object thing) {
        return active && ((Retainable) thing).frame7$state() == Retainable.DRAWN;
    }

    public static void beginFrame(Minecraft client, Camera camera, LevelRenderState state) {
        try {
            chooseMembers(client, camera, state);
        } catch (Throwable e) {
            fail(e);
        }
    }

    private static void chooseMembers(Minecraft client, Camera camera, LevelRenderState state) {
        if (level != client.level) {
            clear();
            level = client.level;
        }

        double drift = maxDrift(client, state.cameraRenderState.fogData);
        if (drift <= 0.0) {
            if (active) {
                clear();
            }

            return;
        }

        if (layers.length == 0) {
            layers = new Layer[]{
                new Layer(client, "banners", true), new Layer(client, "signs", false), new Layer(client, "items", false),
                new Layer(client, "stands", false), new Layer(client, "others", false), new Layer(client, "displays", false)
            };
        }

        active = true;
        cameraPosition = camera.position();
        MapAtlas.update();
        boolean scoping = client.player != null && client.player.isScoping();
        if (scoping != wasScoping) {
            wasScoping = scoping;
            layers[SIGNS].stale = true;
        }

        boolean replaced = false;
        for (Layer layer : layers) {
            layer.checkEntities(client);
            replaced |= layer.plan(camera, drift);
        }

        if (replaced) {
            REMAINING.clear();
        }
    }

    private static double maxDrift(Minecraft client, FogData fog) {
        try {
            if (!RenderCache.enabled
                || !enabled
                || RETRY.isOff()
                || level == null
                || client.gameRenderer.useImprovedTransparency()
                || fog.environmentalEnd < 64.0F
                || Compat.shaderPackInUse()) {
                return 0.0;
            }
        } catch (Throwable e) {
            fail(e);
            return 0.0;
        }

        return Mth.clamp(fog.environmentalEnd / 128.0, 0.5, 8.0);
    }

    public static void offer(BlockEntity block) {
        Retainable tracked = (Retainable) block;
        if (!active || tracked.frame7$state() != Retainable.NONE || tracked.frame7$restUntil() > RenderCache.tick || block.getLevel() != level) {
            return;
        }

        long rest = restFor(block);
        if (rest > 0L) {
            tracked.frame7$restUntil(rest == Long.MAX_VALUE ? rest : RenderCache.tick + rest);
            return;
        }

        Layer layer = layerOf(block);
        if (layer.size() < MAX_MEMBERS) {
            layer.blocks.add(block);
            layer.joined(tracked);
        }
    }

    public static void offer(Entity entity) {
        Retainable tracked = (Retainable) entity;
        if (!active || tracked.frame7$state() != Retainable.NONE || tracked.frame7$restUntil() > RenderCache.tick || entity.level() != level) {
            return;
        }

        Class<?> type = entity.getClass();
        if (type != ArmorStand.class && type != ItemFrame.class && type != GlowItemFrame.class && type != Display.BlockDisplay.class) {
            tracked.frame7$restUntil(Long.MAX_VALUE);
        } else if (hasMovingItem(entity)) {
            tracked.frame7$restUntil(RenderCache.tick + LONG_REST);
        } else if (!isStill(Minecraft.getInstance(), entity)) {
            tracked.frame7$restUntil(RenderCache.tick + REST);
        } else if (entity instanceof Display.BlockDisplay display && isSeeThrough(display)) {
            tracked.frame7$restUntil(RenderCache.tick + LONG_REST);
        } else {
            Layer layer = layerOf(entity);
            if (layer.size() < MAX_MEMBERS) {
                layer.entities.put(entity, new Snapshot(entity));
                layer.joined(tracked);
            }
        }
    }

    private static long restFor(BlockEntity block) {
        return switch (block) {
            case SignBlockEntity sign -> hasScrambledText(sign) ? LONG_REST : 0L;
            case ShelfBlockEntity shelf -> shelf.getItems().stream().anyMatch(Retained::isMoving) ? LONG_REST : 0L;
            case ShulkerBoxBlockEntity box -> box.getAnimationStatus() == ShulkerBoxBlockEntity.AnimationStatus.CLOSED ? 0L : REST;
            case SkullBlockEntity skull -> skull.getBlockState().getBlock() instanceof AbstractSkullBlock head
                && (head.getType() == SkullBlock.Types.DRAGON || head.getType() == SkullBlock.Types.PIGLIN) ? Long.MAX_VALUE : 0L;
            case BannerBlockEntity ignored -> 0L;
            case CampfireBlockEntity ignored -> 0L;
            case LecternBlockEntity ignored -> 0L;
            default -> Long.MAX_VALUE;
        };
    }

    private static boolean hasScrambledText(SignBlockEntity sign) {
        for (SignTextSlot slot : SignTextSlot.values()) {
            for (Component line : sign.getText(slot).getMessages(false)) {
                if (line.visit((style, text) -> style.isObfuscated() ? Optional.of(true) : Optional.empty(), Style.EMPTY).isPresent()) {
                    return true;
                }
            }
        }

        return false;
    }

    private static boolean isMoving(ItemStack item) {
        return item.is(Items.COMPASS) || item.is(Items.RECOVERY_COMPASS) || item.is(Items.CLOCK);
    }

    private static boolean hasMovingItem(Entity entity) {
        return entity instanceof ItemFrame frame
            ? isMoving(frame.getItem())
            : entity instanceof ArmorStand stand && (isMoving(stand.getMainHandItem()) || isMoving(stand.getOffhandItem()));
    }

    private static boolean isStill(Minecraft client, Entity entity) {
        if (entity.isRemoved()
            || entity.getX() != entity.xOld
            || entity.getY() != entity.yOld
            || entity.getZ() != entity.zOld
            || entity.getYRot() != entity.yRotO
            || entity.getXRot() != entity.xRotO
            || entity.isPassenger() && !(entity instanceof Display && entity.getVehicle() instanceof Display)
            || entity.displayFireAnimation()
            || client.shouldEntityAppearGlowing(entity)
            || entity.isCustomNameVisible()
            || entity.isInvisible() && (client.player == null || !entity.isInvisibleTo(client.player))) {
            return false;
        }

        if (entity instanceof ArmorStand stand) {
            return stand.yBodyRot == stand.yBodyRotO
                && stand.yHeadRot == stand.yHeadRotO
                && stand.hurtTime == 0
                && stand.deathTime == 0
                && stand.level().getGameTime() - stand.lastHit >= 5L;
        }

        if (entity instanceof Display display) {
            return isStill(display);
        }

        return entity != client.crosshairPickEntity || ((ItemFrame) entity).getItem().getCustomName() == null;
    }

    private static boolean isStill(Display display) {
        Display.RenderState state = display.renderState();
        return state != null
            && !Editors.holds(display)
            && !display.updateRenderState
            && !display.updateStartTick
            && !display.updateInterpolationDuration
            && (display.interpolationDuration <= 0 || display.tickCount - display.interpolationStartClientTick >= display.interpolationDuration)
            && state.billboardConstraints() == Display.BillboardConstraints.FIXED
            && state.shadowRadius().get(1.0F) <= 0.0F;
    }

    private static boolean isSeeThrough(Display.BlockDisplay display) {
        Display.BlockDisplay.BlockRenderState state = display.blockRenderState();
        return state != null
            && Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(state.blockState()).hasMaterialFlag(BakedQuad.FLAG_TRANSLUCENT);
    }

    public static BlockEntity @Nullable [] remaining(BlockEntity @Nullable [] blocks) {
        if (!active || blocks == null) {
            return blocks;
        }

        OutOfReach cached = REMAINING.get(blocks);
        if (cached == null) {
            cached = new OutOfReach(Minecraft.getInstance().getBlockEntityRenderDispatcher(), withoutDrawn(blocks));
            REMAINING.put(blocks, cached);
        }

        return cached.from(cameraPosition);
    }

    private static BlockEntity[] withoutDrawn(BlockEntity[] blocks) {
        List<BlockEntity> left = new ArrayList<>(blocks.length);
        for (BlockEntity block : blocks) {
            if (((Retainable) block).frame7$state() != Retainable.DRAWN) {
                left.add(block);
            }
        }

        return left.size() == blocks.length ? blocks : left.toArray(NOTHING);
    }

    public static void prepare(Minecraft client, LevelRenderState state) {
        try {
            for (Layer layer : layers) {
                layer.refresh(state.cameraRenderState.pos);
            }

            if (active) {
                work(client, state);
            }
        } catch (Throwable e) {
            fail(e);
        }
    }

    private static void work(Minecraft client, LevelRenderState state) throws ReflectiveOperationException {
        long start = System.nanoTime();
        averageFrameNanos += (Mth.clamp(start - lastFrameAt, 200_000L, 50_000_000L) - averageFrameNanos) * 0.05;
        lastFrameAt = start;
        boolean busy = false;
        boolean urgent = false;
        for (Layer layer : layers) {
            busy |= layer.isBuilding();
            urgent |= layer.isBuilding() && layer.urgentBuild;
        }

        if (!busy) {
            return;
        }

        long deadline = start + (long) Mth.clamp(averageFrameNanos * (urgent ? URGENT_SHARE : SHARE), (double) MIN_BUDGET, (double) MAX_BUDGET);
        Compat.withoutViewCulling(() -> {
            for (boolean pass : new boolean[]{true, false}) {
                for (Layer layer : layers) {
                    if (layer.isBuilding() && layer.urgentBuild == pass && !layer.work(client, state, deadline)) {
                        return;
                    }
                }
            }
        });
        longestWorkNanos = Math.max(longestWorkNanos, System.nanoTime() - start);
    }

    public static void drawSolid(RenderPass pass) {
        if (active) {
            for (Layer layer : layers) {
                layer.front.drawSolid(pass);
            }
        }
    }

    public static void drawTranslucent(RenderPass pass) {
        if (active) {
            for (Layer layer : layers) {
                layer.front.drawTranslucent(pass);
            }
        }
    }

    public static void drawAfterTerrain(RenderPass pass) {
        if (active) {
            for (Layer layer : layers) {
                layer.front.drawAfterTerrain(pass);
            }
        }
    }

    private static void fail(Throwable e) {
        if (!RETRY.isOff()) {
            LOGGER.error("Frame7: the retained frame {}", RETRY.failed(), e);
        }

        clear();
    }

    public static String describe() {
        StringBuilder text = new StringBuilder("active=%s broken=%s longest=%.2fms".formatted(active, RETRY.isOff(), longestWorkNanos / 1.0e6));
        longestWorkNanos = 0L;
        for (Layer layer : layers) {
            text.append(" %s=%d/%d(%d builds, %.1fms over %d frames)".formatted(
                layer.name, layer.drawn.size(), layer.size(), layer.builds, layer.buildNanos / 1.0e6, layer.buildFrames
            ));
        }

        return text.toString();
    }

    private static final class Layer {
        private enum Stage {
            IDLE,
            SUBMITTING,
            PREPARING,
            READY
        }

        private final String name;
        private final boolean waving;
        private RetainedFrame front;
        private RetainedFrame back;
        private final ReferenceLinkedOpenHashSet<BlockEntity> blocks = new ReferenceLinkedOpenHashSet<>();
        private final Reference2ObjectLinkedOpenHashMap<Entity, Snapshot> entities = new Reference2ObjectLinkedOpenHashMap<>();
        private List<Retainable> drawn = new ArrayList<>();
        private List<Retainable> building = new ArrayList<>();
        private volatile LongSet sections = LongSets.EMPTY_SET;
        private Stage stage = Stage.IDLE;
        private Object[] order = new Object[0];
        private int cursor;
        @Nullable
        private Camera camera;
        @Nullable
        private Vec3 anchor;
        private long builtAt;
        private long readyAt;
        private long joinedAt;
        private long checkedAt = -1L;
        private boolean urgent;
        private boolean urgentBuild;
        private boolean wanted;
        private volatile boolean stale;
        private boolean dropped;
        private int retries;
        private int builds;
        private long buildNanos;
        private int buildFrames;
        private long workedNanos;
        private int workedFrames;

        private Layer(Minecraft client, String name, boolean waving) {
            this.name = name;
            this.waving = waving;
            this.front = new RetainedFrame(client, "Frame7 " + name + " 1");
            this.back = new RetainedFrame(client, "Frame7 " + name + " 2");
        }

        private int size() {
            return this.blocks.size() + this.entities.size();
        }

        private boolean isMember(Object thing) {
            return thing instanceof BlockEntity block ? this.blocks.contains(block) : this.entities.containsKey(thing);
        }

        private void joined(Retainable thing) {
            thing.frame7$state(Retainable.WAITING);
            this.wanted = true;
            this.joinedAt = RenderCache.tick;
        }

        private void leave(Retainable thing) {
            boolean was = thing instanceof BlockEntity block ? this.blocks.remove(block) : this.entities.remove(thing) != null;
            if (thing.frame7$state() == Retainable.WAITING) {
                thing.frame7$state(Retainable.NONE);
            } else if (was && this.stage == Stage.IDLE) {
                this.urgent = true;
            }
        }

        private void clear() {
            this.blocks.forEach(block -> ((Retainable) block).frame7$state(Retainable.NONE));
            this.entities.keySet().forEach(entity -> ((Retainable) entity).frame7$state(Retainable.NONE));
            this.drawn.forEach(thing -> thing.frame7$state(Retainable.NONE));
            this.blocks.clear();
            this.entities.clear();
            this.drawn.clear();
            this.building.clear();
            this.sections = LongSets.EMPTY_SET;
            this.order = new Object[0];
            this.stage = Stage.IDLE;
            this.anchor = null;
            this.urgent = false;
            this.wanted = false;
            this.stale = false;
            this.dropped = true;
        }

        private void checkEntities(Minecraft client) {
            if (this.checkedAt == RenderCache.tick) {
                return;
            }

            this.checkedAt = RenderCache.tick;
            List<Entity> moved = null;
            for (Map.Entry<Entity, Snapshot> entry : this.entities.entrySet()) {
                Entity entity = entry.getKey();
                if (!isStill(client, entity) || !entry.getValue().matches(entity)) {
                    if (moved == null) {
                        moved = new ArrayList<>();
                    }

                    moved.add(entity);
                }
            }

            if (moved != null) {
                moved.forEach(Retained::changed);
            }
        }

        private boolean plan(Camera newCamera, double maxDrift) {
            this.camera = newCamera;
            boolean replaced = this.stage == Stage.READY && this.takeOver();
            if (this.stage == Stage.IDLE && this.isDue(newCamera.position(), maxDrift)) {
                this.start(newCamera.position());
            }

            return replaced;
        }

        private boolean isDue(Vec3 position, double maxDrift) {
            if (this.urgent) {
                return true;
            }

            double limit = maxDrift * 0.75;
            if (this.size() > 0 && (this.anchor == null || this.anchor.distanceToSqr(position) > limit * limit)) {
                return true;
            }

            long tick = RenderCache.tick;
            int interval = this.waving ? 2 : tick - this.joinedAt < 200L ? 20 : 60;
            return tick >= this.readyAt && (this.wanted || this.stale || this.size() > 0 && tick - this.builtAt >= interval);
        }

        private void start(Vec3 position) {
            this.order = new Object[this.size()];
            int i = 0;
            for (BlockEntity block : this.blocks) {
                this.order[i++] = block;
            }

            for (Entity entity : this.entities.keySet()) {
                this.order[i++] = entity;
            }

            this.cursor = -1;
            this.anchor = position;
            this.builtAt = RenderCache.tick;
            this.urgentBuild = this.urgent;
            this.urgent = false;
            this.wanted = false;
            this.stale = false;
            this.workedNanos = 0L;
            this.workedFrames = 0;
            this.stage = Stage.SUBMITTING;
        }

        private boolean takeOver() {
            this.stage = Stage.IDLE;
            boolean outdated = false;
            boolean wouldGoBack = false;
            for (Retainable thing : this.building) {
                if (!this.isMember(thing)) {
                    outdated = true;
                    wouldGoBack |= thing.frame7$state() != Retainable.DRAWN;
                }
            }

            if (wouldGoBack && this.retries < 3) {
                this.retries++;
                this.building.clear();
                this.urgent = true;
                return false;
            }

            this.retries = 0;
            this.urgent |= outdated;
            for (Retainable thing : this.drawn) {
                thing.frame7$state(this.isMember(thing) ? Retainable.WAITING : Retainable.NONE);
            }

            for (Retainable thing : this.building) {
                thing.frame7$state(Retainable.DRAWN);
            }

            List<Retainable> things = this.drawn;
            this.drawn = this.building;
            this.building = things;
            things.clear();
            RetainedFrame frame = this.front;
            this.front = this.back;
            this.back = frame;
            if (!this.waving) {
                this.collectSections();
            }

            this.builds++;
            this.buildNanos = this.workedNanos;
            this.buildFrames = this.workedFrames;
            this.readyAt = this.builtAt + Mth.clamp((long) Math.ceil(this.workedNanos / 1.0e6 * 0.4), 1L, 20L);
            return true;
        }

        private void collectSections() {
            LongOpenHashSet set = new LongOpenHashSet();
            for (Retainable thing : this.drawn) {
                if (thing instanceof BlockEntity block) {
                    set.add(SectionPos.asLong(block.getBlockPos()));
                } else if (thing instanceof Entity entity) {
                    set.add(SectionPos.asLong(entity.blockPosition()));
                    set.add(SectionPos.asLong(BlockPos.containing(entity.getEyePosition())));
                }
            }

            this.sections = set;
        }

        private void refresh(Vec3 position) {
            if (this.dropped) {
                this.dropped = false;
                this.front.release();
                this.back.release();
            }

            this.front.refresh(position);
        }

        private boolean isBuilding() {
            return this.stage == Stage.SUBMITTING || this.stage == Stage.PREPARING;
        }

        private boolean work(Minecraft client, LevelRenderState state, long deadline) {
            long start = System.nanoTime();
            long now = start;
            while (this.isBuilding() && now < deadline) {
                if (this.stage == Stage.PREPARING) {
                    if (this.back.step()) {
                        this.stage = Stage.READY;
                    }
                } else if (this.cursor < 0) {
                    this.back.begin(this.anchor);
                    this.building.clear();
                    this.cursor = 0;
                } else if (this.cursor < this.order.length) {
                    this.submit(client, state, this.order[this.cursor++]);
                } else {
                    this.order = new Object[0];
                    this.back.seal();
                    this.stage = Stage.PREPARING;
                }

                now = System.nanoTime();
            }

            this.workedNanos += now - start;
            this.workedFrames++;
            return !this.isBuilding();
        }

        private void submit(Minecraft client, LevelRenderState state, Object thing) {
            if (!this.isMember(thing)) {
                return;
            }

            Retainable tracked = (Retainable) thing;
            boolean forget;
            if (thing instanceof BlockEntity block) {
                BlockEntityRenderDispatcher dispatcher = client.getBlockEntityRenderDispatcher();
                double distance = Vec3.atCenterOf(block.getBlockPos()).distanceToSqr(this.anchor);
                boolean gone = block.isRemoved() || block.getLevel() != level;
                if (!gone && this.isInReach(dispatcher, block, distance)) {
                    submitBlock(client, dispatcher, block, this.anchor, state, this.back.storage());
                    this.building.add(tracked);
                    return;
                }

                forget = gone || distance > FORGET_DISTANCE * FORGET_DISTANCE;
                if (forget) {
                    this.blocks.remove(block);
                }
            } else {
                Entity entity = (Entity) thing;
                if (entity.shouldRender(this.anchor.x, this.anchor.y, this.anchor.z)) {
                    EntityRenderDispatcher dispatcher = client.getEntityRenderDispatcher();
                    EntityRenderState entityState = dispatcher.extractEntity(entity, 1.0F);
                    MapAtlas.open(true);
                    try {
                        dispatcher.submit(
                            entityState, state.cameraRenderState, entityState.x - this.anchor.x, entityState.y - this.anchor.y, entityState.z - this.anchor.z,
                            new PoseStack(), this.back.storage()
                        );
                    } finally {
                        MapAtlas.open(false);
                    }

                    this.building.add(tracked);
                    return;
                }

                forget = entity.distanceToSqr(this.anchor) > FORGET_DISTANCE * FORGET_DISTANCE;
                if (forget) {
                    this.entities.remove(entity);
                }
            }

            if (forget && tracked.frame7$state() == Retainable.WAITING) {
                tracked.frame7$state(Retainable.NONE);
            }
        }

        private <E extends BlockEntity> boolean isInReach(BlockEntityRenderDispatcher dispatcher, E block, double distance) {
            BlockEntityRenderer<E, BlockEntityRenderState> renderer = dispatcher.getRenderer(block);
            if (renderer == null || !block.getType().isValid(block.getBlockState()) || !renderer.shouldRender(block, this.anchor)) {
                return false;
            }

            return !this.waving
                || distance > SMOOTH_BANNER_DISTANCE * SMOOTH_BANNER_DISTANCE
                    && this.camera.getCullFrustum().isVisible(new AABB(block.getBlockPos()).inflate(4.0));
        }

        private static <E extends BlockEntity> void submitBlock(
            Minecraft client, BlockEntityRenderDispatcher dispatcher, E block, Vec3 origin, LevelRenderState level, SubmitNodeStorage storage
        ) {
            BlockEntityRenderer<E, BlockEntityRenderState> renderer = dispatcher.getRenderer(block);
            BlockEntityRenderState state = renderer.createRenderState();
            renderer.extractRenderState(block, state, level.worldPartialTicks, level.cameraRenderState.pos, null);
            BlockPos position = block.getBlockPos();
            PoseStack pose = new PoseStack();
            pose.translate(position.getX() - origin.x, position.getY() - origin.y, position.getZ() - origin.z);
            if (block instanceof SkullBlockEntity head
                && (Object) renderer instanceof SkullBlockRenderer skulls
                && state instanceof SkullBlockRenderState skull
                && HeadAtlas.submit(client, skulls, head, skull, pose, storage)) {
                return;
            }

            dispatcher.submit(state, pose, storage, level.cameraRenderState);
        }
    }

    private static final class Snapshot {
        private final double x;
        private final double y;
        private final double z;
        private final float yRot;
        private final float xRot;
        private final ItemStack @Nullable [] equipment;

        private Snapshot(Entity entity) {
            this.x = entity.getX();
            this.y = entity.getY();
            this.z = entity.getZ();
            this.yRot = entity.getYRot();
            this.xRot = entity.getXRot();
            if (entity instanceof ArmorStand stand) {
                this.equipment = new ItemStack[SLOTS.length];
                for (int i = 0; i < SLOTS.length; i++) {
                    this.equipment[i] = stand.getItemBySlot(SLOTS[i]);
                }
            } else {
                this.equipment = null;
            }
        }

        private boolean matches(Entity entity) {
            if (this.x != entity.getX()
                || this.y != entity.getY()
                || this.z != entity.getZ()
                || this.yRot != entity.getYRot()
                || this.xRot != entity.getXRot()) {
                return false;
            }

            if (this.equipment != null && entity instanceof ArmorStand stand) {
                for (int i = 0; i < SLOTS.length; i++) {
                    if (this.equipment[i] != stand.getItemBySlot(SLOTS[i])) {
                        return false;
                    }
                }
            }

            return true;
        }
    }
}
