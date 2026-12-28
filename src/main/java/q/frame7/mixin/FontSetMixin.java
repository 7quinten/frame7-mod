package q.frame7.mixin;

import net.minecraft.client.gui.font.FontSet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import q.frame7.HudPicture;
import q.frame7.SavedText;
import q.frame7.TabPicture;

@Mixin(FontSet.class)
public abstract class FontSetMixin {
    @Inject(method = {"resetTextures", "close"}, at = @At("HEAD"))
    private void frame7$onLettersGone(CallbackInfo ci) {
        SavedText.fontsChanged();
        TabPicture.forget();
        HudPicture.forget();
    }
}
