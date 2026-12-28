package q.frame7.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalIntRef;
import it.unimi.dsi.fastutil.objects.Reference2ReferenceOpenHashMap;
import java.lang.ref.Reference;
import java.lang.ref.ReferenceQueue;
import net.caffeinemc.mods.sodium.client.util.NativeBuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = NativeBuffer.class, remap = false)
public abstract class SodiumNativeBufferMixin {
    @Unique
    private static final int FRAME7$MOST = 128;
    @Unique
    private static final int FRAME7$ROOM = 1 << 17;

    @WrapOperation(method = "<clinit>", at = @At(value = "NEW", target = "()Lit/unimi/dsi/fastutil/objects/Reference2ReferenceOpenHashMap;"), require = 0)
    private static Reference2ReferenceOpenHashMap<?, ?> frame7$roomy(Operation<Reference2ReferenceOpenHashMap<?, ?>> original) {
        return new Reference2ReferenceOpenHashMap<>(FRAME7$ROOM);
    }

    @WrapOperation(method = "reclaim", at = @At(value = "INVOKE", target = "Ljava/lang/ref/ReferenceQueue;poll()Ljava/lang/ref/Reference;"), require = 0)
    private static Reference<?> frame7$aFewPerFrame(ReferenceQueue<?> queue, Operation<Reference<?>> original, @Local(argsOnly = true) boolean outOfMemory, @Share("done") LocalIntRef done) {
        if (!outOfMemory && done.get() >= FRAME7$MOST) {
            return null;
        }

        done.set(done.get() + 1);
        return original.call(queue);
    }
}
