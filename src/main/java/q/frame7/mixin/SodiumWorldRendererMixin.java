package q.frame7.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.caffeinemc.mods.sodium.client.render.viewport.CameraTransform;
import net.caffeinemc.mods.sodium.client.render.viewport.Viewport;
import net.minecraft.client.Camera;
import org.joml.Matrix4f;
import q.frame7.SteadyLists;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.textures.GpuSampler;
import net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.ChunkRenderMatrices;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager;
import net.caffeinemc.mods.sodium.client.render.chunk.UniformBufferManager;
import net.caffeinemc.mods.sodium.client.util.FogParameters;
import net.minecraft.client.renderer.chunk.ChunkSectionLayerGroup;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import q.frame7.HiddenTerrain;
import q.frame7.Retained;

@Mixin(SodiumWorldRenderer.class)
public abstract class SodiumWorldRendererMixin {
    @Shadow
    private FogParameters lastFogParameters;
    @Shadow
    private RenderSectionManager renderSectionManager;
    @Shadow
    private UniformBufferManager uniformBufferManager;

    @Inject(method = "drawChunkLayer", at = @At("HEAD"), cancellable = true)
    private void frame7$onlyVisible(
        RenderPass pass, ChunkSectionLayerGroup group, ChunkRenderMatrices matrices, double x, double y, double z, GpuSampler sampler, OitStage stage, CallbackInfo ci
    ) {
        if (HiddenTerrain.isReady() && group == ChunkSectionLayerGroup.OPAQUE && stage == null && this.renderSectionManager.getChunkRenderer() instanceof HiddenTerrain.Renderer renderer) {
            this.uniformBufferManager.update(matrices, this.lastFogParameters, new CameraTransform(x, y, z));
            if (HiddenTerrain.draw(pass, renderer, this.uniformBufferManager.getUniformBuffer(), this.uniformBufferManager.getSectionTimeInfo(), sampler)) {
                ci.cancel();
            }
        }
    }

    @ModifyExpressionValue(
        method = "extractBlockEntities",
        at = @At(
            value = "INVOKE",
            target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/region/RenderRegion;getCulledBlockEntities(I)[Lnet/minecraft/world/level/block/entity/BlockEntity;"
        )
    )
    private BlockEntity[] frame7$withoutDrawn(BlockEntity[] blockEntities) {
        return Retained.remaining(blockEntities);
    }

    @Inject(method = "setupTerrain", at = @At("HEAD"))
    private void frame7$view(Camera camera, Viewport viewport, FogParameters fog, boolean occlusion, boolean now, Matrix4f cull, CallbackInfo ci) {
        SteadyLists.frame(viewport, cull);
    }

    @WrapOperation(
        method = {"extractBlockEntities", "iterateVisibleBlockEntities"},
        at = @At(
            value = "INVOKE",
            target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/region/RenderRegion;getCulledBlockEntities(I)[Lnet/minecraft/world/level/block/entity/BlockEntity;"
        )
    )
    private BlockEntity[] frame7$onlyInView(RenderRegion region, int section, Operation<BlockEntity[]> original) {
        if (SteadyLists.wider(this.renderSectionManager.getRenderLists()) && !SteadyLists.inRealView(region, section)) {
            return null;
        }

        return original.call(region, section);
    }
}
