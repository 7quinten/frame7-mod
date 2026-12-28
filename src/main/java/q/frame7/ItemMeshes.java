package q.frame7;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.caffeinemc.mods.sodium.api.texture.SpriteUtil;
import net.caffeinemc.mods.sodium.client.model.quad.BakedQuadView;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.util.ARGB;
import org.joml.Matrix4f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;

public final class ItemMeshes {
    private static final int MAX_TINTS = 4;
    private static final int SIGHTINGS = 8;
    private static final int MAX_SHAPES = 4096;
    private static final long CAPACITY = 8L << 20;

    static final VertexFormat CORNER = VertexFormat.builder(0)
        .addAttribute("MeshPosition", GpuFormat.RGB32_FLOAT)
        .addAttribute("MeshUv", GpuFormat.RG32_FLOAT)
        .addAttribute("MeshNormal", GpuFormat.RGBA8_SNORM)
        .addAttribute("MeshPart", GpuFormat.RGBA8_UINT)
        .build();
    private static final VertexFormat COPY = VertexFormat.builder(1)
        .addAttribute("CopyRow0", GpuFormat.RGBA32_FLOAT)
        .addAttribute("CopyRow1", GpuFormat.RGBA32_FLOAT)
        .addAttribute("CopyRow2", GpuFormat.RGBA32_FLOAT)
        .addAttribute("CopyOverlay", GpuFormat.RG16_SINT)
        .addAttribute("CopyLight", GpuFormat.RG16_SINT)
        .addAttribute("CopyTint0", GpuFormat.RGBA8_UNORM)
        .addAttribute("CopyTint1", GpuFormat.RGBA8_UNORM)
        .addAttribute("CopyTint2", GpuFormat.RGBA8_UNORM)
        .addAttribute("CopyTint3", GpuFormat.RGBA8_UNORM)
        .build();
    private static final int CORNER_BYTES = CORNER.getVertexSize();
    private static final int COPY_BYTES = COPY.getVertexSize();

    static final String UNPACK = """
        layout(location = 0) in vec3 MeshPosition;
        layout(location = 1) in vec2 MeshUv;
        layout(location = 2) in vec4 MeshNormal;
        layout(location = 3) in uvec4 MeshPart;
        layout(location = 4) in vec4 CopyRow0;
        layout(location = 5) in vec4 CopyRow1;
        layout(location = 6) in vec4 CopyRow2;
        layout(location = 7) in ivec2 CopyOverlay;
        layout(location = 8) in ivec2 CopyLight;
        layout(location = 9) in vec4 CopyTint0;
        layout(location = 10) in vec4 CopyTint1;
        layout(location = 11) in vec4 CopyTint2;
        layout(location = 12) in vec4 CopyTint3;

        float frame7_along(vec4 row) {
            return row.x * MeshPosition.x + (row.y * MeshPosition.y + (row.z * MeshPosition.z + row.w));
        }

        void frame7_unpack() {
            Position = vec3(frame7_along(CopyRow0), frame7_along(CopyRow1), frame7_along(CopyRow2));
            UV0 = MeshUv;

            vec3 x = vec3(CopyRow0.x, CopyRow1.x, CopyRow2.x);
            vec3 y = vec3(CopyRow0.y, CopyRow1.y, CopyRow2.y);
            vec3 z = vec3(CopyRow0.z, CopyRow1.z, CopyRow2.z);
            mat3 turn = mat3(cross(y, z), cross(z, x), cross(x, y));
            Normal = trunc(normalize(turn * MeshNormal.xyz) * sign(dot(x, turn[0])) * 127.0) / 127.0;

            uint tint = MeshPart.x;
            Color = tint == 0u ? vec4(1.0) : tint == 1u ? CopyTint0 : tint == 2u ? CopyTint1 : tint == 3u ? CopyTint2 : CopyTint3;
            UV1 = CopyOverlay;
            int glow = int(MeshPart.y);
            UV2 = glow == 0 ? CopyLight : max((CopyLight >> 4) & 15, ivec2(glow)) << 4;
        }
        """;

