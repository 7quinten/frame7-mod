package q.frame7.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.BufferBuilder;
import java.util.List;
import net.minecraft.client.renderer.feature.GizmoFeatureRenderer;
import net.minecraft.client.renderer.feature.RenderTypeFeatureRenderer;
import net.minecraft.client.renderer.gizmos.DrawableGizmoPrimitives;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.joml.Matrix4fc;
import org.spongepowered.asm.mixin.Mixin;
import q.frame7.LineList;
import q.frame7.RenderCache;

@Mixin(GizmoFeatureRenderer.class)
public abstract class GizmoFeatureRendererMixin extends RenderTypeFeatureRenderer<GizmoFeatureRenderer.Submit> {
    @WrapMethod(method = "buildLines")
    private void frame7$writeAtOnce(
        List<DrawableGizmoPrimitives.Line> lines, CameraRenderState camera, Matrix4fc modelViewMatrix, boolean opaque, Operation<Void> original
    ) {
        if (RenderCache.enabled
            && lines instanceof LineList list
            && !list.isEmpty()
            && this.getVertexBuilder(opaque ? RenderTypes.lines() : RenderTypes.linesTranslucentNoDepthWrite()) instanceof BufferBuilder builder
            && LineList.canWriteTo(builder)) {
            list.write(builder, camera.pos, modelViewMatrix);
        } else {
            original.call(lines, camera, modelViewMatrix, opaque);
        }
    }
}
