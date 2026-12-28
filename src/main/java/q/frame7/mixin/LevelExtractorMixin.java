package q.frame7.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import q.frame7.EmptyDisplays;
import q.frame7.Keyframes;
import q.frame7.OwnPlayer;
import q.frame7.Retained;
import q.frame7.Seen;

@Mixin(LevelExtractor.class)
public abstract class LevelExtractorMixin {
    @Shadow
    @Final
    private Minecraft minecraft;

    @Inject(method = "extractVisibleEntities", at = @At("HEAD"))
    private void frame7$beginFrame(Camera camera, Frustum frustum, DeltaTracker deltaTracker, LevelRenderState output, CallbackInfo ci) {
        Seen.Frame.number++;
        Seen.Frame.frustum = frustum;
        Retained.beginFrame(this.minecraft, camera, output);
        Keyframes.beginFrame(this.minecraft, camera, deltaTracker);
    }

    @WrapOperation(
        method = "extractVisibleEntities",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/extract/LevelExtractor;isEntityVisible(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/culling/Frustum;DDDFJ)Z"
        )
    )
    private boolean frame7$skipDrawn(
        LevelExtractor self, Entity entity, Frustum frustum, double camX, double camY, double camZ, float partialTicks, long fade, Operation<Boolean> original
    ) {
        if (Retained.isDrawn(entity) || EmptyDisplays.contains(this.minecraft, entity)) {
            return false;
        }

        boolean visible = original.call(self, entity, frustum, camX, camY, camZ, partialTicks, fade);
        ((Seen) entity).frame7$seen(Seen.Frame.number << 1 | (visible ? 1L : 0L));
        return visible && !Keyframes.take(entity, camX, camY, camZ);
    }

    @WrapOperation(
        method = "extractVisibleEntities",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/extract/LevelExtractor;extractEntity(Lnet/minecraft/world/entity/Entity;F)Lnet/minecraft/client/renderer/entity/state/EntityRenderState;"
        )
    )
    private EntityRenderState frame7$offer(LevelExtractor self, Entity entity, float partialTicks, Operation<EntityRenderState> original) {
        Retained.offer(entity);
        return original.call(self, entity, partialTicks);
    }

    @WrapOperation(
        method = "extractPlayerState",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/extract/LevelExtractor;extractEntity(Lnet/minecraft/world/entity/Entity;F)Lnet/minecraft/client/renderer/entity/state/EntityRenderState;"
        )
    )
    private EntityRenderState frame7$onlyWhatHandsNeed(
        LevelExtractor self, Entity player, float partialTicks, Operation<EntityRenderState> original, @Local(argsOnly = true) Camera camera
    ) {
        EntityRenderState state = OwnPlayer.read(player, camera, partialTicks);
        if (state == null) {
            return original.call(self, player, partialTicks);
        }

        OwnPlayer.check(state, () -> original.call(self, player, partialTicks));
        return state;
    }

    @Inject(method = "allChanged", at = @At("HEAD"))
    private void frame7$startOver(CallbackInfo ci) {
        Retained.clear();
        Keyframes.clear();
    }
}
