package q.frame7.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.client.renderer.state.level.QuadParticleRenderState;
import net.minecraft.client.particle.SingleQuadParticle;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import q.frame7.ParticleQuads;
import q.frame7.RenderCache;

@Mixin(QuadParticleRenderState.class)
public abstract class QuadParticleRenderStateMixin {
    @Shadow
    @Final
    private Map<SingleQuadParticle.Layer, ?> particles;

    @Shadow
    protected abstract void renderRotatedQuad(com.mojang.blaze3d.vertex.VertexConsumer builder, float x, float y, float z, float xRot, float yRot, float zRot, float wRot,
        float scale, float u0, float u1, float v0, float v1, int color, int lightCoords);

    @Unique
    private Object frame7$layer;
    @Unique
    private Object frame7$storage;

    @WrapOperation(
        method = "add",
        at = @At(value = "INVOKE", target = "Ljava/util/Map;computeIfAbsent(Ljava/lang/Object;Ljava/util/function/Function;)Ljava/lang/Object;")
    )
    private Object frame7$sameLayer(Map<Object, Object> particles, Object layer, Function<Object, Object> create, Operation<Object> original) {
        if (layer == this.frame7$layer && RenderCache.enabled) {
            return this.frame7$storage;
        }

        Object storage = original.call(particles, layer, create);
        this.frame7$layer = layer;
        this.frame7$storage = storage;
        return storage;
    }

    @WrapMethod(method = "renderRotatedQuad")
    private void frame7$corners(com.mojang.blaze3d.vertex.VertexConsumer builder, float x, float y, float z, float xRot, float yRot, float zRot, float wRot, float scale,
        float u0, float u1, float v0, float v1, int color, int light, Operation<Void> original) {
        if (!ParticleQuads.write(builder, x, y, z, xRot, yRot, zRot, wRot, scale, u0, u1, v0, v1, color, light)) {
            original.call(builder, x, y, z, xRot, yRot, zRot, wRot, scale, u0, u1, v0, v1, color, light);
        }
    }

    @WrapMethod(method = "buildLayer")
    private void frame7$allAtOnce(SingleQuadParticle.Layer layer, com.mojang.blaze3d.vertex.VertexConsumer builder, Operation<Void> original) {
        Object storage = this.particles.get(layer);
        if (storage == null) {
            original.call(layer, builder);
            return;
        }

        QuadParticleStorageAccessor packed = (QuadParticleStorageAccessor) storage;
        float[] f = packed.frame7$floats();
        int[] ints = packed.frame7$ints();
        int count = packed.frame7$count();
        int done = ParticleQuads.writeAll(builder, f, ints, count);
        if (done == 0) {
            original.call(layer, builder);
            return;
        }

        for (int p = done; p < count; p++) {
            int i = p * 12;
            this.renderRotatedQuad(builder, f[i], f[i + 1], f[i + 2], f[i + 3], f[i + 4], f[i + 5], f[i + 6], f[i + 7], f[i + 8], f[i + 9], f[i + 10], f[i + 11], ints[p * 2],
                ints[p * 2 + 1]);
        }
    }
}
