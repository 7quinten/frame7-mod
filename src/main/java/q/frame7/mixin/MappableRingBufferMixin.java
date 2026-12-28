package q.frame7.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.GpuFence;
import net.minecraft.client.renderer.MappableRingBuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import q.frame7.FramesAhead;

@Mixin(MappableRingBuffer.class)
public abstract class MappableRingBufferMixin {
    @Unique
    private long frame7$touchedAfter = -1L;

    @ModifyReturnValue(method = "currentBuffer", at = @At("RETURN"))
    private GpuBuffer frame7$touched(GpuBuffer buffer) {
        if (FramesAhead.afterHandover) {
            this.frame7$touchedAfter = FramesAhead.handovers;
        }
        return buffer;
    }

    @WrapOperation(
        method = "rotate",
        at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/api/commands/CommandEncoder;createFence()Lcom/mojang/renderpearl/api/commands/GpuFence;")
    )
    private GpuFence frame7$fence(CommandEncoder encoder, Operation<GpuFence> original) {
        if (!FramesAhead.exactFences || !q.frame7.Backend.openGl() || !FramesAhead.afterHandover || this.frame7$touchedAfter == FramesAhead.handovers) {
            return original.call(encoder);
        }

        FramesAhead.fenceForLastHandover = true;
        try {
            return original.call(encoder);
        } finally {
            FramesAhead.fenceForLastHandover = false;
        }
    }
}
