package q.frame7.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemDisplayContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import q.frame7.ItemMeshes;
import q.frame7.SavedText;

@Mixin(SubmitNodeCollection.class)
public abstract class SubmitNodeCollectionMixin {
    @WrapOperation(
        method = "submitNameTag",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Font;width(Lnet/minecraft/network/chat/FormattedText;)I")
    )
    private int frame7$savedWidth(Font font, FormattedText name, Operation<Integer> original) {
        SavedText saved = name instanceof Component component ? SavedText.of(font, component) : null;
        return saved != null ? saved.width() : original.call(font, name);
    }

    @WrapOperation(
        method = "submitNameTag",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/network/chat/Component;getVisualOrderText()Lnet/minecraft/util/FormattedCharSequence;")
    )
    private FormattedCharSequence frame7$savedOrder(Component name, Operation<FormattedCharSequence> original) {
        SavedText saved = SavedText.of(Minecraft.getInstance().font, name);
        return saved != null ? saved : original.call(name);
    }

    @Inject(method = "submitItem", at = @At("HEAD"))
    private void frame7$findMixedItems(
        PoseStack pose,
        ItemDisplayContext displayContext,
        int lightCoords,
        int overlayCoords,
        int outlineColor,
        int[] tintLayers,
        ItemQuads quads,
        ItemStackRenderState.FoilType foilType,
        CallbackInfo ci
    ) {
        if (!quads.translucent().isEmpty() && !quads.solid().isEmpty()) {
            ItemMeshes.keepNormal(quads.solid());
        }
    }
}
