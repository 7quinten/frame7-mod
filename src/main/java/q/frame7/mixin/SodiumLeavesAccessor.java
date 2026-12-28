package q.frame7.mixin;

import net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.BlockRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = BlockRenderer.class, remap = false)
public interface SodiumLeavesAccessor {
    @Accessor("cutoutLeaves")
    boolean frame7$cutoutLeaves();
}
