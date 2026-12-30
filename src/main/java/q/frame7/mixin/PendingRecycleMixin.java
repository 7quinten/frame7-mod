package q.frame7.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.commands.GpuFence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import q.frame7.FramesAhead;
import q.frame7.KnownFence;
import q.frame7.RenderCache;

@Mixin(targets = "net.minecraft.client.renderer.StagedVertexBuffer$GpuBufferPool$PendingRecycle")
public abstract class PendingRecycleMixin {
    @WrapOperation(
        method = "tryRecycle",
        at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/api/commands/GpuFence;awaitCompletion(J)Z"),
        require = 0
    )
    private boolean frame7$known(GpuFence fence, long timeout, Operation<Boolean> original) {
        boolean tracked = FramesAhead.completed != 0L && RenderCache.enabled;
        return tracked && timeout == 0L && fence instanceof KnownFence known ? known.frame7$knownDone() : original.call(fence, timeout);
    }
}
