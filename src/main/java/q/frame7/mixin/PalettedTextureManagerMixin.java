package q.frame7.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.palette.PalettedTextureManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import q.frame7.Keyframes;
import q.frame7.Retained;

@Mixin(PalettedTextureManager.class)
public class PalettedTextureManagerMixin {
    @Inject(method = "close", at = @At("HEAD"))
    private void frame7$letGo(CallbackInfo ci) {
        Minecraft client = Minecraft.getInstance();
        if (client != null && client.isRunning() && client.level != null) {
            Retained.clear();
            Keyframes.clear();
        }
    }
}
