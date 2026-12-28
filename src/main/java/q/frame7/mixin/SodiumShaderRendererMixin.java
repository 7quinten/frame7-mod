package q.frame7.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.caffeinemc.mods.sodium.client.render.chunk.ShaderChunkRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import q.frame7.MergedFaces;

@Mixin(value = ShaderChunkRenderer.class, remap = false)
public abstract class SodiumShaderRendererMixin {
    @ModifyExpressionValue(
        method = {"createShader", "createOITShader"},
        at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/api/pipeline/RenderPipeline$Builder;withPushConstantSize(I)Lcom/mojang/renderpearl/api/pipeline/RenderPipeline$Builder;")
    )
    private RenderPipeline.Builder frame7$mergedFaces(RenderPipeline.Builder builder) {
        return MergedFaces.ON ? builder.withBindGroupLayout(MergedFaces.LAYOUT) : builder;
    }
}
