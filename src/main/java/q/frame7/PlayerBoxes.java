package q.frame7;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.UvMapping;
import net.minecraft.util.ARGB;
import org.joml.Matrix4f;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;

public final class PlayerBoxes {
    private static final RenderPipeline[] ARMOR = {
        RenderPipelines.ARMOR_CUTOUT_NO_CULL,
        RenderPipelines.ARMOR_CUTOUT_NO_CULL_GLINT,
        RenderPipelines.ARMOR_DECAL_CUTOUT_NO_CULL,
        RenderPipelines.GLINT
    };
    private static final int LIMBS = 6;

    private static final VertexFormat BOX = VertexFormat.builder(1)
        .addAttribute("BoxRow0", GpuFormat.RGBA32_FLOAT)
        .addAttribute("BoxRow1", GpuFormat.RGBA32_FLOAT)
        .addAttribute("BoxRow2", GpuFormat.RGBA32_FLOAT)
        .addAttribute("BoxUv", GpuFormat.RG32_FLOAT)
        .addAttribute("BoxSize", GpuFormat.RGBA32_FLOAT)
        .addAttribute("BoxTint", GpuFormat.RGBA8_UNORM)
        .addAttribute("BoxLight", GpuFormat.RGBA8_UINT)
        .addAttribute("BoxForm", GpuFormat.RGBA8_UINT)
        .addAttribute("BoxUsed", GpuFormat.RGB32_UINT)
        .build();
    private static final int BOX_BYTES = BOX.getVertexSize();
    private static final int BOX_INDICES = 36;

    private static final int FAR_X = bits("1001 1001 0000 1001 1111 0110");
    private static final int FAR_Y = bits("0000 1111 0011 0011 0011 0011");
    private static final int FAR_Z = bits("1100 0011 0110 0000 1001 1111");
    private static final int[][] U = {{0, 1}, {1, 1}, {1, 1}, {2, 1}, {0, 0}, {0, 1}, {0, 1}, {1, 1}, {1, 1}, {1, 2}, {1, 2}, {2, 2}};
    private static final int[][] V = {{0, 0}, {0, 1}, {0, 1}, {0, 0}, {0, 1}, {1, 1}, {0, 1}, {1, 1}, {0, 1}, {1, 1}, {0, 1}, {1, 1}};

    private static final int[][] AXES = {{0, 2, 1}, {0, 2, 1}, {2, 1, 0}, {0, 1, 2}, {2, 1, 0}, {0, 1, 2}};
    private static final int FACES = 6;
    private static final int LEFT_IS_FAR = farFaces(0);
    private static final int TOP_IS_FAR = farFaces(1);
    private static final int WHOLE_FACE = 0x1010;
    private static final int[] WHOLE_BOX = {WHOLE_FACE | WHOLE_FACE << 16, WHOLE_FACE | WHOLE_FACE << 16, WHOLE_FACE | WHOLE_FACE << 16};
    private static final int WHOLE_SIZE = 0x01010100;

