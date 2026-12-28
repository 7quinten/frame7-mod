package q.frame7.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.feature.TextFeatureRenderer;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import q.frame7.SavedText;

@Mixin(TextFeatureRenderer.class)
public abstract class TextFeatureRendererMixin {
    @WrapOperation(
        method = "renderText",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/Font;prepareText(Lnet/minecraft/util/FormattedCharSequence;FFIZZI)Lnet/minecraft/client/gui/Font$PreparedText;",
            ordinal = 0
        )
    )
    private static Font.PreparedText frame7$savedLayout(
        Font font, FormattedCharSequence text, float x, float y, int color, boolean shadow, boolean includeEmpty, int background, Operation<Font.PreparedText> original
    ) {
        Font.PreparedText saved = text instanceof SavedText name && !includeEmpty ? name.layout(font, x, y, color, shadow, background) : null;
        return saved != null ? saved : original.call(font, text, x, y, color, shadow, includeEmpty, background);
    }
}
