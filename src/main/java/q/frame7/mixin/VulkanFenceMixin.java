package q.frame7.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import q.frame7.FramesAhead;
import q.frame7.KnownFence;

@Mixin(targets = "com.mojang.renderpearl.backend.vulkan.VulkanCommandEncoder$1")
public abstract class VulkanFenceMixin implements KnownFence {
    @Shadow
    @Final
    @Mutable
    private long submitIndex;
    @Shadow
    private boolean completed;

    @Inject(method = "<init>", at = @At("TAIL"), require = 0)
    private void frame7$lastHandover(CallbackInfo ci) {
        if (FramesAhead.fenceForLastHandover) {
            this.submitIndex--;
        }
    }

    @Override
    public boolean frame7$knownDone() {
        return this.completed || FramesAhead.completed >= this.submitIndex;
    }
}