    static final String UNPACK = """
        layout(location = 0) in vec4 BoxRow0;
        layout(location = 1) in vec4 BoxRow1;
        layout(location = 2) in vec4 BoxRow2;
        layout(location = 3) in vec2 BoxUv;
        layout(location = 4) in vec4 BoxSize;
        layout(location = 5) in vec4 BoxTint;
        layout(location = 6) in uvec4 BoxLight;
        layout(location = 7) in uvec4 BoxForm;
        layout(location = 8) in uvec3 BoxUsed;

        const vec2 FRAME7_U[12] = vec2[12](%s);
        const vec2 FRAME7_V[12] = vec2[12](%s);

        float frame7_along(vec4 row, vec3 at) {
            return row.x * at.x + (row.y * at.y + (row.z * at.z + row.w));
        }

        void frame7_unpack() {
            int corner = BoxForm.x != 0u ? gl_VertexIndex ^ 3 : gl_VertexIndex;
            int face = corner >> 2;
            uvec3 size = BoxForm.yzw;
            uvec4 used = (uvec4(BoxUsed[face >> 1] >> ((face & 1) * 16)) >> uvec4(0, 4, 8, 12)) & 15u;
            uvec3 low = face < 2 ? uvec3(used.x, 0, used.z) : (face & 1) == 0 ? uvec3(0, used.z, used.x) : uvec3(used.x, used.z, 0);
            uvec3 high = face < 2 ? uvec3(used.y, size.y, used.w) : (face & 1) == 0 ? uvec3(size.x, used.w, used.y) : uvec3(used.y, used.w, size.z);
            bvec3 far = bvec3((%d >> corner) & 1, (%d >> corner) & 1, (%d >> corner) & 1);
            uvec3 texel = uvec3(far.x ? high.x : low.x, far.y ? high.y : low.y, far.z ? high.z : low.z);
            vec3 at = mix(vec3(texel) / vec3(size), vec3(1.0), equal(texel, size));
            Position = vec3(frame7_along(BoxRow0, at), frame7_along(BoxRow1, at), frame7_along(BoxRow2, at));

            vec2 along = face < 2 ? at.xz : (face & 1) == 0 ? at.zy : at.xy;
            along.x = ((%d >> face) & 1) != 0 ? 1.0 - along.x : along.x;
            along.y = ((%d >> face) & 1) != 0 ? 1.0 - along.y : along.y;
            vec2 u = FRAME7_U[face * 2] * (1.0 - along.x) + FRAME7_U[face * 2 + 1] * along.x;
            vec2 v = FRAME7_V[face * 2] * (1.0 - along.y) + FRAME7_V[face * 2 + 1] * along.y;
            UV0 = BoxUv + vec2(dot(u, BoxSize.xy), dot(v, BoxSize.zw));

            vec3 x = vec3(BoxRow0.x, BoxRow1.x, BoxRow2.x);
            vec3 y = vec3(BoxRow0.y, BoxRow1.y, BoxRow2.y);
            vec3 z = vec3(BoxRow0.z, BoxRow1.z, BoxRow2.z);
            vec3 east = cross(y, z);
            vec3 up = cross(z, x);
            vec3 south = cross(x, y);
            vec3 outward = face == 0 ? -up : face == 1 ? up : face == 2 ? -east : face == 3 ? -south : face == 4 ? east : south;
            Normal = trunc(normalize(outward) * sign(dot(x, east)) * 127.0) / 127.0;

            Color = BoxTint;
            UV1 = ivec2(BoxLight.xy);
            UV2 = ivec2(BoxLight.zw);
        }
        """.formatted(table(U), table(V), FAR_X, FAR_Y, FAR_Z, LEFT_IS_FAR, TOP_IS_FAR);

    private static final Reference2ObjectOpenHashMap<PlayerModel, Shape> SHAPES = new Reference2ObjectOpenHashMap<>();
    private static final List<Pass> PASSES = new ArrayList<>();
    private static final List<Pose> POSES = new ArrayList<>();
    private static final PoseStack STACK = new PoseStack();
    private static int posesUsed;
    @Nullable
    private static Boolean ready;

    public interface Wearer {
        @Nullable
        Pose frame7$pose();

        void frame7$setPose(Pose pose);

        ArmorPixels.@Nullable Worn frame7$worn(PlayerModel model);

        void frame7$wear(PlayerModel model, ArmorPixels.@Nullable Worn worn);
    }

    private PlayerBoxes() {
    }

    static VertexFormat boxFormat() {
        return BOX;
    }

    static List<RenderPipeline> pipelines() {
        List<RenderPipeline> all = new ArrayList<>(Arrays.asList(ARMOR));
        all.add(RenderPipelines.ENTITY_TRANSLUCENT);
        return all;
    }

    static void registerPipelines() {
        for (RenderPipeline pipeline : ARMOR) {
            Instanced.derive(pipeline, Instanced.BOX, BOX);
        }

        Instanced.derive(RenderPipelines.ENTITY_TRANSLUCENT, Instanced.BOX, BOX);
    }

