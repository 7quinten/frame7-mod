package q.frame7.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import java.util.List;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import q.frame7.SpareBuffers;

@Mixin(targets = "net.minecraft.client.renderer.StagedVertexBuffer$GpuBufferPool")
public abstract class GpuBufferPoolMixin {
    @Shadow
    @Final
    private List<GpuBuffer> available;
    @Unique
    private final SpareBuffers frame7$spares = new SpareBuffers();

    @ModifyExpressionValue(method = "endFrame", at = @At(value = "INVOKE", target = "Ljava/util/List;isEmpty()Z", ordinal = 1))
    private boolean frame7$keepSpares(boolean nothingToDelete) {
        return this.frame7$spares.tidy(this.available) || nothingToDelete;
    }
}
