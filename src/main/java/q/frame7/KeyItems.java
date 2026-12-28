package q.frame7;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import java.nio.ByteBuffer;
import java.util.IdentityHashMap;
import java.util.List;
import net.caffeinemc.mods.sodium.api.texture.SpriteUtil;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import org.lwjgl.system.MemoryUtil;

final class KeyItems {
    static final VertexFormat COPY = VertexFormat.builder(1)
        .addAttribute("CopyRow0", GpuFormat.RGBA32_FLOAT)
        .addAttribute("CopyRow1", GpuFormat.RGBA32_FLOAT)
        .addAttribute("CopyRow2", GpuFormat.RGBA32_FLOAT)
        .addAttribute("CopyData", GpuFormat.RGBA16_SINT)
        .addAttribute("CopyColors", GpuFormat.RGBA32_UINT).build();
    private static final int MOST = 4096;
    private static IdentityHashMap<List<BakedQuad>, Mesh> meshes = new IdentityHashMap<>();
    private static int uploaded;
    private static final int LIMIT = 64;

    static final class Mesh {
        int sightings;
        boolean excluded;
        int ready;
        GpuBuffer gpu;
        RenderType plain, shiny;
        int indices;

        boolean build(List<BakedQuad> quads) {
            if (uploaded >= LIMIT || ++sightings < 8) return false;
            excluded = true;
            if (quads.size() < 8 || quads.size() > 512) return false;
            plain = quads.getFirst().materialInfo().itemRenderType();
            shiny = quads.getFirst().materialInfo().itemGlintRenderType();
            if (plain.pipeline() != RenderPipelines.ITEM_CUTOUT || shiny == null
                || shiny.pipeline() != RenderPipelines.ITEM_CUTOUT_GLINT) return false;
            for (BakedQuad quad : quads) {
                var m = quad.materialInfo();
                if (m.itemRenderType() != plain || m.itemGlintRenderType() != shiny
                    || m.tintIndex() >= 4 || SpriteUtil.INSTANCE.hasAnimation(m.sprite())) return false;
            }
            int size = 4 * quads.size() * ItemMeshes.CORNER.getVertexSize();
            ByteBuffer data = MemoryUtil.memAlloc(size);
            try {
                long address = MemoryUtil.memAddress(data);
                for (BakedQuad quad : quads) address = ItemMeshes.Shape.writeQuad(address, quad);
                gpu = RenderSystem.getDevice().createBuffer(() -> "Frame7 key item", GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_COPY_DST, size);
                RenderSystem.getDevice().createCommandEncoder().writeToBuffer(gpu.slice(), data);
            } finally {
                MemoryUtil.memFree(data);
            }
            indices = quads.size() * 6;
            uploaded++;
            excluded = false;
            return true;
        }

        RenderType type(ItemFeatureRenderer.Submit s) {
            return s.foilType() == ItemStackRenderState.FoilType.STANDARD ? shiny : plain;
        }
    }

    static void exclude(List<BakedQuad> solid) {
        Mesh mesh = meshes.get(solid);
        if (mesh == null) {
            makeRoom();
            meshes.put(solid, mesh = new Mesh());
        }
        mesh.excluded = true;
    }

    private static void makeRoom() {
        if (meshes.size() < MOST) return;
        IdentityHashMap<List<BakedQuad>, Mesh> kept = new IdentityHashMap<>();
        meshes.forEach((quads, mesh) -> {
            if (mesh.gpu != null) kept.put(quads, mesh);
        });
        meshes = kept;
    }

    static Mesh get(ItemFeatureRenderer.Submit s) {
        if (s.outlineColor() != 0 || s.foilType() == ItemStackRenderState.FoilType.SPECIAL) return null;
        List<BakedQuad> quads = s.quads();
        Mesh mesh = meshes.get(quads);
        if (mesh == null) {
            if (uploaded >= LIMIT) return null;
            makeRoom();
            meshes.put(quads, mesh = new Mesh());
        }
        if (mesh.excluded || (mesh.gpu == null && !mesh.build(quads))) return null;
        int bit = mesh.type(s) == mesh.plain ? 1 : 2;
        if ((mesh.ready & bit) == 0) {
            RenderPipeline base = Instanced.derived(mesh.type(s).pipeline());
            if (base == null || RenderSystem.getCompiledPipelineNullable(KeyShaders.derived(base, KeyShaders.itemLayout())) == null) {
                mesh.excluded = true;
                return null;
            }
            mesh.ready |= bit;
        }
        return mesh;
    }

    static void clear() {
        for (Mesh mesh : meshes.values()) if (mesh.gpu != null) mesh.gpu.close();
        meshes.clear();
        uploaded = 0;
    }
}
