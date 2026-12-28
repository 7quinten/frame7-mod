package q.frame7.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "net.minecraft.client.renderer.state.level.QuadParticleRenderState$Storage")
public interface QuadParticleStorageAccessor {
    @Accessor("floatValues")
    float[] frame7$floats();

    @Accessor("intValues")
    int[] frame7$ints();

    @Accessor("currentParticleIndex")
    int frame7$count();
}
