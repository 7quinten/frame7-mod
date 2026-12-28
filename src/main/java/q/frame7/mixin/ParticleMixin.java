package q.frame7.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.List;
import net.minecraft.client.particle.Particle;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import q.frame7.ParticleCollisions;
import q.frame7.RenderCache;

@Mixin(Particle.class)
public abstract class ParticleMixin {
    @Unique
    private long frame7$lightTick = -1L;
    @Unique
    private int frame7$light;

    @WrapMethod(method = "getLightCoords")
    private int frame7$lightOncePerTick(float partialTicks, Operation<Integer> original) {
        if (!RenderCache.enabled) {
            return original.call(partialTicks);
        }

        if (this.frame7$lightTick != RenderCache.tick) {
            this.frame7$light = original.call(partialTicks);
            this.frame7$lightTick = RenderCache.tick;
        }

        return this.frame7$light;
    }

    @Unique
    private ParticleCollisions.Memo frame7$memo;

    @WrapOperation(method = "move", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;collideBoundingBox(Lnet/minecraft/world/phys/shapes/CollisionContext;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Lnet/minecraft/world/level/Level;Ljava/util/List;)Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 frame7$openAir(CollisionContext context, Vec3 movement, AABB box, Level level, List<VoxelShape> entities, Operation<Vec3> original) {
        if (!RenderCache.enabled || !ParticleCollisions.enabled || !entities.isEmpty()) {
            return original.call(context, movement, box, level, entities);
        }

        if (this.frame7$memo == null) {
            this.frame7$memo = new ParticleCollisions.Memo();
        }

        if (!ParticleCollisions.free(this.frame7$memo, level, box, movement)) {
            return original.call(context, movement, box, level, entities);
        }

        if (ParticleCollisions.verify) {
            Vec3 vanilla = original.call(context, movement, box, level, entities);
            ParticleCollisions.checked++;
            if (vanilla.x != movement.x || vanilla.y != movement.y || vanilla.z != movement.z) {
                ParticleCollisions.wrong++;
            }
        }

        return movement;
    }
}