    static void clear() {
        SHAPES.clear();
        PASSES.forEach(Pass::free);
        PASSES.clear();
        ready = null;
        SkinAtlas.clear();
        ArmorPixels.clear();
    }

    public static void startFrame() {
        posesUsed = 0;
        SkinAtlas.startFrame();
        ArmorPixels.startFrame();
    }

    public static boolean usable(boolean strict) {
        if (!Instanced.usable() || strict && Minecraft.getInstance().gameRenderer.useImprovedTransparency()) {
            return false;
        }

        if (ready == null) {
            ready = compiles(RenderPipelines.ENTITY_TRANSLUCENT) && Arrays.stream(ARMOR).allMatch(PlayerBoxes::compiles);
        }

        return ready;
    }

    private static boolean compiles(RenderPipeline pipeline) {
        RenderPipeline own = Instanced.derived(pipeline);
        return own != null && RenderSystem.getCompiledPipelineNullable(own) != null;
    }

    public static boolean add(ModelFeatureRenderer.Submit<?> submit, boolean strict) {
        int light = submit.lightCoords();
        int overlay = submit.overlayCoords();
        if (submit.model().getClass() != PlayerModel.class || submit.sheetedDecalPose() != null || ((light | overlay) & 0xFF00FF00) != 0) {
            return false;
        }

        RenderType renderType = submit.renderType();
        UvMapping uv = submit.uvMapping();
        UsedPixels pixels = null;
        if (strict) {
            if (renderType.pipeline() != RenderPipelines.ENTITY_TRANSLUCENT || uv != null || ARGB.alpha(submit.tintedColor()) != 255) {
                return false;
            }

            SkinAtlas.Cell skin = SkinAtlas.find(renderType);
            if (skin == null) {
                return false;
            }

            uv = skin;
            pixels = skin.used();
            renderType = RenderTypes.entityTranslucent(SkinAtlas.ID);
        } else if (!isArmor(renderType.pipeline())) {
            return false;
        }

        PlayerModel model = (PlayerModel) submit.model();
        Shape shape = SHAPES.get(model);
        if (shape == null) {
            SHAPES.put(model, shape = new Shape(model));
        }

        if (!shape.usable || !(submit.state() instanceof AvatarRenderState state)) {
            return false;
        }

        Pose pose = pose(submit.pose(), shape, model, state);
        if (!pose.usable) {
            return false;
        }

        if (!strict) {
            pixels = armorPixels((Wearer) state, model, renderType, uv);
        }

        float u = 0.0F;
        float v = 0.0F;
        float uScale = 1.0F;
        float vScale = 1.0F;
        if (uv != null) {
            u = uv.getU(0.0F);
            v = uv.getV(0.0F);
            uScale = uv.getU(1.0F) - u;
            vScale = uv.getV(1.0F) - v;
        }

        Pass pass = pass(renderType);
        int tint = ARGB.toABGR(submit.tintedColor());
        int packedLight = overlay & 0xFF | overlay >> 8 & 0xFF00 | (light & 0xFF) << 16 | (light & 0xFF0000) << 8;
        boolean sorted = strict && !Keyframes.building;
        if (sorted) {
            pose.sort(shape);
        }

        Cut cut = pixels == null ? shape.whole : pixels.cut(shape);
        for (int i = 0; i < LIMBS * 2; i++) {
            int part = sorted ? pose.order[i] : i;
            if ((pose.visible & 1 << part) != 0) {
                Box[] boxes = shape.parts[part];
                for (int box = 0; box < boxes.length; box++) {
                    int[] used = cut.used[part][box];
                    if (used != null) {
                        pass.add(pose.limbs, part / 2 * 12, boxes[box], used, u, v, uScale, vScale, tint, packedLight);
                    }
                }
            }
        }

        return true;
    }

