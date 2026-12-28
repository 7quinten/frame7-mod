package q.frame7.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.debug.EntityHitboxDebugRenderer;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import q.frame7.RenderCache;
import q.frame7.Seen;

@Mixin(EntityHitboxDebugRenderer.class)
public abstract class EntityHitboxDebugRendererMixin {
    @WrapOperation(
        method = "emitGizmos",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/extract/LevelExtractor;isEntityVisible(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/culling/Frustum;DDDFJ)Z"
        )
    )
    private boolean frame7$askOnce(
        LevelExtractor self, Entity entity, Frustum frustum, double camX, double camY, double camZ, float partialTicks, long fade, Operation<Boolean> original
    ) {
        long seen = ((Seen) entity).frame7$seen();
        return RenderCache.enabled && seen >> 1 == Seen.Frame.number && frustum == Seen.Frame.frustum
            ? (seen & 1L) != 0L
            : original.call(self, entity, frustum, camX, camY, camZ, partialTicks, fade);
    }
}
