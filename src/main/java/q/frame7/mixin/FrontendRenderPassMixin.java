package q.frame7.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.backend.api.RenderPassBackend;
import com.mojang.renderpearl.frontend.FrontendRenderPass;
import com.mojang.renderpearl.frontend.FrontendRenderPipeline;
import java.util.HashMap;
import java.util.function.BiConsumer;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import q.frame7.DriverState;
import q.frame7.PassState;

@Mixin(FrontendRenderPass.class)
public abstract class FrontendRenderPassMixin {
    @Shadow
    @Final
    private RenderPassBackend backend;
    @Shadow
    @Nullable
    private FrontendRenderPipeline boundPipeline;
    @Shadow
    @Final
    protected HashMap<String, Object> uniforms;
    @Shadow
    private boolean constantsPushed;
    @Unique
    private boolean frame7$newPipeline;

    @Unique
    private boolean frame7$keepsState() {
        return DriverState.isOn() && this.backend instanceof PassState.KeepsState;
    }

    @Inject(method = "setPipeline", at = @At("HEAD"), cancellable = true)
    private void frame7$samePipeline(CompiledRenderPipeline pipeline, CallbackInfo ci) {
        if (pipeline != null && pipeline == (Object) this.boundPipeline && this.frame7$keepsState()) {
            this.constantsPushed = false;
            ci.cancel();
        }
    }

    @WrapOperation(method = "setPipeline", at = @At(value = "INVOKE", target = "Ljava/util/HashMap;forEach(Ljava/util/function/BiConsumer;)V"))
    private void frame7$tellNewPipeline(HashMap<String, Object> known, BiConsumer<String, Object> tell, Operation<Void> original) {
        this.frame7$newPipeline = true;
        try {
            original.call(known, tell);
        } finally {
            this.frame7$newPipeline = false;
        }
    }

    @Inject(method = "setUniform(Ljava/lang/String;Ljava/lang/Object;)V", at = @At("HEAD"), cancellable = true)
    private void frame7$sameUniform(String name, @Nullable Object value, CallbackInfo ci) {
        if (value != null && !this.frame7$newPipeline && value.equals(this.uniforms.get(name)) && this.frame7$keepsState()) {
            ci.cancel();
        }
    }
}
