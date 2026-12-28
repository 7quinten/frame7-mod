package q.frame7.mixin;

import java.util.Map;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.ChunkBuildOutput;
import net.caffeinemc.mods.sodium.client.render.chunk.data.BuiltSectionMeshParts;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import q.frame7.HiddenTerrain;
import q.frame7.MergedFaces;

@Mixin(value = ChunkBuildOutput.class, remap = false)
public abstract class SodiumBuildOutputMixin implements HiddenTerrain.Bounded {
    @Shadow
    @Final
    public Map<TerrainRenderPass, BuiltSectionMeshParts> meshes;
    @Unique
    private int frame7$bounds, frame7$solidBounds, frame7$cutoutBounds;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void frame7$measure(CallbackInfo ci) {
        int[] bounds = HiddenTerrain.bounds(this.meshes);
        this.frame7$bounds = bounds[0];
        this.frame7$solidBounds = bounds[1];
        this.frame7$cutoutBounds = bounds[2];
    }

    @Override
    public int frame7$bounds() {
        return this.frame7$bounds;
    }

    @Override
    public int frame7$solidBounds() {
        return this.frame7$solidBounds;
    }

    @Override
    public int frame7$cutoutBounds() {
        return this.frame7$cutoutBounds;
    }

    @Inject(method = "destroy", at = @At("HEAD"))
    private void frame7$dropped(CallbackInfo ci) {
        if (MergedFaces.on()) {
            MergedFaces.dropped(this);
        }
    }
}
