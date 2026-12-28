package q.frame7;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.ScissorState;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import java.nio.ByteBuffer;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;

final class KeyStore {
    private static final int MIN_CORNERS = 1024;

    final Keyframes.Kind kind;
    final RenderType renderType;
    final KeyShaders.Layout layout;
    KeyItems.Mesh mesh;
    private final RenderPipeline pipeline;
    private long address;
    private int capacity;
    private int top;
    private int live;
    private int[] free = new int[16];
    private int freeCount;
    private long[] dirty = new long[64];
    private int dirtyCount;
    final boolean sorted;
    long lastPass;
    boolean broken;
    private int[] order = new int[64];
    private int orderCount;
    private int[] drawnOrder = new int[0];
    @Nullable
    private GpuBuffer indexBuffer;
    private int indexBufferCount;
    private int indexCount;
    @Nullable
    private GpuBuffer gpu;
    private int gpuCapacity;
    @Nullable
    private PreparedRenderType prepared;

    KeyStore(Keyframes.Kind kind, RenderType renderType, KeyShaders.Layout layout, RenderPipeline base, boolean sorted) {
        this.kind = kind;
        this.renderType = renderType;
        this.layout = layout;
        this.pipeline = KeyShaders.derived(base, layout);
        this.sorted = sorted && !layout.instanced;
    }

    boolean isEmpty() {
        return this.live == 0;
    }

    int allocate(int corners) {
        for (int i = 0; i < this.freeCount; i++) {
            int start = this.free[i * 2];
            int length = this.free[i * 2 + 1];
            if (length >= corners) {
                if (length == corners) {
                    System.arraycopy(this.free, (i + 1) * 2, this.free, i * 2, (this.freeCount - i - 1) * 2);
                    this.freeCount--;
                } else {
                    this.free[i * 2] = start + corners;
                    this.free[i * 2 + 1] = length - corners;
                }

                this.live += corners;
                return start;
            }
        }

        int start = this.top;
        this.ensure(start + corners);
        this.top += corners;
        this.live += corners;
        return start;
    }

    void release(int first, int corners) {
        if (corners == 0) {
            return;
        }

        this.untag(first, corners);
        this.live -= corners;
        if (first + corners == this.top) {
            this.top = first;
            while (this.freeCount > 0 && this.free[(this.freeCount - 1) * 2] + this.free[(this.freeCount - 1) * 2 + 1] == this.top) {
                this.top = this.free[(this.freeCount - 1) * 2];
                this.freeCount--;
            }

            return;
        }

        int at = 0;
        while (at < this.freeCount && this.free[at * 2] < first) {
            at++;
        }

        if (this.freeCount * 2 + 2 > this.free.length) {
            this.free = java.util.Arrays.copyOf(this.free, this.free.length * 2);
        }

        System.arraycopy(this.free, at * 2, this.free, at * 2 + 2, (this.freeCount - at) * 2);
        this.free[at * 2] = first;
        this.free[at * 2 + 1] = corners;
        this.freeCount++;
        if (at + 1 < this.freeCount && first + corners == this.free[(at + 1) * 2]) {
            this.free[at * 2 + 1] += this.free[(at + 1) * 2 + 1];
            System.arraycopy(this.free, (at + 2) * 2, this.free, (at + 1) * 2, (this.freeCount - at - 2) * 2);
            this.freeCount--;
        }

        if (at > 0 && this.free[(at - 1) * 2] + this.free[(at - 1) * 2 + 1] == first) {
            this.free[(at - 1) * 2 + 1] += this.free[at * 2 + 1];
            System.arraycopy(this.free, (at + 1) * 2, this.free, at * 2, (this.freeCount - at - 1) * 2);
            this.freeCount--;
        }
    }

    void clear() {
        this.top = 0;
        this.live = 0;
        this.freeCount = 0;
        this.dirtyCount = 0;
        this.orderCount = 0;
        this.drawnOrder = new int[0];
    }

    private void untag(int first, int corners) {
        int size = this.layout.bytes;
        long at = this.address + (long) first * size + this.layout.tags;
        for (int i = 0; i < corners; i++, at += size) {
            MemoryUtil.memPutLong(at, -1L);
        }

        this.dirty(first, corners);
    }

