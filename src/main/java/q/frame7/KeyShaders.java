package q.frame7;

import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.ShaderSource;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import com.mojang.renderpearl.api.vertex.VertexFormatElement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

public final class KeyShaders {
    static final String PATH = "key";
    static final String UNIFORM = "Frame7Keys";

    private static final Pattern INPUT = Pattern.compile("(?m)^\\s*layout\\s*\\(\\s*location\\s*=\\s*\\d+\\s*\\)\\s*in\\s+(\\w+)\\s+(\\w+)\\s*;[^\\n]*$");
    private static final Pattern MAIN = Pattern.compile("void\\s+main\\s*\\(\\s*\\)\\s*\\{");
    private static final BindGroupLayout LAYOUT = BindGroupLayout.builder().withUniform(UNIFORM, UniformType.UNIFORM_BUFFER).build();

    private static final List<Layout> LAYOUTS = new ArrayList<>();
    private static final Map<RenderPipeline, Map<Integer, RenderPipeline>> PIPELINES = new IdentityHashMap<>();

    private KeyShaders() {
    }

    enum Blend {
        POSITION,
        NORMAL,
        ROW_X, ROW_Y, ROW_Z,
        PLAIN
    }

    static final class Layout {
        final int id;
        final VertexFormat source;
        final VertexFormat stored;
        final int sourceBytes;
        final int bytes;
        final boolean instanced;
        final String[] names;
        final Blend[] blends;
        final int[] from;
        final int[] size;
        final int[] slot1;
        final int[] slot2;
        final int tags;
        final boolean facing;
        final int[] rest;
        final KeyPacking packing;

        private Layout(int id, VertexFormat source, Map<String, Blend> blended, boolean facing) {
            this.facing = facing;
            this.id = id;
            this.source = source;
            this.sourceBytes = source.getVertexSize();
            this.instanced = source.getStepRate() != 0;
            VertexFormat.Builder builder = VertexFormat.builder(source.getStepRate());
            List<Integer> rest = new ArrayList<>();
            List<VertexFormatElement> blendedElements = new ArrayList<>();
            for (VertexFormatElement element : source.getElements()) {
                builder.addAttribute(inputName(element.name()), element.format());
                if (blended.containsKey(element.name())) {
                    blendedElements.add(element);
                } else {
                    rest.add(element.offset());
                    rest.add(element.offset() + element.format().blockSize());
                }
            }

            int count = blendedElements.size();
            this.names = new String[count];
            this.blends = new Blend[count];
            this.from = new int[count];
            this.size = new int[count];
            this.slot1 = new int[count];
            this.slot2 = new int[count];
            int at = this.sourceBytes;
            for (int i = 0; i < count; i++) {
                VertexFormatElement element = blendedElements.get(i);
                this.names[i] = element.name();
                this.blends[i] = blended.get(element.name());
                this.from[i] = element.offset();
                this.size[i] = element.format().blockSize();
                this.slot1[i] = at;
                builder.addAttribute(slotName(element.name(), 1), element.format());
                at += this.size[i];
                this.slot2[i] = at;
                builder.addAttribute(slotName(element.name(), 2), element.format());
                at += this.size[i];
            }

            if (facing) {
                for (int slot = 0; slot < 3; slot++, at += 12) {
                    builder.addAttribute(slotName(PIVOT, slot), GpuFormat.RGB32_FLOAT);
                }
            }

            this.tags = at;
            builder.addAttribute("Frame7Tags", GpuFormat.RGBA16_UINT);
            this.stored = builder.build();
            this.bytes = this.stored.getVertexSize();
            this.rest = merge(rest);
            this.packing = KeyPacking.forLayout(this);
        }

        int slotAt(int value, int slot) {
            return slot == 0 ? this.from[value] : slot == 1 ? this.slot1[value] : this.slot2[value];
        }

        int pivotAt(int slot) {
            return this.sourceBytes + slot * 12;
        }

        int indices(int items) {
            return this.instanced ? BOX_INDICES : items / 4 * 6;
        }

