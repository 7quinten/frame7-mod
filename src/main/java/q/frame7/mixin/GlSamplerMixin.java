package q.frame7.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import q.frame7.DriverState;

@Mixin(targets = "com.mojang.renderpearl.backend.opengl.GlSampler")
public abstract class GlSamplerMixin {
    @Inject(method = "close", at = @At("HEAD"))
    private void frame7$deleted(CallbackInfo ci) {
        DriverState.samplerDeleted();
    }
}
