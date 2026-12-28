package q.frame7.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.caffeinemc.mods.sodium.client.SodiumClientMod;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.SortedRenderLists;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.VisibleChunkCollector;
import net.caffeinemc.mods.sodium.client.render.chunk.occlusion.SectionTree;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegionManager;
import net.caffeinemc.mods.sodium.client.render.viewport.Viewport;
import net.caffeinemc.mods.sodium.client.util.FogParameters;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import q.frame7.MergedFaces;
import q.frame7.SteadyLists;

@Mixin(value = RenderSectionManager.class, remap = false)
public abstract class SodiumSectionManagerMixin {
    @Shadow
    @Final
    public RenderRegionManager regions;
    @Shadow
    private SortedRenderLists renderLists;
    @Shadow
    private SectionTree renderTree;
    @Shadow
    private int frame;

    @Shadow
    private SectionTree findBestTree(Viewport viewport, FogParameters fogParameters) {
        throw new AssertionError();
    }

    @Shadow
    private float getSearchDistance(FogParameters fogParameters) {
        throw new AssertionError();
    }

    @Inject(method = "<init>", at = @At("TAIL"))
    private void frame7$fresh(CallbackInfo ci) {
        MergedFaces.reset((RenderSectionManager) (Object) this);
    }

    @Inject(method = "updateWithResult", at = @At("HEAD"))
    private void frame7$shown(Viewport viewport, net.caffeinemc.mods.sodium.client.render.chunk.RenderSection section, net.caffeinemc.mods.sodium.client.render.chunk.compile.ChunkBuildOutput output, java.util.List<?> list, org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Integer> cir) {
        if (MergedFaces.ON) {
            MergedFaces.shown(section.getChunkX(), section.getChunkY(), section.getChunkZ(), output);
        }
    }

    @Inject(method = "onSectionRemoved", at = @At("HEAD"))
    private void frame7$removed(int x, int y, int z, CallbackInfo ci) {
        if (MergedFaces.ON) {
            MergedFaces.removed(x, y, z);
        }
    }

    @WrapMethod(method = "readRenderListFromTree")
    private void frame7$steady(Viewport viewport, FogParameters fog, Operation<Void> original) {
        if (!SteadyLists.usable()) {
            SteadyLists.forget();
            original.call(viewport, fog);
            return;
        }

        try {
            SectionTree best = this.findBestTree(viewport, fog);
            float distance = this.getSearchDistance(fog);
            if (best == null || distance < best.buildDistance || SodiumClientMod.options().performance.useSphericalRenderFog) {
                SteadyLists.forget();
                original.call(viewport, fog);
                return;
            }

            if (SteadyLists.canKeep(best, viewport, distance, this.renderLists)) {
                this.renderTree = best;
                SteadyLists.kept++;
                return;
            }

            Viewport wide = SteadyLists.wide(viewport);
            if (wide == null) {
                SteadyLists.forget();
                original.call(viewport, fog);
                return;
            }

            VisibleChunkCollector collector = new VisibleChunkCollector(this.regions, this.frame);
            best.traverse(collector, wide, distance, false);
            this.renderLists = collector.createRenderLists(viewport);
            this.renderTree = best;
            SteadyLists.made(best, viewport, distance, this.renderLists);
        } catch (RuntimeException e) {
            SteadyLists.fail(e);
            this.frame++;
            original.call(viewport, fog);
        }
    }
}
