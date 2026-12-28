package q.frame7.mixin;

import java.util.List;
import net.minecraft.client.renderer.feature.FeatureFrameContext;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.feature.RenderTypeFeatureRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import q.frame7.Instanced;
import q.frame7.PlayerBoxes;

@Mixin(ModelFeatureRenderer.class)
public abstract class ModelFeatureRendererMixin extends RenderTypeFeatureRenderer<ModelFeatureRenderer.Submit<?>> {
    @Unique
    private boolean frame7$boxes;
    @Unique
    private boolean frame7$strict;

    @Inject(method = "buildGroup", at = @At("HEAD"))
    private void frame7$begin(FeatureFrameContext context, List<ModelFeatureRenderer.Submit<?>> submits, CallbackInfo ci) {
        this.frame7$strict = !((Instanced.Group) (Object) this.currentGroup).frame7$anyOrder();
        this.frame7$boxes = PlayerBoxes.usable(this.frame7$strict);
    }

    @Inject(method = "prepareModel", at = @At("HEAD"), cancellable = true)
    private void frame7$addBoxes(ModelFeatureRenderer.Submit<?> submit, CallbackInfo ci) {
        if (this.frame7$boxes && PlayerBoxes.add(submit, this.frame7$strict)) {
            ci.cancel();
        }
    }

    @Inject(method = "buildGroup", at = @At("RETURN"))
    private void frame7$end(FeatureFrameContext context, List<ModelFeatureRenderer.Submit<?>> submits, CallbackInfo ci) {
        if (this.frame7$boxes) {
            PlayerBoxes.flush((Instanced.Group) (Object) this.currentGroup, this.frame7$strict);
        }
    }
}
