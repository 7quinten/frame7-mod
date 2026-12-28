package q.frame7.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import q.frame7.DriverState;
import q.frame7.FramesAhead;
import q.frame7.LeavingChunks;
import q.frame7.OwnCore;

@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    @Inject(method = "renderFrame", at = @At("HEAD"))
    private void frame7$beginFrame(CallbackInfo ci) {
        OwnCore.frame();
        LeavingChunks.frame();
        DriverState.beginFrame();
        FramesAhead.afterHandover = false;
    }

    @Inject(
        method = "renderFrame",
        at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/api/commands/CommandEncoder;submit()V", shift = At.Shift.AFTER)
    )
    private void frame7$handedOver(CallbackInfo ci) {
        FramesAhead.handovers++;
        FramesAhead.afterHandover = true;
    }

    @Inject(method = "renderFrame", at = @At("RETURN"))
    private void frame7$endFrame(CallbackInfo ci) {
        FramesAhead.afterHandover = false;
    }
}
