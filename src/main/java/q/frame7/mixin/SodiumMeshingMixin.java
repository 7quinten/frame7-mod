package q.frame7.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.BlockRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.tasks.ChunkBuilderMeshingTask;
import net.caffeinemc.mods.sodium.client.world.LevelSlice;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import q.frame7.MergedFaces;
import q.frame7.StaticBlocks;
import q.frame7.StaticModel;

@Mixin(value = ChunkBuilderMeshingTask.class, remap = false)
public abstract class SodiumMeshingMixin {
    private static final String EXECUTE = "execute(Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/ChunkBuildContext;Lnet/caffeinemc/mods/sodium/client/util/task/CancellationToken;)Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/ChunkBuildOutput;";

    @WrapOperation(
        method = EXECUTE,
        at = @At(
            value = "INVOKE",
            target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/pipeline/BlockRenderer;renderModel(Lnet/minecraft/client/renderer/block/dispatch/BlockStateModel;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;)V"
        )
    )
    private void frame7$drawAsTerrain(
        BlockRenderer renderer,
        BlockStateModel model,
        BlockState state,
        BlockPos pos,
        BlockPos origin,
        Operation<Void> original,
        @Local LevelSlice slice,
        @Share("drawn") LocalRef<BlockEntity> drawn
    ) {
        if (MergedFaces.ON && state.getBlock() instanceof LeavesBlock
            && !state.hasOffsetFunction() && !((SodiumLeavesAccessor) renderer).frame7$cutoutLeaves()) {
            MergedFaces.leaf(model, origin);
        }
        if (state.hasBlockEntity() && StaticBlocks.isCandidate(state)) {
            BlockEntity blockEntity = slice.getBlockEntity(pos);
            StaticModel staticModel = StaticBlocks.modelFor(state, pos, blockEntity);
            if (staticModel != null) {
                drawn.set(blockEntity);
                original.call(renderer, staticModel, state, pos, origin);
                return;
            }
        }

        original.call(renderer, model, state, pos, origin);
    }

    @WrapOperation(
        method = EXECUTE,
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/blockentity/BlockEntityRenderDispatcher;getRenderer(Lnet/minecraft/world/level/block/entity/BlockEntity;)Lnet/minecraft/client/renderer/blockentity/BlockEntityRenderer;"
        )
    )
    private @Nullable BlockEntityRenderer<?, ?> frame7$skipDrawn(
        BlockEntityRenderDispatcher dispatcher,
        BlockEntity blockEntity,
        Operation<BlockEntityRenderer<?, ?>> original,
        @Share("drawn") LocalRef<BlockEntity> drawn
    ) {
        return drawn.get() == blockEntity ? null : original.call(dispatcher, blockEntity);
    }
}
