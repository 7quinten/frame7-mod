package q.frame7.mixin;

import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import q.frame7.CachedState;
import q.frame7.RenderCache;
import q.frame7.Retainable;
import q.frame7.Retained;

@Mixin(BlockEntity.class)
public abstract class BlockEntityMixin implements CachedState, Retainable {
    @Unique
    private @Nullable BlockEntityRenderState frame7$cached;
    @Unique
    private @Nullable BlockState frame7$blockState;
    @Unique
    private long frame7$tick;
    @Unique
    private byte frame7$state;
    @Unique
    private long frame7$restUntil;
    @Unique
    private byte frame7$restless;

    @Shadow
    public abstract BlockState getBlockState();

    @Override
    public @Nullable BlockEntityRenderState frame7$get() {
        return this.frame7$tick == RenderCache.tick && this.frame7$blockState == this.getBlockState() ? this.frame7$cached : null;
    }

    @Override
    public void frame7$store(BlockEntityRenderState state) {
        this.frame7$cached = state;
        this.frame7$blockState = this.getBlockState();
        this.frame7$tick = RenderCache.tick;
    }

    @Override
    public byte frame7$state() {
        return this.frame7$state;
    }

    @Override
    public void frame7$state(byte state) {
        this.frame7$state = state;
    }

    @Override
    public long frame7$restUntil() {
        return this.frame7$restUntil;
    }

    @Override
    public void frame7$restUntil(long tick) {
        this.frame7$restUntil = tick;
    }

    @Override
    public byte frame7$restless() {
        return this.frame7$restless;
    }

    @Override
    public void frame7$restless(byte times) {
        this.frame7$restless = times;
    }

    @Inject(method = {"loadWithComponents", "loadCustomOnly", "setChanged()V", "setBlockState", "setRemoved"}, at = @At("TAIL"))
    private void frame7$onChange(CallbackInfo ci) {
        Retained.changed(this);
    }
}
