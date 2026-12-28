package q.frame7.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import q.frame7.NameHolder;
import q.frame7.SavedText;

@Mixin(EntityRenderer.class)
public abstract class EntityRendererMixin {
    private static final String EXTRACT = "extractNameTags(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/entity/state/EntityRenderState;FDD)V";

    @WrapOperation(
        method = EXTRACT,
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/EntityRenderer;getNameTag(Lnet/minecraft/world/entity/Entity;)Lnet/minecraft/network/chat/Component;"
        )
    )
    private @Nullable Component frame7$sameName(EntityRenderer<?, ?> renderer, Entity entity, Operation<Component> original) {
        NameHolder holder = (NameHolder) entity;
        if (SavedText.isCurrent(entity, holder.frame7$nameVersion())) {
            return SavedText.again(holder.frame7$name());
        }

        long version = SavedText.version();
        Component result = SavedText.sameOrNew(holder.frame7$name(), original.call(renderer, entity));
        holder.frame7$name(result, version);
        return result;
    }

    @WrapOperation(
        method = EXTRACT,
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;belowNameDisplay()Lnet/minecraft/network/chat/Component;")
    )
    private @Nullable Component frame7$sameScore(Entity entity, Operation<Component> original) {
        NameHolder holder = (NameHolder) entity;
        if (SavedText.isCurrent(entity, holder.frame7$scoreVersion())) {
            return SavedText.again(holder.frame7$score());
        }

        long version = SavedText.version();
        Component result = SavedText.sameOrNew(holder.frame7$score(), original.call(entity));
        holder.frame7$score(result, version);
        return result;
    }
}
