package q.frame7.mixin;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.pipeline.IndexType;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import q.frame7.DriverState;
import q.frame7.PassState;

@Mixin(targets = "com.mojang.renderpearl.backend.opengl.GlRenderPass")
public abstract class GlRenderPassMixin implements PassState.KeepsState {
    @Shadow
    @Nullable
    protected GpuBuffer indexBuffer;
    @Shadow
    protected IndexType indexType;
    @Shadow
    protected boolean vertexBufferDirty;
    @Shadow
    protected boolean indexBufferDirty;

    @Override
    public void frame7$bindAgain() {
        this.vertexBufferDirty = true;
        this.indexBufferDirty = this.indexBuffer != null;
    }

    @Inject(method = "setIndexBuffer", at = @At("HEAD"), cancellable = true)
    private void frame7$sameIndexBuffer(@Nullable GpuBuffer buffer, IndexType type, CallbackInfo ci) {
        if (DriverState.isOn() && buffer == this.indexBuffer && type == this.indexType) {
            ci.cancel();
        }
    }
}
