package q.frame7.mixin;

import com.mojang.renderpearl.api.vertex.VertexFormat;
import com.mojang.renderpearl.api.vertex.VertexFormatElement;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import java.util.Map;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(VertexFormat.class)
public abstract class VertexFormatMixin {
    @Shadow
    @Final
    @Mutable
    private Map<String, VertexFormatElement> elements;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void frame7$lookUpByHash(CallbackInfo ci) {
        this.elements = new Object2ObjectOpenHashMap<>(this.elements, 0.5F);
    }
}
