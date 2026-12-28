package q.frame7.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import q.frame7.Keyframes;

@Mixin(targets = "net.minecraft.client.renderer.feature.FeatureRenderDispatcher$PreparedFrame")
public abstract class PreparedFrameMixin {
    @ModifyReturnValue(method = "hasAnySeeThrough", at = @At("RETURN"))
    private boolean frame7$farNames(boolean any) {
        return any || Keyframes.hasSeeThrough();
    }
}
