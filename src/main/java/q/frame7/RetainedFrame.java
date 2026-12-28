package q.frame7;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.pipeline.IndexType;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.FeatureFrameContext;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.feature.FeatureRenderer;
import net.minecraft.client.renderer.feature.RenderTypeFeatureRenderer;
import net.minecraft.client.renderer.feature.submit.SubmitNode;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

public final class RetainedFrame {
    private static final int SUBMITS_PER_STEP = 4;
    private static final int BYTES_PER_STEP = 1 << 17;

    @Nullable
    private static Vector3f offset;
    private static boolean building;

    private enum Stage {
        EMPTY, COLLECTING, SORTING, GEOMETRY, LAYOUT, COPYING, ORDERING, UPLOADING, READY
    }

    private final Minecraft client;
    private final StagedVertexBuffer buffer;
    private final FeatureRenderDispatcher dispatcher;
    private final Vector3f drift = new Vector3f();
    private final List<FeatureRenderDispatcher.PreparedGroup<?>> groups = new ArrayList<>();
    private SubmitNodeStorage storage = new SubmitNodeStorage();
    private Vec3 anchor = Vec3.ZERO;
    private Stage stage = Stage.EMPTY;
    private FeatureRenderDispatcher.@Nullable PreparedFrame frame;
    @Nullable
    private FeatureFrameContext context;
    private GpuBufferSlice.@Nullable MappedView staging;
    @Nullable
    private GpuBuffer stagingBuffer;
    private int vertexBytes;
    private int indexBytes;
    private int index;
    private int subIndex;
    private int written;
    private int sliceDone;

    RetainedFrame(Minecraft client, String label) {
        this.client = client;
        this.buffer = new StagedVertexBuffer(() -> label, 1 << 20);
        this.dispatcher = new FeatureRenderDispatcher(
            client.gameRenderer.renderBuffers(),
            client.getModelManager(),
            client.getAtlasManager(),
            client.font,
            client.gameRenderer.gameRenderState()
        );
        this.dispatcher.stagedVertexBuffer = this.buffer;
    }

    @Nullable
    public static Vector3f offset() {
        return offset;
    }

    public static boolean isBuilding() {
        return building;
    }

    void begin(Vec3 newAnchor) {
        this.release();
        this.anchor = newAnchor;
        this.stage = Stage.COLLECTING;
    }

    SubmitNodeStorage storage() {
        return this.storage;
    }

    void seal() {
        this.stage = Stage.SORTING;
    }

    boolean step() {
        building = true;
        try {
            switch (this.stage) {
                case SORTING -> this.sort();
                case GEOMETRY -> this.buildGeometry();
                case LAYOUT -> this.layOut();
                case COPYING -> this.copy();
                case ORDERING -> this.order();
                case UPLOADING -> this.upload();
                default -> {
                }
            }
        } finally {
            building = false;
        }

        return this.stage == Stage.READY;
    }

    private void next(Stage next) {
        this.stage = next;
        this.index = 0;
        this.subIndex = 0;
        this.written = 0;
        this.sliceDone = 0;
    }

    private void sort() {
        this.context = new FeatureFrameContext(
            this.client.gameRenderer.gameRenderState().optionsRenderState,
            this.client.font,
            this.client.getModelManager().getBlockStateModelSet(),
            this.client.getBlockColors(),
            this.client.getTextureManager(),
            this.client.getAtlasManager(),
            this.client.gameRenderer.lightmap(),
            this.buffer
        );
        FeatureRenderDispatcher.PreparedFrame prepared = this.dispatcher.preparedFrame.begin(this.context, this.storage);
        this.frame = prepared;
        this.storage.drainPhases(phase -> phase.sortInto(new FeatureRenderDispatcher.PhaseSubmitGrouper(prepared, phase)));
        for (FeatureRenderer<?> renderer : this.dispatcher.featureRenderers.values()) {
            renderer.beginPrepare(this.context);
        }

        this.groups.clear();
        for (List<FeatureRenderDispatcher.PreparedGroup<?>> list : prepared.groupsByFeature.values()) {
            this.groups.addAll(list);
        }

        this.next(Stage.GEOMETRY);
    }

    private void buildGeometry() {
        if (this.index == this.groups.size()) {
            for (FeatureRenderer<?> renderer : this.dispatcher.featureRenderers.values()) {
                renderer.finishPrepare(this.context);
            }

            this.buffer.finishLastVertexBuilder();
            this.groups.clear();
            this.next(Stage.LAYOUT);
            return;
        }

        FeatureRenderDispatcher.PreparedGroup<?> group = this.groups.get(this.index);
        FeatureRenderer<?> renderer = this.dispatcher.featureRenderers.getOrThrow(group.featureType);
        if (!(renderer instanceof RenderTypeFeatureRenderer<?> typed)) {
            group.prepare(this.context, this.dispatcher.featureRenderers, this.frame.allSubmits);
            this.index++;
            return;
        }

        if (typed.currentGroup == null) {
            typed.currentGroup = new RenderTypeFeatureRenderer.Group(this.buffer, !group.strictlyOrdered);
            this.subIndex = group.fromInclusive;
        }

        int end = Math.min(this.subIndex + SUBMITS_PER_STEP, group.toInclusive + 1);
        this.buildPart(typed, this.subIndex, end);
        this.subIndex = end;
        if (end > group.toInclusive) {
            typed.groups.add(typed.currentGroup);
            typed.currentGroup = null;
            this.index++;
        }
    }

    @SuppressWarnings("unchecked")
    private <S extends SubmitNode> void buildPart(RenderTypeFeatureRenderer<S> renderer, int from, int to) {
        renderer.buildGroup(this.context, (List<S>) this.frame.allSubmits.subList(from, to));
    }

