package q.frame7.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.caffeinemc.mods.sodium.client.render.chunk.ShaderChunkRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import q.frame7.FlatWater;

@Mixin(value = ShaderChunkRenderer.class, remap = false)
public abstract class SodiumWaterShaderMixin {
    @WrapOperation(method = {"createShader", "createOITShader"}, at = @At(value = "INVOKE", ordinal = 0,
        target = "Lcom/mojang/renderpearl/api/pipeline/RenderPipeline$Builder;withShaderDefine(Ljava/lang/String;F)Lcom/mojang/renderpearl/api/pipeline/RenderPipeline$Builder;"))
    private RenderPipeline.Builder frame7$name(RenderPipeline.Builder builder, String name, float value, Operation<RenderPipeline.Builder> original) {
        RenderPipeline.Builder made = original.call(builder, name, value);
        return FlatWater.shader ? made.withShaderDefine(FlatWater.DEFINE) : made;
    }
}
