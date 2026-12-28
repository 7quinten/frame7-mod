package q.frame7.mixin;

import net.caffeinemc.mods.sodium.client.gpu.device.batch.GLDrawBatch;
import org.lwjgl.system.MemoryUtil;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import q.frame7.HiddenTerrain;

@Mixin(value = GLDrawBatch.class, remap = false)
public abstract class SodiumDrawBatchMixin implements HiddenTerrain.Batch {
    @Unique
    private static int frame7$versions;
    @Shadow
    @Final
    private long pElementPointer;
    @Shadow
    @Final
    private long pElementCount;
    @Shadow
    @Final
    private long pBaseVertex;
    @Unique
    private long frame7$sections;
    @Unique
    private int frame7$section;
    @Unique
    private int frame7$version;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void frame7$allocate(int capacity, CallbackInfo ci) {
        this.frame7$sections = MemoryUtil.nmemAlloc(capacity * 4L);
    }

    @Inject(method = "put", at = @At("TAIL"))
    private void frame7$put(int size, int elementCount, int baseVertex, long elementOffset, CallbackInfo ci) {
        MemoryUtil.memPutInt(this.frame7$sections + size * 4L, this.frame7$section);
    }

    @Inject(method = "delete", at = @At("TAIL"))
    private void frame7$delete(CallbackInfo ci) {
        MemoryUtil.nmemFree(this.frame7$sections);
    }

    @Override
    public long frame7$counts() {
        return this.pElementCount;
    }

    @Override
    public long frame7$bases() {
        return this.pBaseVertex;
    }

    @Override
    public long frame7$offsets() {
        return this.pElementPointer;
    }

    @Override
    public long frame7$sections() {
        return this.frame7$sections;
    }

    @Override
    public int frame7$version() {
        return this.frame7$version;
    }

    @Override
    public void frame7$fill() {
        this.frame7$version = ++frame7$versions;
    }

    @Override
    public void frame7$section(int section) {
        this.frame7$section = section;
    }
}
