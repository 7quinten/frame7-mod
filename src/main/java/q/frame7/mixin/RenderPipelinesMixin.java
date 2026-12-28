package q.frame7.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import java.util.List;
import net.minecraft.client.renderer.RenderPipelines;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import q.frame7.Instanced;

@Mixin(RenderPipelines.class)
public abstract class RenderPipelinesMixin {
    @ModifyReturnValue(method = "optionalPipelines", at = @At("RETURN"))
    private static List<RenderPipeline> frame7$addOwn(List<RenderPipeline> optional) {
        return Instanced.withDerived(optional);
    }
}
