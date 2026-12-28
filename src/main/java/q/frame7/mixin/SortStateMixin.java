package q.frame7.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.renderpearl.api.pipeline.IndexType;
import it.unimi.dsi.fastutil.ints.IntConsumer;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import q.frame7.RenderCache;

@Mixin(MeshData.SortState.class)
public abstract class SortStateMixin {
    @Shadow
    @Final
    private IndexType indexType;

    @WrapOperation(
        method = "writeSortedIndexBuffer",
        at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/MeshData$SortState;writeIndices([ILit/unimi/dsi/fastutil/ints/IntConsumer;)V")
    )
    private void frame7$writeFaster(int[] faces, IntConsumer output, Operation<Void> original, @Local(argsOnly = true) ByteBuffer target) {
        if (!RenderCache.enabled || this.indexType != IndexType.SHORT || target.order() != ByteOrder.LITTLE_ENDIAN) {
            original.call(faces, output);
            return;
        }

        int position = target.position();
        for (int face : faces) {
            long first = face * 4 & 0xFFFFL;
            target.putLong(position, first | first + 1L << 16 | first + 2L << 32 | first + 2L << 48);
            target.putInt(position + 8, (int) (first + 3L | first << 16));
            position += 12;
        }

        target.position(position);
    }
}