    @Nullable
    private static UsedPixels armorPixels(Wearer wearer, PlayerModel model, RenderType renderType, @Nullable UvMapping uv) {
        ArmorPixels.Worn worn = wearer.frame7$worn(model);
        if (worn == null) {
            return null;
        }

        boolean known = uv != null ? worn.trimmed() : renderType.pipeline() == RenderPipelines.GLINT || worn.includes(renderType);
        if (known) {
            return worn.pixels();
        }

        wearer.frame7$wear(model, null);
        return null;
    }

    public static void flush(Instanced.Group group, boolean strict) {
        for (Pass pass : PASSES) {
            if (pass.count > 0) {
                StagedVertexBuffer.Draw draw = pass.write(group.frame7$buffer());
                if (Keyframes.building) {
                    Keyframes.noteBoxes(draw, pass.renderType);
                }
                if (strict) {
                    group.frame7$addFirst(draw, pass.prepared);
                } else {
                    group.frame7$add(draw, pass.prepared);
                }
            }
        }
    }

    private static boolean isArmor(RenderPipeline pipeline) {
        for (RenderPipeline armor : ARMOR) {
            if (armor == pipeline) {
                return true;
            }
        }

        return false;
    }

    private static Pass pass(RenderType renderType) {
        for (Pass pass : PASSES) {
            if (pass.renderType == renderType) {
                return pass;
            }
        }

        Pass pass = new Pass(renderType);
        PASSES.add(pass);
        return pass;
    }

    private static Pose pose(PoseStack.Pose at, Shape shape, PlayerModel model, AvatarRenderState state) {
        Wearer holder = (Wearer) state;
        Pose known = holder.frame7$pose();
        if (known != null && known.state == state && known.at.equals(at.pose()) && Arrays.equals(known.rest, shape.rest)) {
            return known;
        }

        if (posesUsed == POSES.size()) {
            POSES.add(new Pose());
        }

        Pose pose = POSES.get(posesUsed++);
        pose.read(at, shape, model, state);
        holder.frame7$setPose(pose);
        return pose;
    }

    private static int bits(String corners) {
        return Integer.parseInt(new StringBuilder(corners.replace(" ", "")).reverse().toString(), 2);
    }

    private static int farFaces(int direction) {
        int faces = 0;
        for (int face = 0; face < FACES; face++) {
            int topLeft = face * 4 + 1;
            faces |= (far(AXES[face][direction]) >> topLeft & 1) << face;
        }

        return faces;
    }

    private static int far(int axis) {
        return axis == 0 ? FAR_X : axis == 1 ? FAR_Y : FAR_Z;
    }

    private static String table(int[][] values) {
        StringBuilder text = new StringBuilder();
        for (int[] value : values) {
            text.append(text.isEmpty() ? "" : ", ").append("vec2(").append(value[0]).append(", ").append(value[1]).append(")");
        }

        return text.toString();
    }

    public static final class Pose {
        private final Matrix4f at = new Matrix4f();
        private final float[] limbs = new float[LIMBS * 12];
        private float @Nullable [] rest;
        @Nullable
        private AvatarRenderState state;
        private int visible;
        private boolean usable;
        private final int[] order = new int[LIMBS * 2];
        private final float[] distances = new float[LIMBS * 2];

        private void read(PoseStack.Pose from, Shape shape, PlayerModel model, AvatarRenderState newState) {
            this.state = newState;
            this.at.set(from.pose());
            this.rest = shape.rest;
            this.visible = 0;
            this.usable = true;
            model.setupAnim(newState);
            STACK.last().set(from);
            model.root().translateAndRotate(STACK);
            for (int limb = 0; limb < LIMBS; limb++) {
                ModelPart part = shape.limbs[limb];
                ModelPart layer = shape.layers[limb];
                if (!part.visible) {
                    continue;
                }

                if (moved(layer)) {
                    this.usable = false;
                    return;
                }

                this.visible |= part.skipDraw ? 0 : 1 << limb * 2;
                this.visible |= !layer.visible || layer.skipDraw ? 0 : 2 << limb * 2;
                STACK.pushPose();
                part.translateAndRotate(STACK);
                Matrix4f m = STACK.last().pose();
                int to = limb * 12;
                this.limbs[to] = m.m00();
                this.limbs[to + 1] = m.m10();
                this.limbs[to + 2] = m.m20();
                this.limbs[to + 3] = m.m30();
                this.limbs[to + 4] = m.m01();
                this.limbs[to + 5] = m.m11();
                this.limbs[to + 6] = m.m21();
                this.limbs[to + 7] = m.m31();
                this.limbs[to + 8] = m.m02();
                this.limbs[to + 9] = m.m12();
                this.limbs[to + 10] = m.m22();
                this.limbs[to + 11] = m.m32();
                STACK.popPose();
            }
        }