        private static int[] merge(List<Integer> ranges) {
            List<Integer> merged = new ArrayList<>();
            for (int i = 0; i < ranges.size(); i += 2) {
                int from = ranges.get(i);
                int to = ranges.get(i + 1);
                if (!merged.isEmpty() && merged.getLast() == from) {
                    merged.set(merged.size() - 1, to);
                } else {
                    merged.add(from);
                    merged.add(to);
                }
            }

            return merged.stream().mapToInt(Integer::intValue).toArray();
        }
    }

    static final int BOX_INDICES = 36;
    private static final String PIVOT = "Pivot";

    private static String inputName(String name) {
        return "Frame7In_" + name;
    }

    private static String slotName(String name, int slot) {
        return "Frame7_" + name + "_" + slot;
    }

    @Nullable
    static Layout layout(VertexFormat format, boolean blendUv) {
        VertexFormatElement position = format.contains("Position") ? format.getElement("Position") : null;
        if (position == null || position.format() != GpuFormat.RGB32_FLOAT || format.getStepRate() != 0 || format.getElements().size() > 11) {
            return null;
        }

        if (format.contains("Normal") && format.getElement("Normal").format().blockSize() != 4) {
            return null;
        }

        Map<String, Blend> blended = new LinkedHashMap<>();
        blended.put("Position", Blend.POSITION);
        if (format.contains("Normal")) {
            blended.put("Normal", Blend.NORMAL);
        }

        if (blendUv && format.contains("UV0") && format.getElement("UV0").format() == GpuFormat.RG32_FLOAT) {
            blended.put("UV0", Blend.PLAIN);
        }

        return find(format, blended);
    }

    @Nullable
    static Layout facingLayout(VertexFormat format) {
        VertexFormatElement position = format.contains("Position") ? format.getElement("Position") : null;
        if (position == null || position.format() != GpuFormat.RGB32_FLOAT || format.getStepRate() != 0 || format.getElements().size() > 11) {
            return null;
        }

        return find(format, Map.of(), true);
    }

    static Layout boxLayout(VertexFormat format) {
        Map<String, Blend> blended = new LinkedHashMap<>();
        blended.put("BoxRow0", Blend.ROW_X);
        blended.put("BoxRow1", Blend.ROW_Y);
        blended.put("BoxRow2", Blend.ROW_Z);
        return find(format, blended);
    }

    static Layout itemLayout() {
        return find(KeyItems.COPY, Map.of("CopyRow0", Blend.ROW_X, "CopyRow1", Blend.ROW_Y, "CopyRow2", Blend.ROW_Z));
    }

    private static Layout find(VertexFormat format, Map<String, Blend> blended) {
        return find(format, blended, false);
    }

    private static Layout find(VertexFormat format, Map<String, Blend> blended, boolean facing) {
        for (Layout layout : LAYOUTS) {
            if (layout.source == format && layout.facing == facing && layout.names.length == blended.size() && blended.keySet().containsAll(Arrays.asList(layout.names))) {
                return layout;
            }
        }

        Layout layout = new Layout(LAYOUTS.size(), format, blended, facing);
        LAYOUTS.add(layout);
        return layout;
    }

