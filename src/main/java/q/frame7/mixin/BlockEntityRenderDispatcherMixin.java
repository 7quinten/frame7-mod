package q.frame7.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import q.frame7.CachedState;
import q.frame7.RenderCache;
import q.frame7.Retained;

@Mixin(BlockEntityRenderDispatcher.class)
public abstract class BlockEntityRenderDispatcherMixin {
    @Unique
    private boolean frame7$reused;

    @WrapOperation(
        method = "tryExtractRenderState",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/blockentity/BlockEntityRenderer;createRenderState()Lnet/minecraft/client/renderer/blockentity/state/BlockEntityRenderState;"
        )
    )
    private BlockEntityRenderState frame7$reuseState(
        BlockEntityRenderer<?, ?> renderer,
        Operation<BlockEntityRenderState> original,
        @Local(argsOnly = true) BlockEntity blockEntity,
        @Local(argsOnly = true) ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress
    ) {
        BlockEntityRenderState cached = RenderCache.enabled && RenderCache.blockStates && breakProgress == null ? ((CachedState) blockEntity).frame7$get() : null;
        this.frame7$reused = cached != null;
        return cached != null ? cached : original.call(renderer);
    }

    @WrapOperation(
        method = "tryExtractRenderState",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/blockentity/BlockEntityRenderer;extractRenderState(Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/client/renderer/blockentity/state/BlockEntityRenderState;FLnet/minecraft/world/phys/Vec3;Lnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;)V"
        )
    )
    private void frame7$extractOncePerTick(
        BlockEntityRenderer<?, ?> renderer,
        BlockEntity blockEntity,
        BlockEntityRenderState state,
        float partialTicks,
        Vec3 cameraPosition,
        ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress,
        Operation<Void> original
    ) {
        if (breakProgress == null) {
            Retained.offer(blockEntity);
        }

        if (this.frame7$reused) {
            return;
        }

        original.call(renderer, blockEntity, state, partialTicks, cameraPosition, breakProgress);
        if (RenderCache.enabled && RenderCache.blockStates && breakProgress == null && RenderCache.isCacheable(renderer, state, partialTicks)) {
            ((CachedState) blockEntity).frame7$store(state);
        }
    }
}
