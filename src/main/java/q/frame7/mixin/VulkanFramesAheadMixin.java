package q.frame7.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.backend.vulkan.Destroyable;
import com.mojang.renderpearl.backend.vulkan.DestructionQueue;
import com.mojang.renderpearl.backend.vulkan.VulkanCommandEncoder;
import com.mojang.renderpearl.backend.vulkan.VulkanCommandPool;
import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import org.lwjgl.vulkan.VkDevice;
import org.lwjgl.vulkan.VkSemaphoreWaitInfo;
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
import q.frame7.MoreTurns;

@Mixin(VulkanCommandEncoder.class)
public abstract class VulkanFramesAheadMixin {
    @Shadow
    @Final
    private VulkanDevice device;
    @Shadow
    @Final
    @Mutable
    private VulkanCommandPool[] commandPools;
    @Shadow
    @Final
    private DestructionQueue<Destroyable> destroyQueue;
    @Shadow
    private long currentSubmitIndex;
    @Shadow
    private long completedSubmitIndex;
    @Unique
    private boolean frame7$picksPool;
    @Unique
    private long frame7$waited;

    @Inject(method = "<init>", at = @At("TAIL"), require = 0)
    private void frame7$widen(CallbackInfo ci) {
        if (!this.frame7$picksPool || this.commandPools.length != 2) {
            return;
        }

        long now = this.currentSubmitIndex;
        VulkanCommandPool[] pools = new VulkanCommandPool[3];
        pools[(int) (now % 3L)] = this.commandPools[(int) (now % 2L)];
        pools[(int) ((now + 1L) % 3L)] = this.commandPools[(int) ((now + 1L) % 2L)];
        pools[(int) ((now + 2L) % 3L)] = new VulkanCommandPool(this.device, this.device.graphicsQueue());
        ((MoreTurns) this.destroyQueue).frame7$addTurn();
        this.commandPools = pools;
        FramesAhead.widenedVulkan();
    }

    @ModifyConstant(method = "currentCommandPool", constant = @Constant(longValue = 2L), require = 0)
    private long frame7$pools(long two) {
        this.frame7$picksPool = true;
        return this.commandPools.length;
    }

    @ModifyConstant(method = "submit", constant = @Constant(longValue = 2L), require = 0)
    private long frame7$depth(long two) {
        return this.commandPools.length == 3 ? FramesAhead.depth : two;
    }

    @WrapOperation(
        method = "awaitSubmitCompletion",
        at = @At(value = "INVOKE", target = "Lorg/lwjgl/vulkan/VK12;vkWaitSemaphores(Lorg/lwjgl/vulkan/VkDevice;Lorg/lwjgl/vulkan/VkSemaphoreWaitInfo;J)I"),
        require = 0
    )
    private int frame7$timed(VkDevice device, VkSemaphoreWaitInfo info, long timeout, Operation<Integer> original) {
        if (timeout == 0L) {
            return original.call(device, info, timeout);
        }

        long start = System.nanoTime();
        int result = original.call(device, info, timeout);
        this.frame7$waited += System.nanoTime() - start;
        return result;
    }

    @Inject(method = "submit", at = @At("TAIL"), require = 0)
    private void frame7$submitted(CallbackInfo ci) {
        FramesAhead.completed = this.completedSubmitIndex;
        FramesAhead.submitted(this.frame7$waited);
        this.frame7$waited = 0L;
    }

    @Inject(method = "destroy", at = @At("TAIL"), require = 0)
    private void frame7$destroyThird(CallbackInfo ci) {
        for (int i = 2; i < this.commandPools.length; i++) {
            this.commandPools[i].destroy();
        }
    }
}
