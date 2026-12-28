package q.frame7.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.renderpearl.api.commands.RenderPass;
import java.util.List;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.feature.RenderTypeFeatureRenderer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import q.frame7.Instanced;
import q.frame7.RetainedFrame;

@Mixin(RenderTypeFeatureRenderer.class)
public abstract class RenderTypeFeatureRendererMixin implements RetainedFrame.Refreshable {
    @Shadow
    @Final
    private List<?> groups;

    @Override
    public void frame7$refresh() {
        for (Object group : this.groups) {
            ((RetainedFrame.Refreshable) group).frame7$refresh();
        }
    }

    @WrapOperation(
        method = "executeGroup",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/StagedVertexBuffer;getExecuteInfo(Lnet/minecraft/client/renderer/StagedVertexBuffer$Draw;)Lnet/minecraft/client/renderer/StagedVertexBuffer$ExecuteInfo;"
        )
    )
    private StagedVertexBuffer.ExecuteInfo frame7$drawOwn(
        StagedVertexBuffer buffer, StagedVertexBuffer.Draw draw, Operation<StagedVertexBuffer.ExecuteInfo> original, @Local(argsOnly = true) RenderPass renderPass
    ) {
        StagedVertexBuffer.ExecuteInfo info = original.call(buffer, draw);
        Instanced.Drawing drawing = ((Instanced.Holder) draw).frame7$drawing();
        if (drawing == null || info == null) {
            return info;
        }

        drawing.draw(renderPass, info);
        return null;
    }
}
