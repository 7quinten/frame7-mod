package q.frame7.mixin;

import java.util.List;
import net.minecraft.client.renderer.feature.FeatureFrameContext;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.renderer.feature.RenderTypeFeatureRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import q.frame7.Instanced;
import q.frame7.ItemMeshes;
import q.frame7.Keyframes;

@Mixin(ItemFeatureRenderer.class)
public abstract class ItemFeatureRendererMixin extends RenderTypeFeatureRenderer<ItemFeatureRenderer.Submit> {
    @Unique
    private boolean frame7$meshes;

    @Inject(method = "buildGroup", at = @At("HEAD"))
    private void frame7$begin(FeatureFrameContext context, List<ItemFeatureRenderer.Submit> submits, CallbackInfo ci) {
        this.frame7$meshes = ((Instanced.Group) (Object) this.currentGroup).frame7$anyOrder() && Instanced.usableForItems() && !Keyframes.building;
    }

    @Inject(method = "prepareMainSubmit", at = @At("HEAD"), cancellable = true)
    private void frame7$addCopy(ItemFeatureRenderer.Submit submit, CallbackInfo ci) {
        if (this.frame7$meshes && ItemMeshes.add(submit)) {
            ci.cancel();
        }
    }

    @Inject(method = "buildGroup", at = @At("RETURN"))
    private void frame7$end(FeatureFrameContext context, List<ItemFeatureRenderer.Submit> submits, CallbackInfo ci) {
        if (this.frame7$meshes) {
            ItemMeshes.flush((Instanced.Group) (Object) this.currentGroup);
        }
    }
}
