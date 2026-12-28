package q.frame7.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import q.frame7.Gear;
import q.frame7.RenderCache;

@Mixin(HumanoidMobRenderer.class)
public abstract class HumanoidMobRendererMixin {
    @WrapMethod(method = "getEquipmentIfRenderable")
    private static ItemStack frame7$sameArmor(LivingEntity entity, EquipmentSlot slot, Operation<ItemStack> original) {
        if (!RenderCache.enabled || !(entity instanceof Gear.Holder holder) || slot.getType() != EquipmentSlot.Type.HUMANOID_ARMOR) {
            return original.call(entity, slot);
        }

        Gear gear = holder.frame7$gear();
        ItemStack now = entity.getItemBySlot(slot);
        ItemStack copy = gear.worn(slot.getIndex(), now);
        if (copy == null) {
            copy = original.call(entity, slot);
            gear.wear(slot.getIndex(), now, copy);
        }

        return copy;
    }
}