    static RenderPipeline derived(RenderPipeline from, Layout layout) {
        Map<Integer, RenderPipeline> known = PIPELINES.computeIfAbsent(from, f -> new java.util.HashMap<>());
        RenderPipeline existing = known.get(layout.id);
        if (existing != null) {
            return existing;
        }

        Map<ShaderType, Identifier> shaders = new EnumMap<>(from.getShaders());
        Identifier original = shaders.get(ShaderType.VERTEX);
        shaders.put(ShaderType.VERTEX, Identifier.fromNamespaceAndPath("frame7", PATH + layout.id + "/" + original.getNamespace() + "/" + original.getPath()));
        com.mojang.renderpearl.api.vertex.VertexFormat[] buffers = new com.mojang.renderpearl.api.vertex.VertexFormat[16];
        if (layout.source == KeyItems.COPY) {
            buffers[0] = itemCorners();
            buffers[1] = layout.stored;
        } else {
            buffers[0] = layout.stored;
        }
        List<BindGroupLayout> groups = new ArrayList<>(from.getBindGroupLayouts());
        groups.add(LAYOUT);
        ColorTargetState[] targets = from.getColorTargetStates().toArray(new ColorTargetState[0]);
        RenderPipeline.Snippet copy = new RenderPipeline.Snippet(
            shaders,
            Optional.of(from.getShaderDefines()),
            Optional.of(groups),
            targets,
            targets.length,
            Optional.ofNullable(from.getDepthStencilState()),
            Optional.of(from.getPolygonMode()),
            Optional.of(from.isCull()),
            buffers,
            Optional.of(from.getPrimitiveTopology()),
            from.pushConstantSize()
        );
        RenderPipeline own = RenderPipeline.builder(copy)
            .withLocation(Identifier.fromNamespaceAndPath("frame7", PATH + layout.id + "/" + from.getLocation().getNamespace() + "/" + from.getLocation().getPath()))
            .build();
        known.put(layout.id, own);
        return own;
    }

    static List<RenderPipeline> common() {
        List<RenderPipeline> all = new ArrayList<>();
        if (!Backend.openGl()) {
            return all;
        }

        Layout boxes = boxLayout(PlayerBoxes.boxFormat());
        for (RenderPipeline pipeline : PlayerBoxes.pipelines()) {
            RenderPipeline base = Instanced.derived(pipeline);
            if (base != null) {
                all.add(derived(base, boxes));
            }
        }

        RenderPipeline[] corners = {
            RenderPipelines.ITEM_CUTOUT, RenderPipelines.ITEM_CUTOUT_GLINT, RenderPipelines.TEXT, RenderPipelines.TEXT_SEE_THROUGH,
            RenderPipelines.ENTITY_TRANSLUCENT, RenderPipelines.ENTITY_SOLID, RenderPipelines.ENTITY_CUTOUT,
            RenderPipelines.ARMOR_CUTOUT_NO_CULL, RenderPipelines.ARMOR_CUTOUT_NO_CULL_GLINT
        };
        for (RenderPipeline pipeline : corners) {
            Layout layout = layout(pipeline.getVertexFormatBinding(0), false);
            if (layout != null) {
                all.add(derived(pipeline, layout));
            }
        }

        for (RenderPipeline pipeline : List.of(RenderPipelines.TEXT, RenderPipelines.TEXT_SEE_THROUGH)) {
            Layout layout = facingLayout(pipeline.getVertexFormatBinding(0));
            if (layout != null) {
                all.add(derived(pipeline, layout));
            }
        }

        Layout shadow = layout(RenderPipelines.ENTITY_SHADOW.getVertexFormatBinding(0), true);
        if (shadow != null) {
            all.add(derived(RenderPipelines.ENTITY_SHADOW, shadow));
        }

        for (RenderPipeline pipeline : List.of(RenderPipelines.ITEM_CUTOUT, RenderPipelines.ITEM_CUTOUT_GLINT)) {
            RenderPipeline base = Instanced.derived(pipeline);
            if (base != null) all.add(derived(base, itemLayout()));
        }
        return all;
    }

