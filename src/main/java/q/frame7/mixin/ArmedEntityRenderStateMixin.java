package q.frame7.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import q.frame7.Gear;
import q.frame7.RenderCache;

@Mixin(ArmedEntityRenderState.class)
public abstract class ArmedEntityRenderStateMixin {
    @WrapOperation(
        method = "extractArmedEntityRenderState",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/item/ItemModelResolver;updateForLiving(Lnet/minecraft/client/renderer/item/ItemStackRenderState;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;Lnet/minecraft/world/entity/LivingEntity;)V"
        )
    )
    private static void frame7$sameItem(
        ItemModelResolver resolver,
        ItemStackRenderState to,
        ItemStack item,
        ItemDisplayContext hand,
        LivingEntity entity,
        Operation<Void> original,
        @Local(argsOnly = true) ArmedEntityRenderState state
    ) {
        if (!RenderCache.enabled || !(entity instanceof Gear.Holder holder) || entity instanceof LocalPlayer) {
            original.call(resolver, to, item, hand, entity);
            return;
        }

        ItemStackRenderState held = holder.frame7$gear().held(hand).read(item, entity, output -> original.call(resolver, output, item, hand, entity));
        if (hand == ItemDisplayContext.THIRD_PERSON_LEFT_HAND) {
            state.leftHandItemState = held;
        } else {
            state.rightHandItemState = held;
        }
    }
}