    private static Reference2ObjectOpenHashMap<List<BakedQuad>, Shape> shapes = new Reference2ObjectOpenHashMap<>();
    private static final List<Shape> ACTIVE = new ArrayList<>();
    private static final List<Pass> PASSES = new ArrayList<>();
    @Nullable
    private static GpuBuffer corners;
    private static final List<Retired> RETIRED = new ArrayList<>();
    private static int cornersUsed;

    private ItemMeshes() {
    }

    static void registerPipelines() {
        Instanced.derive(RenderPipelines.ITEM_CUTOUT, Instanced.ITEM, CORNER, COPY);
        Instanced.derive(RenderPipelines.ITEM_CUTOUT_GLINT, Instanced.ITEM, CORNER, COPY);
    }

    static void clear() {
        shapes = new Reference2ObjectOpenHashMap<>();
        ACTIVE.clear();
        cornersUsed = 0;
        if (corners != null) {
            RETIRED.add(new Retired(corners, RenderCache.tick));
            corners = null;
        }
    }

    private static void makeRoom() {
        Reference2ObjectOpenHashMap<List<BakedQuad>, Shape> kept = new Reference2ObjectOpenHashMap<>();
        for (var entry : shapes.reference2ObjectEntrySet()) {
            if (entry.getValue().parts != null) {
                kept.put(entry.getKey(), entry.getValue());
            }
        }

        if (kept.size() > MAX_SHAPES / 2) {
            clear();
        } else {
            shapes = kept;
        }
    }

    private static void closeRetired() {
        while (!RETIRED.isEmpty() && RenderCache.tick > RETIRED.getFirst().tick + 2) {
            RETIRED.removeFirst().buffer.close();
        }
    }

    public static void keepNormal(List<BakedQuad> solid) {
        KeyItems.exclude(solid);
        Shape shape = shapes.get(solid);
        if (shape == null) {
            shapes.put(solid, shape = new Shape());
        }

        shape.unusable = true;
    }

    public static boolean add(ItemFeatureRenderer.Submit submit) {
        ItemStackRenderState.FoilType foil = submit.foilType();
        if (foil == ItemStackRenderState.FoilType.SPECIAL) {
            return false;
        }

        List<BakedQuad> quads = submit.quads();
        Shape shape = shapes.get(quads);
        if (shape == null) {
            if (shapes.size() >= MAX_SHAPES && ACTIVE.isEmpty()) {
                makeRoom();
            }

            shapes.put(quads, shape = new Shape());
        }

        if (shape.parts == null && !shape.build(quads)) {
            return false;
        }

        if (shape.plain.isEmpty() && shape.shiny.isEmpty()) {
            ACTIVE.add(shape);
        }

        (foil == ItemStackRenderState.FoilType.STANDARD ? shape.shiny : shape.plain).add(submit);
        return true;
    }

    public static void flush(Instanced.Group group) {
        closeRetired();
        if (ACTIVE.isEmpty()) {
            return;
        }

        for (Shape shape : ACTIVE) {
            for (TextureAtlasSprite sprite : shape.animated) {
                SpriteUtil.INSTANCE.markSpriteActive(sprite);
            }

            for (Part part : shape.parts) {
                collect(part.plain, part, shape.plain);
                collect(part.shiny, part, shape.shiny);
            }
        }

        for (Pass pass : PASSES) {
            if (!pass.runs.isEmpty()) {
                group.frame7$add(pass.write(group.frame7$buffer()), pass.prepared);
                pass.runs = new ArrayList<>();
                pass.copies = 0;
                pass.prepared = null;
            }
        }

        for (Shape shape : ACTIVE) {
            shape.plain.clear();
            shape.shiny.clear();
        }

        ACTIVE.clear();
    }

