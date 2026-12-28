package q.frame7.mixin;

import net.minecraft.client.particle.ParticleEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import q.frame7.ParticleCollisions;

@Mixin(ParticleEngine.class)
public abstract class ParticleEngineMixin {
    @Inject(method = "tick", at = @At("HEAD"))
    private void frame7$start(CallbackInfo ci) {
        ParticleCollisions.ticking(true);
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void frame7$end(CallbackInfo ci) {
        ParticleCollisions.ticking(false);
    }
}