    private void ensure(int corners) {
        if (corners <= this.capacity) {
            return;
        }

        int grown = Math.max(MIN_CORNERS, Math.max(corners, this.capacity * 2));
        this.address = MemoryUtil.nmemReallocChecked(this.address, (long) grown * this.layout.bytes);
        this.capacity = grown;
    }

    private void dirty(int first, int corners) {
        if (this.dirtyCount == this.dirty.length) {
            this.dirty = java.util.Arrays.copyOf(this.dirty, this.dirty.length * 2);
        }

        this.dirty[this.dirtyCount++] = (long) first << 32 | (first + corners);
    }

    void write(int first, int corners, long source, int slot, int tag, int ownerAndLevel, boolean fresh, @Nullable Vector3f pivot) {
        long to = this.address + (long) first * this.layout.bytes;
        if (pivot != null) {
            KeyPacking.writeFacing(this.layout, to, source, corners, slot, tag, ownerAndLevel, fresh, pivot.x, pivot.y, pivot.z);
        } else {
            KeyPacking.write(this.layout, to, source, corners, slot, tag, ownerAndLevel, fresh, Keyframes.fastPacking);
        }

        this.dirty(first, corners);
    }

    void prepare() {
        if (this.top == 0 || this.isEmpty()) {
            this.prepared = null;
            return;
        }

        this.prepared = this.renderType.prepare();
        RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS).requestIndexCount(this.mesh != null ? this.mesh.indices : this.layout.indices(this.top));
    }

    private static final int JOIN_GAP = 64;

    void upload(CommandEncoder encoder) {
        int size = this.layout.bytes;
        if (this.gpu == null || this.gpuCapacity < this.top) {
            if (this.gpu != null) {
                this.gpu.close();
            }

            this.gpuCapacity = Math.max(MIN_CORNERS, this.capacity);
            this.gpu = RenderSystem.getDevice().createBuffer(() -> "Frame7 keyframes", GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_COPY_DST, (long) this.gpuCapacity * size);
            this.dirtyCount = 0;
            this.dirty(0, this.top);
        }

        java.util.Arrays.sort(this.dirty, 0, this.dirtyCount);
        int from = -1;
        int to = -1;
        for (int i = 0; i < this.dirtyCount; i++) {
            int start = (int) (this.dirty[i] >>> 32);
            int end = Math.min((int) this.dirty[i], this.top);
            if (start >= end) {
                continue;
            }

            if (from >= 0 && start <= to + JOIN_GAP) {
                to = Math.max(to, end);
                continue;
            }

            this.copy(encoder, from, to);
            from = start;
            to = end;
        }

        this.copy(encoder, from, to);
        this.dirtyCount = 0;
    }

    private void copy(CommandEncoder encoder, int from, int to) {
        if (from < 0 || from >= to) {
            return;
        }

        int size = this.layout.bytes;
        ByteBuffer bytes = MemoryUtil.memByteBuffer(this.address + (long) from * size, (to - from) * size);
        encoder.writeToBuffer(this.gpu.slice((long) from * size, (long) (to - from) * size), bytes);
    }

    void beginOrder() {
        this.orderCount = 0;
    }

    void addOrdered(int first, int corners) {
        if (this.orderCount + 2 > this.order.length) {
            this.order = java.util.Arrays.copyOf(this.order, this.order.length * 2);
        }

        this.order[this.orderCount++] = first;
        this.order[this.orderCount++] = corners;
    }

    void finishOrder(CommandEncoder encoder) {
        if (java.util.Arrays.equals(this.order, 0, this.orderCount, this.drawnOrder, 0, this.drawnOrder.length) && this.indexBuffer != null) {
            return;
        }

        this.drawnOrder = java.util.Arrays.copyOf(this.order, this.orderCount);
        int count = 0;
        for (int i = 1; i < this.orderCount; i += 2) {
            count += this.order[i] / 4 * 6;
        }

        this.indexCount = count;
        if (count == 0) {
            return;
        }

        if (this.indexBuffer == null || this.indexBufferCount < count) {
            if (this.indexBuffer != null) {
                this.indexBuffer.close();
            }

            this.indexBufferCount = Math.max(1024, Integer.highestOneBit(count) << 1);
            this.indexBuffer = RenderSystem.getDevice().createBuffer(
                () -> "Frame7 keyframe order", GpuBuffer.USAGE_INDEX | GpuBuffer.USAGE_COPY_DST, (long) this.indexBufferCount * 4
            );
        }

        long indices = MemoryUtil.nmemAlloc((long) count * 4);
        try {
            long at = indices;
            for (int i = 0; i < this.orderCount; i += 2) {
                int first = this.order[i];
                int end = first + this.order[i + 1] / 4 * 4;
                for (int corner = first; corner < end; corner += 4, at += 24) {
                    MemoryUtil.memPutInt(at, corner);
                    MemoryUtil.memPutInt(at + 4, corner + 1);
                    MemoryUtil.memPutInt(at + 8, corner + 2);
                    MemoryUtil.memPutInt(at + 12, corner + 2);
                    MemoryUtil.memPutInt(at + 16, corner + 3);
                    MemoryUtil.memPutInt(at + 20, corner);
                }
            }

            encoder.writeToBuffer(this.indexBuffer.slice(0, (long) count * 4), MemoryUtil.memByteBuffer(indices, count * 4));
        } finally {
            MemoryUtil.nmemFree(indices);
        }
    }

    void draw(RenderPass renderPass, GpuBufferSlice keys) {
        PreparedRenderType prepared = this.prepared;
        if (prepared == null || this.gpu == null || this.broken) {
            return;
        }

        CompiledRenderPipeline compiled = RenderSystem.getCompiledPipelineNullable(this.pipeline);
        if (compiled == null) {
            this.broken = true;
            Keyframes.LOGGER.error("Frame7: no keyframe pipeline for {}, those players are drawn the normal way", this.renderType);
            return;
        }

        renderPass.setPipeline(compiled);
        ScissorState scissor = prepared.scissorState();
        if (scissor.enabled()) {
            renderPass.enableScissor(scissor.x(), scissor.y(), scissor.width(), scissor.height());
        }

        RenderSystem.bindDefaultUniforms(renderPass);
        renderPass.setUniform("DynamicTransforms", prepared.dynamicTransforms());
        renderPass.setUniform(KeyShaders.UNIFORM, keys);
        for (PreparedRenderType.Texture texture : prepared.textures()) {
            renderPass.setUniform(texture.name(), texture.textureView(), texture.sampler());
        }

        if (this.mesh != null) {
            RenderSystem.AutoStorageIndexBuffer quads = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
            renderPass.setVertexBuffer(0, this.mesh.gpu.slice());
            renderPass.setVertexBuffer(1, this.gpu.slice());
            renderPass.setIndexBuffer(quads.getBuffer(), quads.type());
            renderPass.drawIndexed(this.mesh.indices, this.top, 0, 0, 0);
            renderPass.setVertexBuffer(1, null);
            if (scissor.enabled()) renderPass.disableScissor();
            Keyframes.itemDraws++;
            return;
        }
        renderPass.setVertexBuffer(0, this.gpu.slice());
        if (this.sorted && this.indexBuffer != null) {
            renderPass.setIndexBuffer(this.indexBuffer, com.mojang.renderpearl.api.pipeline.IndexType.INT);
            renderPass.drawIndexed(this.indexCount, 1, 0, 0, 0);
            if (scissor.enabled()) {
                renderPass.disableScissor();
            }

            return;
        }

        RenderSystem.AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
        renderPass.setIndexBuffer(indices.getBuffer(), indices.type());
        if (this.layout.instanced) {
            renderPass.drawIndexed(KeyShaders.BOX_INDICES, this.top, 0, 0, 0);
        } else {
            renderPass.drawIndexed(this.layout.indices(this.top), 1, 0, 0, 0);
        }
        if (scissor.enabled()) {
            renderPass.disableScissor();
        }
    }

    void close() {
        if (this.gpu != null) {
            this.gpu.close();
            this.gpu = null;
        }

        if (this.indexBuffer != null) {
            this.indexBuffer.close();
            this.indexBuffer = null;
        }

        MemoryUtil.nmemFree(this.address);
        this.address = 0;
        this.capacity = 0;
        this.clear();
    }
}
