package q.frame7.mixin;

import net.caffeinemc.mods.sodium.client.render.chunk.tree.Tree;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = Tree.class, remap = false)
public interface SodiumTreeAccessor {
    @Accessor("tree")
    long[] frame7$bits();
}
