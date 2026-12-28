package q.frame7;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import net.caffeinemc.mods.sodium.api.vertex.buffer.VertexBufferWriter;
import net.caffeinemc.mods.sodium.client.SodiumClientMod;
import net.caffeinemc.mods.sodium.client.model.quad.BakedQuadView;
import net.caffeinemc.mods.sodium.client.model.quad.ModelQuadView;
import net.caffeinemc.mods.sodium.client.render.chunk.ChunkRenderMatrices;
import net.caffeinemc.mods.sodium.client.render.chunk.UniformBufferManager;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.VisibleChunkCollector;
import net.caffeinemc.mods.sodium.client.render.chunk.occlusion.SectionTree;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkVertexEncoder;
import net.caffeinemc.mods.sodium.client.render.viewport.CameraTransform;
import net.caffeinemc.mods.sodium.client.render.viewport.Viewport;
import net.caffeinemc.mods.sodium.client.util.FogParameters;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryStack;

public final class SodiumFit {
    static final String FADE = "v_fadeFactor";
    static final String POSITION = "vec3 position = (_vert_position + translation) - u_CameraOffset;";
    static final String CAMERA_XZ = " - u_CameraOffset.xz";
    static final String BOX_GLOBALS = "vec4 fogColor; vec3 cameraOffset;";
    static final String BOX_CAMERA = " - cameraOffset";

    private SodiumFit() {
    }

    static float inOffset(float fraction) {
        return 0.0F;
    }

    static int normal(BakedQuad quad, int corner) {
        return ((BakedQuadView) (Object) quad).sodium$getAccurateNormal(corner);
    }

    static @Nullable VertexBufferWriter writer(VertexConsumer consumer) {
        return VertexBufferWriter.sodium$tryOf(consumer);
    }

    static void push(VertexBufferWriter writer, MemoryStack stack, long from, int count, VertexFormat format) {
        writer.sodium$push(stack, from, count, format);
    }

    public static void corner(ChunkVertexEncoder.Vertex to, BlockPos offset, ModelQuadView quad, int corner, int color, float brightness, int light) {
        ChunkVertexEncoder.Vertex.writeVertex(to,
            offset.getX() + quad.sodium$getX(corner), offset.getY() + quad.sodium$getY(corner), offset.getZ() + quad.sodium$getZ(corner),
            color, brightness, quad.sodium$getTexU(corner), quad.sodium$getTexV(corner), light);
    }

    public static @Nullable TextureAtlasSprite sprite(ModelQuadView quad) {
        return quad.sodium$getSprite();
    }

    public static boolean roundFog() {
        return SodiumClientMod.options().performance.useSphericalRenderFog;
    }

    public static void walk(SectionTree tree, VisibleChunkCollector collector, Viewport viewport, float distance) {
        tree.traverse(collector, viewport, distance, false);
    }

    public static void uniforms(UniformBufferManager manager, ChunkRenderMatrices matrices, FogParameters fog, double x, double y, double z) {
        manager.update(matrices, fog, new CameraTransform(x, y, z));
    }
}