    @Nullable
    static String source(ShaderSource sources, String path) {
        int first = path.indexOf('/');
        int second = path.indexOf('/', first + 1);
        if (first < 0 || second < 0) {
            return null;
        }

        int id;
        try {
            id = Integer.parseInt(path.substring(PATH.length(), first));
        } catch (NumberFormatException e) {
            return null;
        }

        if (id < 0 || id >= LAYOUTS.size()) {
            return null;
        }

        Layout layout = LAYOUTS.get(id);
        String original = sources.getShader(Identifier.fromNamespaceAndPath(path.substring(first + 1, second), path.substring(second + 1)), ShaderType.VERTEX);
        if (original == null) {
            return null;
        }

        Map<String, String> types = new LinkedHashMap<>();
        Matcher input = INPUT.matcher(original);
        while (input.find()) {
            types.putIfAbsent(input.group(2), input.group(1));
        }

        if (!types.containsKey(layout.facing ? "Position" : layout.names[0])) {
            return null;
        }

        StringBuilder replaced = new StringBuilder();
        Matcher inputs = INPUT.matcher(original);
        boolean firstInput = true;
        while (inputs.find()) {
            boolean insert = firstInput && (layout.source != KeyItems.COPY || inputs.group(2).equals("MeshPosition"));
            inputs.appendReplacement(replaced, insert ? MARKER : "");
            if (insert) firstInput = false;
        }

        inputs.appendTail(replaced);
        String body = replaced.toString();
        Matcher main = MAIN.matcher(body);
        int end = body.lastIndexOf('}');
        int marker = body.indexOf(MARKER);
        if (!main.find() || end < main.end() || marker < 0 || marker > main.start()) {
            return null;
        }

        StringBuilder head = new StringBuilder();
        int location = 0;
        boolean item = layout.source == KeyItems.COPY;
        if (item) {
            for (VertexFormatElement element : ItemMeshes.CORNER.getElements()) {
                if (!types.containsKey(element.name())) return null;
                head.append("layout(location = ").append(location++).append(") in ").append(types.get(element.name()))
                    .append(' ').append(inputName(element.name())).append(";\n");
            }
        }
        for (VertexFormatElement element : layout.source.getElements()) {
            String type = types.getOrDefault(element.name(), glslType(element.format()));
            head.append("layout(location = ").append(location++).append(") in ").append(type).append(' ').append(inputName(element.name())).append(";\n");
        }

        for (String name : layout.names) {
            if (!types.containsKey(name)) {
                continue;
            }

            for (int slot = 1; slot <= 2; slot++) {
                head.append("layout(location = ").append(location++).append(") in ").append(types.get(name)).append(' ').append(slotName(name, slot)).append(";\n");
            }
        }

        if (layout.facing) {
            for (int slot = 0; slot < 3; slot++) {
                head.append("layout(location = ").append(location++).append(") in vec3 ").append(slotName(PIVOT, slot)).append(";\n");
            }
        }

        head.append("layout(location = ").append(location).append(") in uvec4 Frame7Tags;\n");
        head.append("""
            layout(std140) uniform Frame7Keys {
                uvec4 Frame7Now[5];
                vec4 Frame7Blend[2];
                vec4 Frame7Offset;
                uvec4 Frame7Visible[8];
                vec4 Frame7Facing[3];
            };
            bool frame7_hidden;
            """);
        for (Map.Entry<String, String> entry : types.entrySet()) {
            head.append(entry.getValue()).append(' ').append(entry.getKey()).append(";\n");
        }

        StringBuilder keys = new StringBuilder("void frame7_keys() {\n");
        keys.append("""
                // Empty ranges have all four tags set to 0xffff. Mask before indexing.
                uint owner = (Frame7Tags.w >> 3u) & 1023u;
                uint word = Frame7Visible[owner >> 7u][(owner >> 5u) & 3u];
                frame7_hidden = (word & (1u << (owner & 31u))) == 0u;
                if (frame7_hidden) return;
                uint level = min(Frame7Tags.w & 7u, 4u);
                uvec4 keys = Frame7Now[level];
                bool hasNow = Frame7Tags[keys.y] == keys.x;
                bool hasNext = Frame7Tags[keys.z] == keys.w;
                frame7_hidden = !hasNow && !hasNext;
                // With only one of the two, that one counts twice: a slot never written may hold anything, even NaN
                uint slotNow = hasNow ? keys.y : keys.z;
                uint slotNext = hasNext ? keys.z : keys.y;
                float blend = hasNow && hasNext ? Frame7Blend[level >> 2u][level & 3u] : 0.0;
            """);
        for (int i = 0; i < layout.names.length; i++) {
            String name = layout.names[i];
            String type = types.get(name);
            if (type == null) {
                continue;
            }

            String values = "frame7_" + name;
            keys.append("    ").append(type).append(' ').append(values).append("[3] = ").append(type).append("[3](")
                .append(inputName(name)).append(", ").append(slotName(name, 1)).append(", ").append(slotName(name, 2)).append(");\n");
            keys.append("    ").append(name).append(" = mix(").append(values).append("[slotNow], ").append(values).append("[slotNext], blend);\n");
            switch (layout.blends[i]) {
                case POSITION -> keys.append("    ").append(name).append(" += Frame7Offset.xyz;\n");
                case NORMAL -> keys.append("    ").append(name).append(" = dot(").append(name).append(", ").append(name).append(") > 1.0e-8 ? normalize(")
                    .append(name).append(") : ").append(values).append("[slotNext];\n");
                case ROW_X -> keys.append("    ").append(name).append(".w += Frame7Offset.x;\n");
                case ROW_Y -> keys.append("    ").append(name).append(".w += Frame7Offset.y;\n");
                case ROW_Z -> keys.append("    ").append(name).append(".w += Frame7Offset.z;\n");
                case PLAIN -> {
                }
            }
        }

        List<String> blendedNames = Arrays.asList(layout.names);
        for (String name : types.keySet()) {
            if (blendedNames.contains(name)) {
                continue;
            }

            if (item && name.startsWith("CopyTint")) {
                keys.append("    ").append(name).append(" = vec4((uvec4(Frame7In_CopyColors[")
                    .append(name.charAt(name.length() - 1)).append("]) >> uvec4(0,8,16,24)) & 255u) / 255.0;\n");
            } else if (item && (name.equals("CopyLight") || name.equals("CopyOverlay"))) {
                keys.append("    ").append(name).append(" = Frame7In_CopyData.").append(name.equals("CopyLight") ? "zw" : "xy").append(";\n");
            } else if (layout.source.contains(name) || (item && ItemMeshes.CORNER.contains(name))) {
                keys.append("    ").append(name).append(" = ").append(inputName(name)).append(";\n");
            } else {
                keys.append("    ").append(name).append(" = ").append(types.get(name)).append("(0);\n");
            }
        }

        if (layout.facing) {
            keys.append("    vec3 frame7_pivot[3] = vec3[3](").append(slotName(PIVOT, 0)).append(", ").append(slotName(PIVOT, 1)).append(", ")
                .append(slotName(PIVOT, 2)).append(");\n");
            keys.append("    Position = mix(frame7_pivot[slotNow], frame7_pivot[slotNext], blend) + Frame7Offset.xyz")
                .append(" + mat3(Frame7Facing[0].xyz, Frame7Facing[1].xyz, Frame7Facing[2].xyz) * Position;\n");
        }

        keys.append("}\n");
        String skip = "    if (frame7_hidden) {\n        gl_Position = vec4(0.0, 0.0, 2.0, 1.0);\n        return;\n    }\n";
        return body.substring(0, marker) + head + body.substring(marker + MARKER.length(), main.start()) + keys
            + "\nvoid main() {\n    frame7_keys();\n" + skip + body.substring(main.end(), end) + body.substring(end);
    }

    static VertexFormat itemCorners() {
        VertexFormat.Builder builder = VertexFormat.builder(0);
        for (VertexFormatElement element : ItemMeshes.CORNER.getElements()) {
            builder.addAttribute(inputName(element.name()), element.format());
        }
        return builder.build();
    }

    private static final String MARKER = "FRAME7_KEY_INPUTS";

    private static String glslType(GpuFormat format) {
        int count = format.componentCount();
        String prefix = switch (format.componentType()) {
            case UINT_8, UINT_16, UINT_32 -> "u";
            case SINT_8, SINT_16, SINT_32 -> "i";
            default -> "";
        };
        if (count == 1) {
            return prefix.equals("u") ? "uint" : prefix.equals("i") ? "int" : "float";
        }

        return prefix + "vec" + count;
    }
}
