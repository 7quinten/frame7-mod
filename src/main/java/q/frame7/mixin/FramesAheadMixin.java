package q.frame7.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.logging.LogUtils;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import org.lwjgl.opengl.GL33C;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import q.frame7.FramesAhead;

@Mixin(targets = "com.mojang.renderpearl.backend.opengl.GlCommandEncoder")
public abstract class FramesAheadMixin {
    @Shadow
    @Final
    @Mutable
    private long[] fences;
    @Shadow
    private long currentSubmitIndex;
    @Unique
    private long frame7$waited;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void frame7$widen(CallbackInfo ci) {
        try {
            Field memoryField = this.getClass().getDeclaredField("transientMemory");
            memoryField.setAccessible(true);
            Object memory = memoryField.get(this);
            if (!memory.getClass().getSimpleName().equals("PersistentMapping")) {
                return;
            }

            Field rotationsField = memory.getClass().getDeclaredField("rotations");
            rotationsField.setAccessible(true);
            rotationsField.set(memory, Array.newInstance(rotationsField.getType().getComponentType(), 3));
            this.fences = new long[3];
            FramesAhead.widened();
        } catch (ReflectiveOperationException | RuntimeException e) {
            LogUtils.getLogger().warn("Frame7: running two frames ahead is not possible here", e);
        }
    }

    @ModifyConstant(method = "submit", constant = @Constant(longValue = 2L))
    private long frame7$depth(long two) {
        return FramesAhead.depth;
    }

    @ModifyConstant(method = {"awaitSubmit", "currentSubmitSlot"}, constant = @Constant(longValue = 2L))
    private long frame7$slots(long two) {
        return FramesAhead.slots;
    }

    @Inject(method = "submit", at = @At("HEAD"))
    private void frame7$freeSlot(CallbackInfo ci) {
        int slot = (int) (this.currentSubmitIndex % FramesAhead.slots);
        if (this.fences[slot] != 0L) {
            GL33C.glDeleteSync(this.fences[slot]);
            this.fences[slot] = 0L;
        }
    }

    @WrapOperation(
        method = "awaitSubmit",
        at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/backend/opengl/GlStateManager;_glClientWaitSync(JIJ)I")
    )
    private int frame7$timed(long sync, int flags, long timeout, Operation<Integer> original) {
        if (timeout == 0L) {
            return original.call(sync, flags, timeout);
        }

        long start = System.nanoTime();
        int result = original.call(sync, flags, timeout);
        this.frame7$waited += System.nanoTime() - start;
        return result;
    }

    @Inject(method = "submit", at = @At("TAIL"))
    private void frame7$submitted(CallbackInfo ci) {
        FramesAhead.submitted(this.frame7$waited);
        this.frame7$waited = 0L;
    }
}
