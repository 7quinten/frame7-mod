package q.frame7.mixin;

import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.ChunkBuildContext;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.ChunkBuildOutput;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.tasks.ChunkBuilderMeshingTask;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.tasks.ChunkBuilderTask;
import net.caffeinemc.mods.sodium.client.util.task.CancellationToken;
import org.joml.Vector3dc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import q.frame7.MergedFaces;

@Mixin(value = ChunkBuilderMeshingTask.class, remap = false)
public abstract class SodiumMergeTaskMixin {
    private static final String EXECUTE = "execute(Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/ChunkBuildContext;Lnet/caffeinemc/mods/sodium/client/util/task/CancellationToken;)Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/ChunkBuildOutput;";

    @Inject(method = EXECUTE, at = @At("HEAD"))
    private void frame7$begin(ChunkBuildContext context, CancellationToken token, CallbackInfoReturnable<ChunkBuildOutput> cir) {
        if (!MergedFaces.on()) {
            return;
        }

        ChunkBuilderTask<?> task = (ChunkBuilderTask<?>) (Object) this;
        RenderSection section = task.getRenderSection();
        Vector3dc camera = task.getAbsoluteCameraPos();
        MergedFaces.begin(context, section.getChunkX(), section.getChunkY(), section.getChunkZ(), camera.x(), camera.y(), camera.z());
    }

    @Inject(method = EXECUTE, at = @At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/pipeline/BlockRenderer;release()V"))
    private void frame7$flush(ChunkBuildContext context, CancellationToken token, CallbackInfoReturnable<ChunkBuildOutput> cir) {
        MergedFaces.flush();
    }

    @Inject(method = EXECUTE, at = @At("RETURN"))
    private void frame7$end(ChunkBuildContext context, CancellationToken token, CallbackInfoReturnable<ChunkBuildOutput> cir) {
        if (MergedFaces.on()) {
            MergedFaces.end(cir.getReturnValue());
        }
    }
}