    private static void collect(RenderType renderType, Part part, List<ItemFeatureRenderer.Submit> submits) {
        if (submits.isEmpty()) {
            return;
        }

        Pass pass = null;
        for (Pass known : PASSES) {
            if (known.renderType == renderType) {
                pass = known;
                break;
            }
        }

        if (pass == null) {
            PASSES.add(pass = new Pass(renderType));
        }

        pass.runs.add(new Run(part, submits, submits.size(), pass.copies));
        pass.copies += submits.size();
    }

    static void writeCopy(long to, ItemFeatureRenderer.Submit submit) {
        Matrix4f pose = submit.pose().pose();
        MemoryUtil.memPutFloat(to, pose.m00());
        MemoryUtil.memPutFloat(to + 4, pose.m10());
        MemoryUtil.memPutFloat(to + 8, pose.m20());
        MemoryUtil.memPutFloat(to + 12, pose.m30());
        MemoryUtil.memPutFloat(to + 16, pose.m01());
        MemoryUtil.memPutFloat(to + 20, pose.m11());
        MemoryUtil.memPutFloat(to + 24, pose.m21());
        MemoryUtil.memPutFloat(to + 28, pose.m31());
        MemoryUtil.memPutFloat(to + 32, pose.m02());
        MemoryUtil.memPutFloat(to + 36, pose.m12());
        MemoryUtil.memPutFloat(to + 40, pose.m22());
        MemoryUtil.memPutFloat(to + 44, pose.m32());
        MemoryUtil.memPutInt(to + 48, submit.overlayCoords());
        MemoryUtil.memPutInt(to + 52, submit.lightCoords());
        int[] tints = submit.tintLayers();
        for (int i = 0; i < MAX_TINTS; i++) {
            MemoryUtil.memPutInt(to + 56 + i * 4L, i < tints.length ? ARGB.toABGR(tints[i]) : -1);
        }
    }

    private record Retired(GpuBuffer buffer, long tick) {
    }

    private record Part(RenderType plain, RenderType shiny, int firstCorner, int indexCount) {
    }

    private record Run(Part part, List<ItemFeatureRenderer.Submit> submits, int count, int first) {
    }

    static final class Shape {
        private final List<ItemFeatureRenderer.Submit> plain = new ArrayList<>();
        private final List<ItemFeatureRenderer.Submit> shiny = new ArrayList<>();
        private Part @Nullable [] parts;
        private TextureAtlasSprite[] animated = new TextureAtlasSprite[0];
        private int sightings;
        private boolean unusable;

        private boolean build(List<BakedQuad> quads) {
            if (this.unusable || ++this.sightings < SIGHTINGS) {
                return false;
            }

            Map<RenderType, List<BakedQuad>> byType = new LinkedHashMap<>();
            Set<TextureAtlasSprite> sprites = new LinkedHashSet<>();
            for (BakedQuad quad : quads) {
                BakedQuad.MaterialInfo material = quad.materialInfo();
                if (material.tintIndex() >= MAX_TINTS || !supported(material.itemRenderType()) || !supported(material.itemGlintRenderType())) {
                    this.unusable = true;
                    return false;
                }

                byType.computeIfAbsent(material.itemRenderType(), type -> new ArrayList<>()).add(quad);
                if (SpriteUtil.INSTANCE.hasAnimation(material.sprite())) {
                    sprites.add(material.sprite());
                }
            }

            long bytes = quads.size() * 4L * CORNER_BYTES;
            if (bytes == 0 || bytes > CAPACITY / 4) {
                this.unusable = true;
                return false;
            }

            if (corners != null && (cornersUsed * (long) CORNER_BYTES) + bytes > CAPACITY) {
                if (ACTIVE.isEmpty()) {
                    clear();
                }

                return false;
            }

            if (corners == null) {
                corners = RenderSystem.getDevice().createBuffer(() -> "Frame7 items", GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_COPY_DST, CAPACITY);
            }

            List<Part> built = new ArrayList<>();
            ByteBuffer data = MemoryUtil.memAlloc((int) bytes);
            try {
                long to = MemoryUtil.memAddress(data);
                int first = cornersUsed;
                for (Map.Entry<RenderType, List<BakedQuad>> entry : byType.entrySet()) {
                    for (BakedQuad quad : entry.getValue()) {
                        to = writeQuad(to, quad);
                    }

                    int count = entry.getValue().size();
                    built.add(new Part(entry.getKey(), entry.getValue().getFirst().materialInfo().itemGlintRenderType(), first, count * 6));
                    first += count * 4;
                }

                RenderSystem.getDevice().createCommandEncoder().writeToBuffer(corners.slice(cornersUsed * (long) CORNER_BYTES, bytes), data);
                cornersUsed = first;
            } finally {
                MemoryUtil.memFree(data);
            }

            this.animated = sprites.toArray(this.animated);
            this.parts = built.toArray(new Part[0]);
            return true;
        }