        private void sort(Shape shape) {
            for (int part = 0; part < LIMBS * 2; part++) {
                float distance = (this.visible & 1 << part) != 0 && shape.parts[part].length > 0 ? this.distance(part / 2 * 12, shape.parts[part][0]) : 0.0F;
                int to = part;
                while (to > 0 && this.distances[to - 1] < distance) {
                    this.distances[to] = this.distances[to - 1];
                    this.order[to] = this.order[to - 1];
                    to--;
                }

                this.distances[to] = distance;
                this.order[to] = part;
            }
        }

        private float distance(int at, Box box) {
            float x = box.x + box.dx * 0.5F;
            float y = box.y + box.dy * 0.5F;
            float z = box.z + box.dz * 0.5F;
            float sum = 0.0F;
            for (int row = at; row < at + 12; row += 4) {
                float along = this.limbs[row] * x + this.limbs[row + 1] * y + this.limbs[row + 2] * z + this.limbs[row + 3];
                sum += along * along;
            }

            return sum;
        }

        private static boolean moved(ModelPart layer) {
            return layer.x != 0.0F || layer.y != 0.0F || layer.z != 0.0F
                || layer.xRot != 0.0F || layer.yRot != 0.0F || layer.zRot != 0.0F
                || layer.xScale != 1.0F || layer.yScale != 1.0F || layer.zScale != 1.0F;
        }
    }

    static final class Cut {
        final Shape shape;
        private final int[][][] used = new int[LIMBS * 2][][];

        Cut(Shape shape, @Nullable UsedPixels pixels) {
            this.shape = shape;
            for (int part = 0; part < this.used.length; part++) {
                Box[] boxes = shape.parts[part];
                this.used[part] = new int[boxes.length][];
                for (int box = 0; box < boxes.length; box++) {
                    this.used[part][box] = pixels == null || boxes[box].size == WHOLE_SIZE ? WHOLE_BOX : cut(boxes[box], pixels);
                }
            }
        }

        private static int @Nullable [] cut(Box box, UsedPixels pixels) {
            int[] size = {box.size >> 8 & 0xFF, box.size >> 16 & 0xFF, box.size >> 24 & 0xFF};
            int[][] low = new int[FACES][3];
            int[][] high = new int[FACES][3];
            for (int face = 0; face < FACES; face++) {
                int across = AXES[face][0];
                int down = AXES[face][1];
                Arrays.fill(low[face], 16);
                for (int x = 0; x < size[across]; x++) {
                    for (int y = 0; y < size[down]; y++) {
                        if (box.any(pixels, face, (x + 0.5F) / size[across], (y + 0.5F) / size[down])) {
                            low[face][across] = Math.min(low[face][across], x);
                            high[face][across] = Math.max(high[face][across], x + 1);
                            low[face][down] = Math.min(low[face][down], y);
                            high[face][down] = Math.max(high[face][down], y + 1);
                        }
                    }
                }
            }

            while (joinEdges(size, low, high)) {
            }

            int[] used = new int[FACES / 2];
            for (int face = 0; face < FACES; face++) {
                int across = AXES[face][0];
                int down = AXES[face][1];
                if (high[face][across] > 0) {
                    int range = low[face][across] | high[face][across] << 4 | low[face][down] << 8 | high[face][down] << 12;
                    used[face >> 1] |= range << (face & 1) * 16;
                }
            }

            return used[0] == 0 && used[1] == 0 && used[2] == 0 ? null : used;
        }

