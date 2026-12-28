package q.frame7.mixin.extra;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import q.frame7.FpsText;

@Pseudo
@Mixin(targets = "me.flashyreese.mods.sodiumextra.client.gui.SodiumExtraHud", remap = false)
public abstract class SodiumExtraTextMixin {
    @Inject(method = "onHudRender", at = @At("HEAD"), cancellable = true, require = 0)
    private void frame7$once(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
        if (FpsText.alreadyShown()) {
            ci.cancel();
        }
    }
}
