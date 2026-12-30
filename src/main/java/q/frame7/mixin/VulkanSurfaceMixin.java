package q.frame7.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.renderpearl.api.device.GpuSurface;
import com.mojang.renderpearl.api.device.SurfaceException;
import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import com.mojang.renderpearl.backend.vulkan.VulkanGpuSurface;
import com.mojang.renderpearl.backend.vulkan.VulkanUtils;
import java.nio.LongBuffer;
import java.util.Arrays;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VK12;
import org.lwjgl.vulkan.VkPresentInfoKHR;
import org.lwjgl.vulkan.VkQueue;
import org.lwjgl.vulkan.VkSemaphoreCreateInfo;
import org.lwjgl.vulkan.VkSurfaceCapabilitiesKHR;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import q.frame7.FewerSwitches;
import q.frame7.FramesAhead;

@Mixin(VulkanGpuSurface.class)
public abstract class VulkanSurfaceMixin {
    @Shadow
    @Final
    private VulkanDevice device;
    @Shadow
    @Final
    @Mutable
    private long[] acquireSemaphores;
    @Shadow
    @Nullable
    private SurfaceException eatenException;
    @Shadow
    private boolean swapchainOutOfDate;
    @Unique
    private boolean frame7$leftOut;

    @Inject(method = "<init>", at = @At("TAIL"), require = 0)
    private void frame7$widen(CallbackInfo ci) {
        int count = this.acquireSemaphores.length;
        if (count < 3) {
            long[] semaphores = Arrays.copyOf(this.acquireSemaphores, 3);
            try (MemoryStack stack = MemoryStack.stackPush()) {
                VkSemaphoreCreateInfo info = VkSemaphoreCreateInfo.calloc(stack).sType$Default();
                LongBuffer handle = stack.callocLong(1);
                for (int i = count; i < 3; i++) {
                    VulkanUtils.crashIfFailure(this.device, VK12.vkCreateSemaphore(this.device.vkDevice(), info, null, handle), "Failed to create VkSemaphore(binary)");
                    semaphores[i] = handle.get(0);
                }
            }

            this.acquireSemaphores = semaphores;
        }

        FramesAhead.windowReady = true;
    }

    @ModifyArg(
        method = "configure",
        at = @At(value = "INVOKE", target = "Lorg/lwjgl/vulkan/VkSwapchainCreateInfoKHR;minImageCount(I)Lorg/lwjgl/vulkan/VkSwapchainCreateInfoKHR;"),
        require = 0
    )
    private int frame7$pictures(int count, @Local(argsOnly = true) GpuSurface.Configuration config, @Local VkSurfaceCapabilitiesKHR window) {
        boolean room = window.maxImageCount() == 0 || count < window.maxImageCount();
        return FramesAhead.slots == 3 && config.presentMode() == GpuSurface.PresentMode.IMMEDIATE && room ? count + 1 : count;
    }

    @Inject(method = "configure", at = @At("TAIL"), require = 0)
    private void frame7$configured(GpuSurface.Configuration config, CallbackInfo ci) {
        FewerSwitches.configured(config.presentMode() == GpuSurface.PresentMode.IMMEDIATE);
    }

    @Inject(method = "acquireNextTexture", at = @At("HEAD"), cancellable = true, require = 0)
    private void frame7$take(CallbackInfo ci) {
        this.frame7$leftOut = this.eatenException == null && !this.swapchainOutOfDate && FewerSwitches.skip();
        if (this.frame7$leftOut) {
            ci.cancel();
        }
    }

    @Inject(method = "blitFromTexture", at = @At("HEAD"), cancellable = true, require = 0)
    private void frame7$copy(CallbackInfo ci) {
        if (this.frame7$leftOut) {
            ci.cancel();
        }
    }

    @Inject(method = "present", at = @At("HEAD"), cancellable = true, require = 0)
    private void frame7$show(CallbackInfo ci) {
        if (this.frame7$leftOut) {
            this.frame7$leftOut = false;
            ci.cancel();
        }
    }

    @WrapOperation(
        method = "present",
        at = @At(value = "INVOKE", target = "Lorg/lwjgl/vulkan/KHRSwapchain;vkQueuePresentKHR(Lorg/lwjgl/vulkan/VkQueue;Lorg/lwjgl/vulkan/VkPresentInfoKHR;)I"),
        require = 0
    )
    private int frame7$timed(VkQueue queue, VkPresentInfoKHR info, Operation<Integer> original) {
        long start = System.nanoTime();
        int result = original.call(queue, info);
        FewerSwitches.showing(System.nanoTime() - start);
        return result;
    }
}
