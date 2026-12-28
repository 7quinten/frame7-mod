package q.frame7.mixin;

import net.caffeinemc.mods.sodium.client.model.light.data.QuadLightData;
import net.caffeinemc.mods.sodium.client.model.quad.ModelQuadView;
import net.caffeinemc.mods.sodium.client.model.quad.properties.ModelQuadFacing;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.buffers.ChunkModelBuilder;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.DefaultFluidRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.material.Material;
import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.TranslucentGeometryCollector;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkVertexEncoder;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import q.frame7.FlatWater;

@Mixin(value = DefaultFluidRenderer.class, remap = false)
public abstract class SodiumWaterMixin {
    @Shadow
    @Final
    private QuadLightData quadLightData;
    @Shadow
    @Final
    private int[] quadColors;
    @Shadow
    @Final
    private float[] brightness;
    @Shadow
    @Final
    private ChunkVertexEncoder.Vertex[] vertices;

    @Inject(method = "writeQuad", at = @At("HEAD"), cancellable = true)
    private void frame7$hold(ChunkModelBuilder builder, TranslucentGeometryCollector collector, Material material, BlockPos offset, ModelQuadView quad,
                             ModelQuadFacing facing, boolean flip, CallbackInfo ci) {
        if (collector == null || !material.isTranslucent() || !FlatWater.on()) {
            return;
        }
        for (int i = 0; i < 4; i++) {
            ChunkVertexEncoder.Vertex.writeVertex(this.vertices[flip ? (3 - i + 1) & 3 : i],
                offset.getX() + quad.sodium$getX(i), offset.getY() + quad.sodium$getY(i), offset.getZ() + quad.sodium$getZ(i),
                this.quadColors[i], this.brightness[i], quad.sodium$getTexU(i), quad.sodium$getTexV(i), this.quadLightData.lm[i]);
        }
        if (FlatWater.hold(builder, collector, material, facing, flip, this.vertices)) {
            if (quad.sodium$getSprite() != null) {
                builder.addSprite(quad.sodium$getSprite());
            }
            ci.cancel();
        }
    }
}
