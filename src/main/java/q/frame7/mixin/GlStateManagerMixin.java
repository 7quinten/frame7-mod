package q.frame7.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.backend.opengl.GlStateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import q.frame7.DriverState;

@Mixin(GlStateManager.class)
public abstract class GlStateManagerMixin {
    @Unique
    private static final int INDEX_BUFFER = 34963;
    @Shadow
    private static int activeTexture;

    @WrapOperation(method = "_glUseProgram", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL33C;glUseProgram(I)V"))
    private static void frame7$program(int id, Operation<Void> original) {
        if (!DriverState.isOn() || !DriverState.hasProgram(id)) {
            original.call(id);
        }
    }

    @WrapOperation(method = "_glBindVertexArray", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL33C;glBindVertexArray(I)V"))
    private static void frame7$array(int id, Operation<Void> original) {
        if (!DriverState.isOn() || !DriverState.hasArray(id)) {
            original.call(id);
        }
    }

    @WrapOperation(method = "_glBindBuffer", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL33C;glBindBuffer(II)V"))
    private static void frame7$indexBuffer(int target, int id, Operation<Void> original) {
        if (target != INDEX_BUFFER || !DriverState.isOn() || !DriverState.hasIndexBuffer(id)) {
            original.call(target, id);
        }
    }

    @WrapOperation(method = "_polygonMode", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL33C;glPolygonMode(II)V"))
    private static void frame7$polygonMode(int face, int mode, Operation<Void> original) {
        if (!DriverState.isOn() || !DriverState.hasPolygonMode(mode)) {
            original.call(face, mode);
        }
    }

    @WrapOperation(method = "_scissorBox", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL33C;glScissor(IIII)V"))
    private static void frame7$scissor(int x, int y, int width, int height, Operation<Void> original) {
        if (!DriverState.isOn() || !DriverState.hasScissor(x, y, width, height)) {
            original.call(x, y, width, height);
        }
    }

    @Inject(method = "_bindTexture", at = @At("TAIL"))
    private static void frame7$bound(int id, CallbackInfo ci) {
        DriverState.bound(activeTexture, id);
    }

    @Inject(method = "_glDeleteBuffers", at = @At("HEAD"))
    private static void frame7$bufferDeleted(int id, CallbackInfo ci) {
        DriverState.bufferDeleted();
    }

    @Inject(method = "_deleteTexture", at = @At("HEAD"))
    private static void frame7$textureDeleted(int id, CallbackInfo ci) {
        DriverState.textureDeleted(id);
    }

    @Inject(method = "glDeleteProgram", at = @At("HEAD"))
    private static void frame7$programDeleted(int id, CallbackInfo ci) {
        DriverState.programDeleted();
    }
}
