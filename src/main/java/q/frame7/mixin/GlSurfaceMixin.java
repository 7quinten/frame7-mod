package q.frame7.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.device.GpuSurface;
import com.mojang.renderpearl.backend.opengl.GlSurface;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import q.frame7.FewerSwitches;

@Mixin(GlSurface.class)
public abstract class GlSurfaceMixin {
    @Inject(method = "configure", at = @At("TAIL"), require = 0)
    private void frame7$configured(GpuSurface.Configuration config, CallbackInfo ci) {
        FewerSwitches.configured(config.presentMode() == GpuSurface.PresentMode.IMMEDIATE);
    }

    @Inject(method = "blitFromTexture", at = @At("HEAD"), cancellable = true, require = 0)
    private void frame7$copy(CallbackInfo ci) {
        if (FewerSwitches.skip()) {
            ci.cancel();
        }
    }

    @WrapOperation(method = "present", at = @At(value = "INVOKE", target = "Lorg/lwjgl/sdl/SDLVideo;SDL_GL_SwapWindow(J)Z"), require = 0)
    private boolean frame7$show(long window, Operation<Boolean> swap) {
        if (FewerSwitches.leftOut()) {
            return true;
        }

        long start = System.nanoTime();
        boolean shown = swap.call(window);
        FewerSwitches.showing(System.nanoTime() - start);
        return shown;
    }
}
