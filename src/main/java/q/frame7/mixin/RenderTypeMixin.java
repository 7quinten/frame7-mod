package q.frame7.mixin;

import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import q.frame7.RetainedFrame;

@Mixin(RenderType.class)
public abstract class RenderTypeMixin {
    @Inject(
        method = "writeDynamicTransforms",
        at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderSystem;getDynamicUniforms()Lnet/minecraft/client/renderer/DynamicGpuData;")
    )
    private void frame7$moveToCamera(Matrix4f modelViewMatrix, CallbackInfoReturnable<GpuBufferSlice> cir) {
        Vector3f offset = RetainedFrame.offset();
        if (offset != null) {
            modelViewMatrix.translate(offset);
        }
    }
}
