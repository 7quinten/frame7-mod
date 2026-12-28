package q.frame7.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import q.frame7.FramesAhead;

@Mixin(targets = "com.mojang.renderpearl.backend.opengl.GlFence")
public abstract class GlFenceMixin {
    @Shadow
    @Final
    @Mutable
    private long submitIndex;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void frame7$lastHandover(CallbackInfo ci) {
        if (FramesAhead.fenceForLastHandover) {
            this.submitIndex--;
        }
    }
}
