package q.frame7.mixin;

import java.util.Collection;
import net.caffeinemc.mods.sodium.client.render.chunk.UniformBufferManager;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.BuilderTaskOutput;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegionManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import q.frame7.HiddenTerrain;

@Mixin(value = RenderRegionManager.class, remap = false)
public abstract class SodiumRegionManagerMixin {
    @Inject(
        method = "uploadResults(Lnet/caffeinemc/mods/sodium/client/render/chunk/region/RenderRegion;Ljava/util/Collection;Lnet/caffeinemc/mods/sodium/client/render/chunk/UniformBufferManager;)V",
        at = @At("HEAD")
    )
    private void frame7$newMeshes(RenderRegion region, Collection<BuilderTaskOutput> results, UniformBufferManager uniforms, CallbackInfo ci) {
        HiddenTerrain.newMeshes(region, results);
    }
}
