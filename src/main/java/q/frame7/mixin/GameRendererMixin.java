package q.frame7.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.util.List;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.state.GameRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import org.joml.Vector4fc;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import q.frame7.FullScreen;
import q.frame7.HudPicture;
import q.frame7.Instanced;
import q.frame7.TabPicture;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Shadow
    @Final
    private GameRenderState gameRenderState;
    @Shadow
    @Final
    private List<PostChain> appliedPostEffects;

    @WrapOperation(
        method = "render",
        at = @At(
            value = "INVOKE",
            target = "Lcom/mojang/renderpearl/api/commands/CommandEncoder;clearColorAndDepthTextures(Lcom/mojang/renderpearl/api/textures/GpuTexture;Lorg/joml/Vector4fc;Lcom/mojang/renderpearl/api/textures/GpuTexture;D)V"
        )
    )
    private void frame7$wipeOnce(CommandEncoder encoder, GpuTexture color, Vector4fc clearColor, GpuTexture depth, double clearDepth, Operation<Void> original) {
        if (!this.gameRenderState.shouldRenderLevel || !FullScreen.canSkip()) {
            original.call(encoder, color, clearColor, depth, clearDepth);
        }
    }

    @WrapOperation(
        method = "render",
        at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/api/commands/CommandEncoder;clearDepthTexture(Lcom/mojang/renderpearl/api/textures/GpuTexture;D)V")
    )
    private void frame7$wipeIfNeeded(CommandEncoder encoder, GpuTexture depth, double clearDepth, Operation<Void> original) {
        FullScreen.wipeOwed = FullScreen.lazyWipe && FullScreen.canSkip();
        if (!FullScreen.wipeOwed) {
            original.call(encoder, depth, clearDepth);
        }
    }

    @ModifyArg(
        method = "renderLevel",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;render3dHud(Lnet/minecraft/client/renderer/state/level/CameraRenderState;Lnet/minecraft/client/renderer/state/level/PlayerRenderState;Lnet/minecraft/client/renderer/state/OptionsRenderState;Z)V"
        ),
        index = 3
    )
    private boolean frame7$depthOfHand(boolean required) {
        return required && (!this.appliedPostEffects.isEmpty() || !FullScreen.canSkip());
    }

    @WrapMethod(method = "renderItemInHand")
    private void frame7$hands(CameraRenderState camera, PlayerRenderState player, GpuTextureView depth, Operation<Void> original) {
        Instanced.drawingHands = true;
        try {
            original.call(camera, player, depth);
        } finally {
            Instanced.drawingHands = false;
        }
    }

    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/render/GuiRenderer;render()V"))
    private void frame7$drawPictures(CallbackInfo ci) {
        TabPicture.draw((GameRenderer) (Object) this);
        HudPicture.draw((GameRenderer) (Object) this);
    }
}
