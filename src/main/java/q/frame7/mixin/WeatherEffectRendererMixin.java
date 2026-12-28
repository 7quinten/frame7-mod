package q.frame7.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.client.renderer.state.level.WeatherRenderState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import q.frame7.Weather;

@Mixin(WeatherEffectRenderer.class)
public abstract class WeatherEffectRendererMixin {
    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void frame7$begin(ClientLevel level, float partialTicks, Vec3 cameraPos, WeatherRenderState state, CallbackInfo ci) {
        if (Weather.hidden()) {
            state.intensity = level.getRainLevel(partialTicks);
            if (state.intensity > 0.0F) {
                state.radius = Minecraft.getInstance().options.weatherRadius().get();
            }

            ci.cancel();
            return;
        }

        Weather.begin(level);
    }

    @Inject(method = "extractRenderState", at = @At("RETURN"))
    private void frame7$end(ClientLevel level, float partialTicks, Vec3 cameraPos, WeatherRenderState state, CallbackInfo ci) {
        Weather.end();
    }
}
