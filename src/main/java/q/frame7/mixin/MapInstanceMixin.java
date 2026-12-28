package q.frame7.mixin;

import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import q.frame7.MapAtlas;

@Mixin(targets = "net.minecraft.client.resources.MapTextureManager$MapInstance")
public abstract class MapInstanceMixin implements MapAtlas.Source {
    @Shadow
    @Final
    private DynamicTexture texture;
    @Shadow
    @Final
    private Identifier location;

    @Shadow
    private void updateTextureIfNeeded() {
    }

    @Override
    public void frame7$bringUpToDate() {
        this.updateTextureIfNeeded();
    }

    @Inject(
        method = "updateTextureIfNeeded",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/texture/DynamicTexture;upload()V", shift = At.Shift.AFTER)
    )
    private void frame7$onUpload(CallbackInfo ci) {
        MapAtlas.uploaded(this.location, this.texture);
    }

    @Inject(method = "forceUpload", at = @At("TAIL"))
    private void frame7$onNewColors(CallbackInfo ci) {
        MapAtlas.outdated(this.location, this);
    }

    @Inject(method = "close", at = @At("HEAD"))
    private void frame7$onClose(CallbackInfo ci) {
        MapAtlas.closed(this);
    }
}