        private static boolean supported(RenderType type) {
            RenderPipeline pipeline = Instanced.derived(type.pipeline());
            return pipeline != null && RenderSystem.getCompiledPipelineNullable(pipeline) != null;
        }

        static long writeQuad(long to, BakedQuad quad) {
            BakedQuad.MaterialInfo material = quad.materialInfo();
            for (int i = 0; i < 4; i++) {
                Vector3fc position = quad.position(i);
                long uv = quad.packedUV(i);
                MemoryUtil.memPutFloat(to, position.x());
                MemoryUtil.memPutFloat(to + 4, position.y());
                MemoryUtil.memPutFloat(to + 8, position.z());
                MemoryUtil.memPutFloat(to + 12, UVPair.unpackU(uv));
                MemoryUtil.memPutFloat(to + 16, UVPair.unpackV(uv));
                MemoryUtil.memPutInt(to + 20, ((BakedQuadView) (Object) quad).sodium$getAccurateNormal(i));
                MemoryUtil.memPutInt(to + 24, material.tintIndex() + 1 | material.lightEmission() << 8);
                to += CORNER_BYTES;
            }

            return to;
        }
    }

    private static final class Pass {
        private final RenderType renderType;
        private List<Run> runs = new ArrayList<>();
        private int copies;
        @Nullable
        private PreparedRenderType prepared;

        private Pass(RenderType renderType) {
            this.renderType = renderType;
        }

        private StagedVertexBuffer.Draw write(StagedVertexBuffer buffer) {
            PreparedRenderType own = Instanced.prepare(this.renderType);
            this.prepared = own;
            this.runs.sort(Comparator.comparingInt(run -> run.part.firstCorner));
            int indexCount = 0;
            for (Run run : this.runs) {
                indexCount = Math.max(indexCount, run.part.indexCount);
            }

            StagedVertexBuffer.Draw draw = buffer.appendDraw(COPY, this.renderType.primitiveTopology());
            long to = Instanced.append(buffer, draw, this.copies, indexCount);
            for (Run run : this.runs) {
                for (int i = 0; i < run.count; i++) {
                    writeCopy(to + (run.first + i) * (long) COPY_BYTES, run.submits.get(i));
                }
            }

            GpuBuffer shapes = corners;
            List<Run> drawn = this.runs;
            ((Instanced.Holder) draw).frame7$setDrawing((renderPass, info) -> draw(renderPass, info, own, shapes, drawn));
            return draw;
        }

        private static void draw(
            RenderPass renderPass, StagedVertexBuffer.ExecuteInfo info, PreparedRenderType own, GpuBuffer shapes, List<Run> runs
        ) {
            if (!Instanced.bind(own, renderPass, info)) {
                return;
            }

            renderPass.setVertexBuffer(0, shapes.slice());
            renderPass.setVertexBuffer(1, info.vertexBuffer().slice());
            for (Run run : runs) {
                renderPass.drawIndexed(run.part.indexCount, run.count, 0, run.part.firstCorner, info.baseVertex() + run.first);
            }

            renderPass.setVertexBuffer(1, null);
        }
    }
}