        private static boolean joinEdges(int[] size, int[][] low, int[][] high) {
            boolean changed = false;
            for (int a = 0; a < FACES; a++) {
                for (int b = a + 1; b < FACES; b++) {
                    int facingA = AXES[a][2];
                    int facingB = AXES[b][2];
                    if (facingA == facingB || !reaches(b, a, size, low, high) || !reaches(a, b, size, low, high)) {
                        continue;
                    }

                    int edge = 3 - facingA - facingB;
                    int from = Math.min(low[a][edge], low[b][edge]);
                    int to = Math.max(high[a][edge], high[b][edge]);
                    boolean overlap = low[a][edge] < high[b][edge] && low[b][edge] < high[a][edge];
                    if (overlap && (low[a][edge] != low[b][edge] || high[a][edge] != high[b][edge])) {
                        low[a][edge] = low[b][edge] = from;
                        high[a][edge] = high[b][edge] = to;
                        changed = true;
                    }
                }
            }

            return changed;
        }

        private static boolean reaches(int face, int other, int[] size, int[][] low, int[][] high) {
            int axis = AXES[other][2];
            boolean far = (far(axis) >> other * 4 & 1) != 0;
            return high[face][axis] > 0 && (far ? high[face][axis] == size[axis] : low[face][axis] == 0);
        }
    }

    static final class Shape {
        private final ModelPart[] limbs;
        private final ModelPart[] layers;
        private final Box[][] parts = new Box[LIMBS * 2][];
        private final float[] rest = new float[LIMBS * 9];
        private final Cut whole;
        private boolean usable;

        private Shape(PlayerModel model) {
            this.limbs = new ModelPart[]{model.head, model.body, model.rightArm, model.leftArm, model.rightLeg, model.leftLeg};
            this.layers = new ModelPart[]{model.hat, model.jacket, model.rightSleeve, model.leftSleeve, model.rightPants, model.leftPants};
            this.usable = model.root().isEmpty() && model.root().visible && hasOnly(model.root(), this.limbs);
            for (int limb = 0; limb < LIMBS; limb++) {
                PartPose pose = this.limbs[limb].getInitialPose();
                float[] values = {pose.x(), pose.y(), pose.z(), pose.xRot(), pose.yRot(), pose.zRot(), pose.xScale(), pose.yScale(), pose.zScale()};
                System.arraycopy(values, 0, this.rest, limb * 9, 9);
                this.usable &= hasOnly(this.limbs[limb], this.layers[limb]) && hasOnly(this.layers[limb]);
                this.parts[limb * 2] = this.boxes(this.limbs[limb]);
                this.parts[limb * 2 + 1] = this.boxes(this.layers[limb]);
            }

            this.whole = new Cut(this, null);
        }

        private static boolean hasOnly(ModelPart part, ModelPart... known) {
            for (ModelPart child : part.children.values()) {
                if (!Arrays.asList(known).contains(child) && !child.getAllParts().stream().allMatch(ModelPart::isEmpty)) {
                    return false;
                }
            }

            return true;
        }

        private Box[] boxes(ModelPart part) {
            Box[] boxes = new Box[part.cubes.size()];
            for (int i = 0; i < boxes.length; i++) {
                ModelPart.Cube cube = part.cubes.get(i);
                Box box = Box.of(cube, false);
                box = box != null ? box : Box.of(cube, true);
                if (box == null) {
                    this.usable = false;
                    return new Box[0];
                }

                boxes[i] = box;
            }

            return boxes;
        }
    }

