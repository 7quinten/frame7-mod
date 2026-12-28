package q.frame7.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.layers.EquipmentLayerRenderer;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import q.frame7.ArmorPixels;
import q.frame7.PlayerBoxes;
import q.frame7.RenderCache;

@Mixin(EquipmentLayerRenderer.class)
public abstract class EquipmentLayerRendererMixin {
    @Inject(
        method = "renderLayers(Lnet/minecraft/client/resources/model/EquipmentClientInfo$LayerType;Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lnet/minecraft/world/item/ItemStack;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/resources/Identifier;II)V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/resources/model/EquipmentClientInfo;getLayers(Lnet/minecraft/client/resources/model/EquipmentClientInfo$LayerType;)Ljava/util/List;")
    )
    private void frame7$remember(
        CallbackInfo ci,
        @Local(argsOnly = true) EquipmentClientInfo.LayerType type,
        @Local(argsOnly = true) Model<?> model,
        @Local(argsOnly = true) Object state,
        @Local(argsOnly = true) ItemStack stack,
        @Local EquipmentClientInfo info
    ) {
        if (RenderCache.enabled && model instanceof PlayerModel player && state instanceof PlayerBoxes.Wearer wearer) {
            boolean trimmed = type != EquipmentClientInfo.LayerType.HUMANOID_BABY;
            wearer.frame7$wear(player, ArmorPixels.find(info, type, trimmed ? stack.get(DataComponents.TRIM) : null));
        }
    }
}
