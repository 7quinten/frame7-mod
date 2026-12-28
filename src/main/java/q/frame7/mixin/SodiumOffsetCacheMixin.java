package q.frame7.mixin;

import java.util.Map;
import java.util.function.Function;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import q.frame7.RenderCache;

@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.vertex.VertexFormatOffsetCache", remap = false)
public abstract class SodiumOffsetCacheMixin {
    @Unique
    private record Last(Object format, Object offsets) {
    }

    @Unique
    private Last frame7$last;

    @Redirect(
        method = "getCachedOffsets",
        at = @At(value = "INVOKE", target = "Ljava/util/Map;computeIfAbsent(Ljava/lang/Object;Ljava/util/function/Function;)Ljava/lang/Object;"),
        require = 0
    )
    private Object frame7$lastFormat(Map<Object, Object> map, Object format, Function<Object, Object> compute) {
        Last last = this.frame7$last;
        if (last != null && last.format == format && RenderCache.enabled) {
            return last.offsets;
        }

        Object offsets = map.computeIfAbsent(format, compute);
        this.frame7$last = new Last(format, offsets);
        return offsets;
    }
}
