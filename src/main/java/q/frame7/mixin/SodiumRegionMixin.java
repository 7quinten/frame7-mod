package q.frame7.mixin;

import net.caffeinemc.mods.sodium.client.render.chunk.data.BuiltSectionInfo;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import q.frame7.HiddenTerrain;
import q.frame7.SteadyLists;

@Mixin(value = RenderRegion.class, remap = false)
public abstract class SodiumRegionMixin implements HiddenTerrain.Holder {
    @Shadow
    @Final
    private byte[] sectionFlags;

    @Unique
    private final HiddenTerrain.Region frame7$region = new HiddenTerrain.Region();

    @Override
    public HiddenTerrain.Region frame7$region() {
        return this.frame7$region;
    }

    @Inject(method = "delete", at = @At("HEAD"))
    private void frame7$free(CallbackInfo ci) {
        this.frame7$region.free();
    }

    @Inject(method = {"clearSectionRenderState", "addSection", "removeSection"}, at = @At("HEAD"))
    private void frame7$changed(CallbackInfo ci) {
        SteadyLists.version++;
    }

    @Inject(method = "setSectionRenderState", at = @At("HEAD"))
    private void frame7$newContents(int index, BuiltSectionInfo info, CallbackInfo ci) {
        if (!SteadyLists.sameKindsKeep || this.sectionFlags[index] != (byte) (info.flags | 8)) {
            SteadyLists.version++;
        }
    }
}
