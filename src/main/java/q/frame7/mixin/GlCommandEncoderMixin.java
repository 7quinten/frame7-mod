package q.frame7.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.backend.opengl.GlRenderPipeline;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import q.frame7.DriverState;
import q.frame7.HiddenTerrain;
import q.frame7.PassState;

@Mixin(targets = "com.mojang.renderpearl.backend.opengl.GlCommandEncoder")
public abstract class GlCommandEncoderMixin {
    @Unique
    private static final int FIRST_UNIT = 33984;
    @Shadow
    private GlRenderPipeline lastPipeline;

    @Inject(method = "setupDraw", at = @At("HEAD"))
    private void frame7$setAgain(@Coerce Object pass, CallbackInfo ci) {
        if (HiddenTerrain.wasForeign()) {
            this.lastPipeline = null;
            ((PassState.KeepsState) pass).frame7$bindAgain();
        }
    }

    @WrapOperation(
        method = "executeDrawIndirect",
        at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/ARBMultiDrawIndirect;glMultiDrawElementsIndirect(IIJII)V")
    )
    private void frame7$counted(int mode, int type, long offset, int count, int stride, Operation<Void> original) {
        if (!HiddenTerrain.drawList(mode, type, offset, count)) {
            original.call(mode, type, offset, count, stride);
        }
    }

    @WrapOperation(method = "setupDraw", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL33C;glBindBufferRange(IIIJJ)V"))
    private void frame7$uniformBuffer(int target, int binding, int id, long offset, long length, Operation<Void> original) {
        if (!DriverState.isOn() || !DriverState.hasUniformBuffer(binding, id, offset, length)) {
            original.call(target, binding, id, offset, length);
        }
    }

    @WrapOperation(
        method = "setupDraw",
        at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/backend/opengl/GlStateManager;_activeTexture(I)V")
    )
    private void frame7$laterActive(int unit, Operation<Void> original) {
        if (DriverState.isOn()) {
            DriverState.unit(unit - FIRST_UNIT);
        } else {
            original.call(unit);
        }
    }

    @WrapOperation(
        method = "setupDraw",
        at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/backend/opengl/GlStateManager;_bindTexture(I)V")
    )
    private void frame7$texture(int id, Operation<Void> original) {
        if (DriverState.isOn()) {
            if (DriverState.hasTexture(id)) {
                return;
            }

            DriverState.activate();
        }

        original.call(id);
    }

    @WrapOperation(method = "setupDraw", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL33C;glBindTexture(II)V"))
    private void frame7$otherTexture(int target, int id, Operation<Void> original) {
        if (DriverState.isOn()) {
            DriverState.texture(id);
            DriverState.activate();
        }

        original.call(target, id);
    }

    @WrapOperation(method = "setupDraw", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL33C;glBindSampler(II)V"))
    private void frame7$sampler(int unit, int id, Operation<Void> original) {
        if (!DriverState.isOn() || !DriverState.hasSampler(unit, id)) {
            original.call(unit, id);
        }
    }

    @WrapOperation(
        method = "setupDraw",
        at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/backend/opengl/GlStateManager;_texParameter(III)V")
    )
    private void frame7$level(int target, int name, int value, Operation<Void> original) {
        if (DriverState.isOn()) {
            if (DriverState.hasLevel(name, value)) {
                return;
            }

            DriverState.activate();
        }

        original.call(target, name, value);
    }
}
