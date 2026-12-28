package q.frame7.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.renderer.gizmos.DrawableGizmoPrimitives;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import q.frame7.LineList;
import q.frame7.RenderCache;

@Mixin(DrawableGizmoPrimitives.class)
public abstract class DrawableGizmoPrimitivesMixin implements LineList.Holder {
    @Shadow
    @Final
    @Mutable
    private DrawableGizmoPrimitives.Group opaque;
    @Shadow
    @Final
    @Mutable
    private DrawableGizmoPrimitives.Group translucent;
    @Shadow
    private boolean isEmpty;

    @Shadow
    private DrawableGizmoPrimitives.Group getGroup(int color) {
        throw new AssertionError();
    }

    @Inject(method = "<init>", at = @At("TAIL"))
    private void frame7$useLineLists(CallbackInfo ci) {
        if (RenderCache.enabled) {
            this.opaque = LineList.group(true);
            this.translucent = LineList.group(false);
        }
    }

    @WrapMethod(method = "addLine")
    private void frame7$addLine(Vec3 start, Vec3 end, int color, float width, Operation<Void> original) {
        LineList lines = this.frame7$lines(color);
        if (lines != null) {
            lines.line(start, end, color, width);
        } else {
            original.call(start, end, color, width);
        }
    }

    @Override
    public @Nullable LineList frame7$lines(int color) {
        if (this.getGroup(color).lines() instanceof LineList lines) {
            this.isEmpty = false;
            return lines;
        }

        return null;
    }
}