    private record Box(
        float x, float y, float z, float dx, float dy, float dz, float u, float v, float uw, float ud, float vh, float vd, boolean mirror, int size
    ) {
        private static final int DOWN = 0;
        private static final int WEST = 2;
        private static final int NORTH = 3;

        @Nullable
        private static Box of(ModelPart.Cube cube, boolean mirror) {
            if (cube.polygons.length != 6) {
                return null;
            }

            float[] low = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE};
            float[] high = {-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
            for (ModelPart.Polygon polygon : cube.polygons) {
                if (polygon.vertices().length != 4) {
                    return null;
                }

                for (ModelPart.Vertex vertex : polygon.vertices()) {
                    float[] at = {vertex.worldX(), vertex.worldY(), vertex.worldZ()};
                    for (int axis = 0; axis < 3; axis++) {
                        low[axis] = Math.min(low[axis], at[axis]);
                        high[axis] = Math.max(high[axis], at[axis]);
                    }
                }
            }

            int topLeft = mirror ? 2 : 1;
            int bottomRight = mirror ? 0 : 3;
            ModelPart.Vertex[] down = cube.polygons[DOWN].vertices();
            ModelPart.Vertex[] west = cube.polygons[WEST].vertices();
            ModelPart.Vertex[] north = cube.polygons[NORTH].vertices();
            float u = west[topLeft].u();
            float v = down[topLeft].v();
            float uw = north[bottomRight].u() - north[topLeft].u();
            float ud = west[bottomRight].u() - u;
            float vh = north[bottomRight].v() - north[topLeft].v();
            float vd = down[bottomRight].v() - v;
            Box box = new Box(
                mirror ? high[0] : low[0],
                low[1],
                low[2],
                mirror ? low[0] - high[0] : high[0] - low[0],
                high[1] - low[1],
                high[2] - low[2],
                u,
                v,
                uw,
                ud,
                vh,
                vd,
                mirror,
                size(uw, ud, vh, vd)
            );
            return box.matches(cube) ? box : null;
        }

        private static int size(float uw, float ud, float vh, float vd) {
            float width = uw * UsedPixels.SIZE;
            float depth = ud * UsedPixels.SIZE;
            float height = vh * depth / vd;
            if (!isPixels(width) || !isPixels(depth) || !isPixels(height)) {
                return WHOLE_SIZE;
            }

            return Math.round(width) << 8 | Math.round(height) << 16 | Math.round(depth) << 24;
        }

        private static boolean isPixels(float size) {
            return size > 0.5F && size < 15.5F && Math.abs(size - Math.round(size)) < 0.001F;
        }

        private boolean any(UsedPixels pixels, int face, float x, float y) {
            float across = (LEFT_IS_FAR >> face & 1) != 0 ? 1.0F - x : x;
            float down = (TOP_IS_FAR >> face & 1) != 0 ? 1.0F - y : y;
            int[] left = U[face * 2];
            int[] right = U[face * 2 + 1];
            int[] top = V[face * 2];
            int[] bottom = V[face * 2 + 1];
            float u = this.u + (left[0] * (1.0F - across) + right[0] * across) * this.uw + (left[1] * (1.0F - across) + right[1] * across) * this.ud;
            float v = this.v + (top[0] * (1.0F - down) + bottom[0] * down) * this.vh + (top[1] * (1.0F - down) + bottom[1] * down) * this.vd;
            float halfWidth = 0.5F;
            float halfHeight = 0.5F * this.vd / this.ud;
            float middleX = u * UsedPixels.SIZE;
            float middleY = v * UsedPixels.SIZE;
            return pixels.any(middleX - halfWidth, middleY - halfHeight, middleX + halfWidth, middleY + halfHeight);
        }

        private boolean matches(ModelPart.Cube cube) {
            if (this.dx == 0.0F || this.dy == 0.0F || this.dz == 0.0F) {
                return false;
            }

            for (int index = 0; index < 24; index++) {
                ModelPart.Vertex vertex = cube.polygons[index >> 2].vertices()[index & 3];
                int corner = this.mirror ? index ^ 3 : index;
                int face = corner >> 2;
                int edge = corner & 3;
                int[] uAt = U[face * 2 + (edge == 0 || edge == 3 ? 1 : 0)];
                int[] vAt = V[face * 2 + (edge >= 2 ? 1 : 0)];
                if (differs(vertex.worldX(), this.x + (FAR_X >> corner & 1) * this.dx)
                    || differs(vertex.worldY(), this.y + (FAR_Y >> corner & 1) * this.dy)
                    || differs(vertex.worldZ(), this.z + (FAR_Z >> corner & 1) * this.dz)
                    || differs(vertex.u(), this.u + uAt[0] * this.uw + uAt[1] * this.ud)
                    || differs(vertex.v(), this.v + vAt[0] * this.vh + vAt[1] * this.vd)) {
                    return false;
                }
            }

            return true;
        }

        private static boolean differs(float a, float b) {
            return Math.abs(a - b) > 1.0E-5F;
        }
    }

