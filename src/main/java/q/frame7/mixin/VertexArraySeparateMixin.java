package q.frame7.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import q.frame7.DriverState;

@Mixin(targets = "com.mojang.renderpearl.backend.opengl.VertexArray$Separate")
public abstract class VertexArraySeparateMixin {
    @Unique
    private final DriverState.Slots frame7$slots = new DriverState.Slots();

    @Inject(
        method = "bind",
        at = @At(
            value = "INVOKE", target = "Lcom/mojang/renderpearl/backend/opengl/GlStateManager;_glBindVertexArray(I)V", shift = At.Shift.AFTER
        )
    )
    private void frame7$use(CallbackInfo ci) {
        if (DriverState.isOn()) {
            DriverState.use(this.frame7$slots);
        }
    }

    @WrapOperation(method = "bind", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/ARBVertexAttribBinding;glBindVertexBuffer(IIJI)V"))
    private void frame7$vertexBuffer(int slot, int id, long offset, int stride, Operation<Void> original) {
        if (!DriverState.isOn() || !DriverState.hasVertexBuffer(slot, id, offset)) {
            original.call(slot, id, offset, stride);
        }
    }
}
