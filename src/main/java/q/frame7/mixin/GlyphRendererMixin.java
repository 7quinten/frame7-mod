package q.frame7.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.feature.TextFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import q.frame7.LetterMesh;
import q.frame7.RenderCache;

@Mixin(targets = "net.minecraft.client.renderer.feature.TextFeatureRenderer$GlyphRenderer")
public abstract class GlyphRendererMixin implements LetterMesh.Writer {
    @Shadow
    @Final
    TextFeatureRenderer this$0;
    @Shadow
    @Final
    private Matrix4f pose;
    @Shadow
    private int lightCoords;
    @Shadow
    private Font.DisplayMode displayMode;
    @Unique
    private @Nullable RenderType frame7$lastType;
    @Unique
    private @Nullable VertexConsumer frame7$lastBuilder;

    @WrapOperation(
        method = "acceptRenderable",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/feature/TextFeatureRenderer;getVertexBuilder(Lnet/minecraft/client/renderer/rendertype/RenderType;)Lcom/mojang/blaze3d/vertex/VertexConsumer;"
        )
    )
    private VertexConsumer frame7$sameBuffer(TextFeatureRenderer renderer, RenderType type, Operation<VertexConsumer> original) {
        if (this.frame7$lastBuilder == null || this.frame7$lastType != type || !RenderCache.enabled || !type.canConsolidateConsecutiveGeometry()) {
            this.frame7$lastBuilder = original.call(renderer, type);
            this.frame7$lastType = type;
        }

        return this.frame7$lastBuilder;
    }

    @Override
    public VertexConsumer frame7$buffer(RenderType type) {
        if (this.frame7$lastBuilder == null || this.frame7$lastType != type || !type.canConsolidateConsecutiveGeometry()) {
            this.frame7$lastBuilder = this.this$0.getVertexBuilder(type);
            this.frame7$lastType = type;
        }

        return this.frame7$lastBuilder;
    }

    @Override
    public Matrix4fc frame7$pose() {
        return this.pose;
    }

    @Override
    public int frame7$light() {
        return this.lightCoords;
    }

    @Override
    public Font.DisplayMode frame7$mode() {
        return this.displayMode;
    }
}
