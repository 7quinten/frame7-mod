package q.frame7.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.gizmos.CuboidGizmo;
import net.minecraft.gizmos.GizmoPrimitives;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import q.frame7.LineList;

@Mixin(CuboidGizmo.class)
public abstract class CuboidGizmoMixin {
    @Shadow
    @Final
    private AABB aabb;
    @Shadow
    @Final
    private GizmoStyle style;
    @Shadow
    @Final
    private boolean coloredCornerStroke;

    @WrapMethod(method = "emit")
    private void frame7$addEdges(GizmoPrimitives primitives, float alphaMultiplier, Operation<Void> original) {
        if (primitives instanceof LineList.Holder holder && this.style.hasStroke() && !this.style.hasFill() && !this.coloredCornerStroke) {
            int color = this.style.multipliedStroke(alphaMultiplier);
            LineList lines = holder.frame7$lines(color);
            if (lines != null) {
                lines.box(this.aabb, color, this.style.strokeWidth());
                return;
            }
        }

        original.call(primitives, alphaMultiplier);
    }
}
