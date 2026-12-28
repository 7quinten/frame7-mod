package q.frame7.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.GuiRenderer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import q.frame7.FullScreen;
import q.frame7.GuiPicture;

@Mixin(GuiRenderer.class)
public abstract class GuiRendererMixin {
    @Shadow
    @Final
    private List<GuiRenderer.Draw> draws;

    @ModifyExpressionValue(
        method = "draw",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;mainRenderTarget()Lcom/mojang/blaze3d/pipeline/RenderTarget;")
    )
    private RenderTarget frame7$drawIntoPicture(RenderTarget screen) {
        return GuiPicture.target(screen);
    }

    @Inject(method = "draw", at = @At("HEAD"))
    private void frame7$wipeForDepth(CallbackInfo ci) {
        if (!FullScreen.wipeOwed) {
            return;
        }

        for (GuiRenderer.Draw draw : this.draws) {
            if (draw.pipeline().getDepthStencilState() != null) {
                FullScreen.wipeOwed = false;
                RenderSystem.getDevice().createCommandEncoder().clearDepthTexture(Minecraft.getInstance().gameRenderer.mainRenderTarget().getDepthTexture(), 0.0);
                return;
            }
        }
    }
}
