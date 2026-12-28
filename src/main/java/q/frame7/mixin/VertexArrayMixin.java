package q.frame7.mixin;

import com.mojang.renderpearl.backend.opengl.VertexArray;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import q.frame7.DriverState;

@Mixin(VertexArray.class)
public abstract class VertexArrayMixin {
    @Inject(method = "close", at = @At("HEAD"))
    private void frame7$deleted(CallbackInfo ci) {
        DriverState.arrayDeleted();
    }
}
