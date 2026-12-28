package q.frame7.mixin;

import net.caffeinemc.mods.sodium.client.render.chunk.lists.AbstractSectionVisitor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = AbstractSectionVisitor.class, remap = false)
public interface SodiumVisitorAccessor {
    @Accessor("baseOffsetX")
    int frame7$x();

    @Accessor("baseOffsetY")
    int frame7$y();

    @Accessor("baseOffsetZ")
    int frame7$z();
}