    private void layOut() {
        int vertices = 0;
        int indices = 0;
        for (StagedVertexBuffer.Draw draw : this.buffer.draws) {
            if (!draw.isEmpty()) {
                draw.vertexOffset = Mth.roundToward(vertices, draw.format.getVertexSize());
                vertices = draw.vertexOffset + draw.vertexBufferSize;
                if (draw.quadSorting != null) {
                    IndexType type = draw.indexType();
                    draw.indexOffset = Mth.roundToward(indices, type.bytes);
                    indices = draw.indexOffset + draw.indexCount * type.bytes;
                } else {
                    RenderSystem.getSequentialBuffer(draw.primitiveTopology).getBuffer(draw.indexCount);
                }
            }
        }

        this.vertexBytes = vertices;
        this.indexBytes = indices;
        if (vertices == 0) {
            this.next(Stage.READY);
            return;
        }

        this.buffer.stagingGpuBufferPool.tryRecycleBuffers();
        this.buffer.vertexBufferPool.tryRecycleBuffers();
        this.buffer.indexBufferPool.tryRecycleBuffers();
        GpuDevice device = RenderSystem.getDevice();
        this.buffer.currentVertexBuffer = this.buffer.vertexBufferPool.acquire(device, vertices);
        this.buffer.currentIndexBuffer = indices > 0 ? this.buffer.indexBufferPool.acquire(device, indices) : null;
        this.stagingBuffer = this.buffer.stagingGpuBufferPool.acquire(device, vertices + indices);
        this.staging = this.stagingBuffer.slice(0L, vertices + indices).map(false, true);
        this.next(Stage.COPYING);
    }

    private void copy() {
        int left = BYTES_PER_STEP;
        while (left > 0) {
            if (this.index == this.buffer.draws.size()) {
                this.next(Stage.ORDERING);
                return;
            }

            StagedVertexBuffer.Draw draw = this.buffer.draws.get(this.index);
            if (this.subIndex == draw.vertexBufferSlices.size()) {
                this.index++;
                this.subIndex = 0;
                this.written = 0;
                continue;
            }

            ByteBuffer source = draw.vertexBufferSlices.get(this.subIndex).byteBuffer();
            int length = Math.min(left, source.remaining() - this.sliceDone);
            this.staging.data().put(draw.vertexOffset + this.written, source, source.position() + this.sliceDone, length);
            this.written += length;
            this.sliceDone += length;
            left -= length;
            if (this.sliceDone == source.remaining()) {
                this.sliceDone = 0;
                this.subIndex++;
            }
        }
    }

    private void order() {
        while (this.index < this.buffer.draws.size()) {
            StagedVertexBuffer.Draw draw = this.buffer.draws.get(this.index++);
            if (draw.isEmpty()) {
                continue;
            }

            boolean sorted = draw.quadSorting != null && this.buffer.currentIndexBuffer != null;
            if (sorted) {
                MeshData.SortState state = new MeshData.SortState(StagedVertexBuffer.decodeSortingPoints(draw), draw.indexType());
                state.writeSortedIndexBuffer(this.staging.data().position(this.vertexBytes + draw.indexOffset), draw.quadSorting);
            }

            draw.freeVertexData();
            if (sorted) {
                return;
            }
        }

        this.next(Stage.UPLOADING);
    }

    private void upload() {
        this.staging.close();
        this.staging = null;
        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        encoder.copyToBuffer(this.stagingBuffer.slice(0L, this.vertexBytes), this.buffer.currentVertexBuffer.slice(0L, this.vertexBytes));
        if (this.buffer.currentIndexBuffer != null) {
            encoder.copyToBuffer(this.stagingBuffer.slice(this.vertexBytes, this.indexBytes), this.buffer.currentIndexBuffer.slice(0L, this.indexBytes));
        }

        this.stagingBuffer = null;
        this.next(Stage.READY);
    }

    void release() {
        if (this.stage == Stage.EMPTY) {
            return;
        }

        if (this.staging != null) {
            this.staging.close();
            this.staging = null;
        }

        if (this.frame != null) {
            this.buffer.finishLastVertexBuilder();
            this.buffer.draws.forEach(StagedVertexBuffer.Draw::freeVertexData);
            for (FeatureRenderer<?> renderer : this.dispatcher.featureRenderers.values()) {
                if (renderer instanceof RenderTypeFeatureRenderer<?> typed) {
                    typed.currentGroup = null;
                }
            }

            this.frame.close();
            this.frame = null;
        } else {
            this.storage = new SubmitNodeStorage();
        }

        this.buffer.endFrame();
        this.stagingBuffer = null;
        this.context = null;
        this.groups.clear();
        this.next(Stage.EMPTY);
    }

    void refresh(Vec3 camera) {
        if (this.stage != Stage.READY) {
            return;
        }

        offset = this.drift.set(this.anchor.x - camera.x, this.anchor.y - camera.y, this.anchor.z - camera.z);
        try {
            for (FeatureRenderer<?> renderer : this.dispatcher.featureRenderers.values()) {
                if (renderer instanceof Refreshable refreshable) {
                    refreshable.frame7$refresh();
                }
            }
        } finally {
            offset = null;
        }
    }

    void drawSolid(RenderPass pass) {
        if (this.stage == Stage.READY) {
            this.frame.executeSolid(pass);
        }
    }

    void drawTranslucent(RenderPass pass) {
        if (this.stage == Stage.READY) {
            this.frame.executeTranslucent(pass);
        }
    }

    void drawAfterTerrain(RenderPass pass) {
        if (this.stage == Stage.READY) {
            this.frame.executeTranslucentAfterTerrain(pass);
        }
    }

    public interface Refreshable {
        void frame7$refresh();
    }
}
