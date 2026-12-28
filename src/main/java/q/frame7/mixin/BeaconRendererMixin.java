package q.frame7.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import q.frame7.BeaconBeams;
import q.frame7.RenderCache;

@Mixin(BeaconRenderer.class)
public abstract class BeaconRendererMixin {
    @ModifyReturnValue(method = "shouldRender", at = @At("RETURN"))
    private boolean frame7$inView(boolean original, BlockEntity blockEntity, Vec3 camera) {
        return original && (!RenderCache.enabled || BeaconBeams.inView(blockEntity, camera));
    }
}
