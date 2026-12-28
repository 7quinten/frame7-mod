package q.frame7.mixin.extra;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import q.frame7.FpsCounter;

@Pseudo
@Mixin(targets = "me.flashyreese.mods.sodiumextra.client.FrameCounter", remap = false)
public abstract class SodiumExtraFrameCounterMixin {
    @Inject(method = "onFrame", at = @At("HEAD"), cancellable = true, require = 0)
    private void frame7$withoutSorting(CallbackInfo ci) {
        if (FpsCounter.replace(this)) {
            ci.cancel();
        }
    }
}
