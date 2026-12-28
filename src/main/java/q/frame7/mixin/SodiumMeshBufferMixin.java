package q.frame7.mixin;

import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.builder.ChunkMeshBufferBuilder;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkVertexEncoder;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import q.frame7.MergedFaces;

@Mixin(value = ChunkMeshBufferBuilder.class, remap = false)
public abstract class SodiumMeshBufferMixin implements MergedFaces.Sink {
    @Shadow
    @Final
    private ChunkVertexEncoder encoder;
    @Shadow
    @Final
    private int stride;
    @Shadow
    private MemorySegment buffer;
    @Shadow
    private int vertexCount;
    @Shadow
    private int sectionIndex;

    @Shadow
    private void ensureCapacity(int vertices) {
        throw new AssertionError();
    }

    @Inject(
        method = "push([Lnet/caffeinemc/mods/sodium/client/render/chunk/vertex/format/ChunkVertexEncoder$Vertex;I)V",
        at = @At("HEAD"),
        cancellable = true
    )
    private void frame7$defer(ChunkVertexEncoder.Vertex[] vertices, int bits, CallbackInfo ci) {
        if (MergedFaces.defer((ChunkMeshBufferBuilder) (Object) this, vertices, bits)) {
            ci.cancel();
        }
    }

    @Override
    public void frame7$raw(int[] words) {
        this.ensureCapacity(4);
        long at = (long) this.vertexCount * this.stride;
        for (int i = 0; i < 20; i++) {
            this.buffer.set(ValueLayout.JAVA_INT_UNALIGNED, at + i * 4L, words[i]);
        }
        this.vertexCount += 4;
    }

    @Override
    public ChunkVertexEncoder frame7$encoder() {
        return this.encoder;
    }

    @Override
    public int frame7$section() {
        return this.sectionIndex;
    }
}
