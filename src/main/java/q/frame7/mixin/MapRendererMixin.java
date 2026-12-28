package q.frame7.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MapRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.MapRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import q.frame7.MapAtlas;

@Mixin(MapRenderer.class)
public abstract class MapRendererMixin {
    @WrapOperation(
        method = "render",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitCustomGeometry(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/rendertype/RenderType;Lnet/minecraft/client/renderer/SubmitNodeCollector$CustomGeometryRenderer;)V",
            ordinal = 0
        )
    )
    private void frame7$fromSharedTexture(
        SubmitNodeCollector collector,
        PoseStack pose,
        RenderType type,
        SubmitNodeCollector.CustomGeometryRenderer geometry,
        Operation<Void> original,
        @Local(argsOnly = true) MapRenderState state,
        @Local(argsOnly = true) int light
    ) {
        if (!MapAtlas.submit(collector, pose, state.texture, light)) {
            original.call(collector, pose, type, geometry);
        }
    }
}
