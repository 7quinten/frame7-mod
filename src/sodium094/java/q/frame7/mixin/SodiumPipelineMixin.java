package q.frame7.mixin;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.caffeinemc.mods.sodium.client.render.chunk.DefaultChunkRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.ShaderChunkRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkVertexType;
import org.spongepowered.asm.mixin.Mixin;
import q.frame7.HiddenTerrain;

@Mixin(value = DefaultChunkRenderer.class, remap = false)
public abstract class SodiumPipelineMixin extends ShaderChunkRenderer implements HiddenTerrain.Renderer {
    private SodiumPipelineMixin(ChunkVertexType vertexType) {
        super(vertexType);
    }

    @Override
    public RenderPipeline frame7$pipeline(TerrainRenderPass pass) {
        this.begin(pass, null);
        RenderPipeline program = this.activeProgram;
        this.end();
        return program;
    }
}
