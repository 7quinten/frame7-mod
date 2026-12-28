package q.frame7.mixin;

import net.caffeinemc.mods.sodium.client.render.chunk.tree.BaseBiForest;
import net.caffeinemc.mods.sodium.client.render.chunk.tree.Tree;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = BaseBiForest.class, remap = false)
public interface SodiumBiForestAccessor {
    @Accessor("mainTree")
    Tree frame7$main();

    @Accessor("secondaryTree")
    Tree frame7$secondary();
}