    private static final class Pass {
        private final RenderType renderType;
        private long address;
        private int capacity;
        private int count;
        @Nullable
        private PreparedRenderType prepared;

        private Pass(RenderType renderType) {
            this.renderType = renderType;
        }

        private void add(float[] limbs, int at, Box box, int[] used, float u, float v, float uScale, float vScale, int tint, int light) {
            if (this.count == this.capacity) {
                this.capacity = Math.max(64, this.capacity * 2);
                this.address = MemoryUtil.nmemReallocChecked(this.address, (long) this.capacity * BOX_BYTES);
            }

            long to = this.address + (long) this.count++ * BOX_BYTES;
            for (int row = 0; row < 3; row++) {
                int from = at + row * 4;
                float a = limbs[from];
                float b = limbs[from + 1];
                float c = limbs[from + 2];
                long rowTo = to + row * 16L;
                MemoryUtil.memPutFloat(rowTo, a * box.dx);
                MemoryUtil.memPutFloat(rowTo + 4, b * box.dy);
                MemoryUtil.memPutFloat(rowTo + 8, c * box.dz);
                MemoryUtil.memPutFloat(rowTo + 12, a * box.x + (b * box.y + (c * box.z + limbs[from + 3])));
            }

            MemoryUtil.memPutFloat(to + 48, u + box.u * uScale);
            MemoryUtil.memPutFloat(to + 52, v + box.v * vScale);
            MemoryUtil.memPutFloat(to + 56, box.uw * uScale);
            MemoryUtil.memPutFloat(to + 60, box.ud * uScale);
            MemoryUtil.memPutFloat(to + 64, box.vh * vScale);
            MemoryUtil.memPutFloat(to + 68, box.vd * vScale);
            MemoryUtil.memPutInt(to + 72, tint);
            MemoryUtil.memPutInt(to + 76, light);
            MemoryUtil.memPutInt(to + 80, (used == WHOLE_BOX ? WHOLE_SIZE : box.size) | (box.mirror ? 1 : 0));
            MemoryUtil.memPutInt(to + 84, used[0]);
            MemoryUtil.memPutInt(to + 88, used[1]);
            MemoryUtil.memPutInt(to + 92, used[2]);
        }

        private StagedVertexBuffer.Draw write(StagedVertexBuffer buffer) {
            PreparedRenderType own = Instanced.prepare(this.renderType);
            int boxes = this.count;
            this.prepared = own;
            this.count = 0;
            StagedVertexBuffer.Draw draw = buffer.appendDraw(BOX, this.renderType.primitiveTopology());
            MemoryUtil.memCopy(this.address, Instanced.append(buffer, draw, boxes, BOX_INDICES), (long) boxes * BOX_BYTES);
            ((Instanced.Holder) draw).frame7$setDrawing((renderPass, info) -> {
                if (Instanced.bind(own, renderPass, info)) {
                    renderPass.setVertexBuffer(0, info.vertexBuffer().slice());
                    renderPass.drawIndexed(BOX_INDICES, boxes, 0, 0, info.baseVertex());
                }
            });
            return draw;
        }

        private void free() {
            MemoryUtil.nmemFree(this.address);
            this.address = 0;
            this.capacity = 0;
            this.count = 0;
        }
    }
}
