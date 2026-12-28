package q.frame7.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.caffeinemc.mods.sodium.client.gpu.device.batch.MultiDrawBatch;
import net.caffeinemc.mods.sodium.client.render.chunk.DefaultChunkRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.ShaderChunkRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.SharedQuadIndexBuffer;
import net.caffeinemc.mods.sodium.client.render.chunk.data.SectionRenderDataStorage;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.ChunkRenderListIterable;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkVertexType;
import net.caffeinemc.mods.sodium.client.render.viewport.CameraTransform;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import q.frame7.HiddenTerrain;
import q.frame7.MergedFaces;

@Mixin(value = DefaultChunkRenderer.class, remap = false)
public abstract class SodiumChunkRendererMixin extends ShaderChunkRenderer implements HiddenTerrain.Renderer {
    @Shadow
    @Final
    private SharedQuadIndexBuffer sharedIndexBuffer;

    private SodiumChunkRendererMixin(ChunkVertexType vertexType) {
        super(vertexType);
    }

    @Inject(method = "prepare", at = @At("HEAD"))
    private void frame7$merged(ChunkRenderListIterable lists, CameraTransform camera, boolean indexed, CallbackInfo ci) {
        MergedFaces.frame();
    }

    @Inject(method = "prepare", at = @At("TAIL"))
    private void frame7$prepare(ChunkRenderListIterable lists, CameraTransform camera, boolean indexed, CallbackInfo ci) {
        HiddenTerrain.prepare(lists, camera);
    }

    @Inject(method = "fillCommandBuffer", at = @At("HEAD"))
    private static void frame7$fill(CallbackInfo ci, @Local(argsOnly = true) MultiDrawBatch batch) {
        if (batch instanceof HiddenTerrain.Batch ours) {
            ours.frame7$fill();
        }
    }

    @WrapOperation(
        method = "fillCommandBuffer",
        at = @At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/data/SectionRenderDataStorage;getDataPointer(I)J")
    )
    private static long frame7$section(SectionRenderDataStorage storage, int section, Operation<Long> original, @Local(argsOnly = true) MultiDrawBatch batch) {
        if (batch instanceof HiddenTerrain.Batch ours) {
            ours.frame7$section(section);
        }

        return original.call(storage, section);
    }

    @WrapOperation(
        method = "render",
        at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/api/commands/RenderPass;setUniform(Ljava/lang/String;Lcom/mojang/renderpearl/api/buffers/GpuBuffer;)V")
    )
    private void frame7$cells(RenderPass pass, String name, GpuBuffer value, Operation<Void> original) {
        original.call(pass, name, value);
        if (MergedFaces.on() && "u_SectionTimeInfo".equals(name)) {
            MergedFaces.bind(pass);
        }
    }

    @Override
    public RenderPipeline frame7$pipeline(TerrainRenderPass pass) {
        this.begin(pass, null);
        RenderPipeline program = this.activeProgram;
        this.end();
        return program;
    }

    @Override
    public GpuBuffer frame7$indexBuffer() {
        return this.sharedIndexBuffer.getBufferObject();
    }
}
