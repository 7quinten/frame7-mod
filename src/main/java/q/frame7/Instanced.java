package q.frame7;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.ScissorState;
import com.mojang.logging.LogUtils;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.ShaderSource;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

public final class Instanced {
    public static boolean enabled = true;
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String NAMESPACE = "frame7";
    private static final Pattern INPUT = Pattern.compile(
        "(?m)^\\s*layout\\s*\\(\\s*location\\s*=\\s*\\d+\\s*\\)\\s*in\\s+\\w+\\s+(?:Position|Color|UV0|UV1|UV2|Normal)\\s*;"
    );
    private static final Pattern MAIN = Pattern.compile("void\\s+main\\s*\\(\\s*\\)\\s*\\{");

    private static final String CORNER = """
        invariant gl_Position;
        vec3 Position;
        vec4 Color;
        vec2 UV0;
        ivec2 UV1;
        ivec2 UV2;
        vec3 Normal;
        """;
    static final String ITEM = "item";
    static final String BOX = "box";

    private static final Map<RenderPipeline, RenderPipeline> PIPELINES = new IdentityHashMap<>();
    private static boolean failed;

    private Instanced() {
    }

    public interface Drawing {
        void draw(RenderPass renderPass, StagedVertexBuffer.ExecuteInfo info);
    }

    public interface Holder {
        @Nullable
        Drawing frame7$drawing();

        void frame7$setDrawing(Drawing drawing);
    }

    public interface Group {
        StagedVertexBuffer frame7$buffer();

        boolean frame7$anyOrder();

        void frame7$add(StagedVertexBuffer.Draw draw, PreparedRenderType renderType);

        void frame7$addFirst(StagedVertexBuffer.Draw draw, PreparedRenderType renderType);

        List<StagedVertexBuffer.Draw> frame7$draws();

        @Nullable
        RenderType frame7$renderType(int draw);
    }

    public static boolean usable() {
        return RenderSystem.isRenderingLevel && possible();
    }

    public static boolean usableForItems() {
        return (RenderSystem.isRenderingLevel || drawingHands && hands) && possible();
    }

    private static boolean possible() {
        if (failed || !enabled || !RenderCache.enabled || RetainedFrame.isBuilding()) {
            return false;
        }

        try {
            return RenderSystem.getDevice().getDeviceInfo().features().nonZeroFirstInstance() && !Compat.shaderPackInUse();
        } catch (ReflectiveOperationException e) {
            fail(e);
            return false;
        }
    }

    public static boolean hands = true;
    public static boolean drawingHands;

    static void clear() {
        failed = false;
        ItemMeshes.clear();
        PlayerBoxes.clear();
        Keyframes.clear();
    }

    static void fail(Exception e) {
        failed = true;
        LOGGER.error("Frame7: the fast way to draw players and items failed and is off until resources are loaded again", e);
    }

    static void derive(RenderPipeline from, String shader, VertexFormat... formats) {
        Map<ShaderType, Identifier> shaders = new EnumMap<>(from.getShaders());
        Identifier original = shaders.get(ShaderType.VERTEX);
        shaders.put(ShaderType.VERTEX, Identifier.fromNamespaceAndPath(NAMESPACE, shader + "/" + original.getPath()));
        VertexFormat[] buffers = new VertexFormat[16];
        System.arraycopy(formats, 0, buffers, 0, formats.length);
        ColorTargetState[] targets = from.getColorTargetStates().toArray(new ColorTargetState[0]);
        RenderPipeline.Snippet copy = new RenderPipeline.Snippet(
            shaders,
            Optional.of(from.getShaderDefines()),
            Optional.of(from.getBindGroupLayouts()),
            targets,
            targets.length,
            Optional.ofNullable(from.getDepthStencilState()),
            Optional.of(from.getPolygonMode()),
            Optional.of(from.isCull()),
            buffers,
            Optional.of(from.getPrimitiveTopology()),
            from.pushConstantSize()
        );
        PIPELINES.put(
            from,
            RenderPipeline.builder(copy).withLocation(Identifier.fromNamespaceAndPath(NAMESPACE, shader + "/" + from.getLocation().getPath())).build()
        );
    }

    @Nullable
    static RenderPipeline derived(RenderPipeline from) {
        return PIPELINES.get(from);
    }

    public static List<RenderPipeline> withDerived(List<RenderPipeline> optional) {
        List<RenderPipeline> all = new ArrayList<>(optional);
        ItemMeshes.registerPipelines();
        PlayerBoxes.registerPipelines();
        all.addAll(PIPELINES.values());
        all.addAll(KeyShaders.common());
        return all;
    }

    @Nullable
    public static String source(ShaderSource sources, Identifier id, ShaderType type) {
        if (type != ShaderType.VERTEX || !id.getNamespace().equals(NAMESPACE)) {
            return null;
        }

        String path = id.getPath();
        if (path.startsWith(HiddenTerrain.SHADER)) {
            return HiddenTerrain.source(sources);
        }

        if (path.startsWith(KeyShaders.PATH) && path.length() > KeyShaders.PATH.length() && Character.isDigit(path.charAt(KeyShaders.PATH.length()))) {
            return KeyShaders.source(sources, path);
        }

        int slash = path.indexOf('/');
        String original = sources.getShader(Identifier.withDefaultNamespace(path.substring(slash + 1)), type);
        if (original == null) {
            return null;
        }

        String unpack = path.startsWith(ITEM + "/") ? ItemMeshes.UNPACK : PlayerBoxes.UNPACK;
        String body = INPUT.matcher(original).replaceAll("");
        Matcher main = MAIN.matcher(body);
        if (body.equals(original) || !main.find()) {
            return null;
        }

        return body.substring(0, main.start()) + CORNER + unpack + "\nvoid main() {\n    frame7_unpack();\n" + body.substring(main.end());
    }

    static long append(StagedVertexBuffer buffer, StagedVertexBuffer.Draw draw, int count, int indexCount) {
        buffer.finishLastVertexBuilder();
        int bytes = count * draw.format.getVertexSize();
        long address = buffer.stagingBuffer.reserve(bytes);
        draw.vertexBufferSlices.add(buffer.stagingBuffer.build());
        draw.vertexBufferSize = bytes;
        draw.vertexCount = count;
        draw.indexCount = indexCount;
        return address;
    }

    static PreparedRenderType prepare(RenderType renderType) {
        PreparedRenderType normal = renderType.prepare();
        return new PreparedRenderType(
            normal.name(), derived(normal.pipeline()), null, normal.dynamicTransforms(), normal.scissorState(), normal.textures()
        );
    }

    static boolean bind(PreparedRenderType renderType, RenderPass renderPass, StagedVertexBuffer.ExecuteInfo info) {
        CompiledRenderPipeline pipeline = RenderSystem.getCompiledPipelineNullable(renderType.pipeline());
        if (pipeline == null) {
            fail(new IllegalStateException("No pipeline " + renderType.pipeline()));
            return false;
        }

        renderPass.setPipeline(pipeline);
        ScissorState scissor = renderType.scissorState();
        if (scissor.enabled()) {
            renderPass.enableScissor(scissor.x(), scissor.y(), scissor.width(), scissor.height());
        }

        RenderSystem.bindDefaultUniforms(renderPass);
        renderPass.setUniform("DynamicTransforms", renderType.dynamicTransforms());
        for (PreparedRenderType.Texture texture : renderType.textures()) {
            renderPass.setUniform(texture.name(), texture.textureView(), texture.sampler());
        }

        renderPass.setIndexBuffer(info.indexBuffer(), info.indexType());
        return true;
    }
}
