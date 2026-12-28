package q.frame7.mixin;

import net.caffeinemc.mods.sodium.client.render.chunk.tree.BaseMultiForest;
import net.caffeinemc.mods.sodium.client.render.chunk.tree.Tree;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = BaseMultiForest.class, remap = false)
public interface SodiumMultiForestAccessor {
    @Accessor("trees")
    Tree[] frame7$trees();
}
