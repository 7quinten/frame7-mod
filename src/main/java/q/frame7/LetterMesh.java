package q.frame7;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.PlainTextRenderable;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.joml.Math;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;

public final class LetterMesh {
    private static final boolean LITTLE_ENDIAN = ByteOrder.nativeOrder() == ByteOrder.LITTLE_ENDIAN;
    private static final int LIT_CORNER = 28;
    private static final int CORNER = 24;
    private static final int LIGHT = 0x00A500B7;

    private record Run(List<TextRenderable> letters, float[] positions, long[] textures, int[] colors) {
    }

    private final Run[] runs;

    private LetterMesh(Run[] runs) {
        this.runs = runs;
    }

    public static @Nullable LetterMesh of(Font.PreparedText text) {
        if (!LITTLE_ENDIAN) {
            return null;
        }

        List<TextRenderable> all = new ArrayList<>();
        text.visit(new Font.GlyphVisitor() {
            @Override
            public void acceptRenderable(TextRenderable renderable) {
                all.add(renderable);
            }
        });

        List<Run> runs = new ArrayList<>();
        for (int i = 0; i < all.size(); ) {
            int end = i + 1;
            while (end < all.size() && sameFont(all.get(i), all.get(end))) {
                end++;
            }

            Run run = write(all.subList(i, end));
            if (run == null) {
                return null;
            }

            runs.add(run);
            i = end;
        }

        return new LetterMesh(runs.toArray(new Run[0]));
    }

    private static boolean sameFont(TextRenderable a, TextRenderable b) {
        return !(a instanceof PlainTextRenderable) && !(b instanceof PlainTextRenderable)
            && a.renderType(Font.DisplayMode.NORMAL) == b.renderType(Font.DisplayMode.NORMAL)
            && a.renderType(Font.DisplayMode.SEE_THROUGH) == b.renderType(Font.DisplayMode.SEE_THROUGH)
            && a.renderType(Font.DisplayMode.POLYGON_OFFSET) == b.renderType(Font.DisplayMode.POLYGON_OFFSET);
    }

    private static @Nullable Run write(List<TextRenderable> letters) {
        try (ByteBufferBuilder memory = new ByteBufferBuilder(letters.size() * 8 * LIT_CORNER)) {
            BufferBuilder out = new BufferBuilder(memory, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_TEX_LIGHTMAP_COLOR);
            if (out.format != DefaultVertexFormat.POSITION_TEX_LIGHTMAP_COLOR) {
                return null;
            }

            Matrix4f inPlace = new Matrix4f();
            for (TextRenderable letter : letters) {
                letter.render(inPlace, out, LIGHT, false);
            }

            try (MeshData mesh = out.build()) {
                int corners = mesh == null ? 0 : mesh.drawState().vertexCount();
                float[] positions = new float[corners * 3];
                long[] textures = new long[corners];
                int[] colors = new int[corners];
                if (mesh != null) {
                    ByteBuffer bytes = mesh.vertexBuffer().order(ByteOrder.LITTLE_ENDIAN);
                    int start = bytes.position();
                    for (int i = 0; i < corners; i++) {
                        int at = start + i * LIT_CORNER;
                        positions[i * 3] = bytes.getFloat(at);
                        positions[i * 3 + 1] = bytes.getFloat(at + 4);
                        positions[i * 3 + 2] = bytes.getFloat(at + 8);
                        textures[i] = bytes.getLong(at + 12);
                        colors[i] = bytes.getInt(at + 24);
                        if (bytes.getInt(at + 20) != LIGHT) {
                            return null;
                        }
                    }
                }

                return new Run(List.copyOf(letters), positions, textures, colors);
            }
        }
    }

    public interface Writer {
        Matrix4fc frame7$pose();

        int frame7$light();

        Font.DisplayMode frame7$mode();

        VertexConsumer frame7$buffer(RenderType type);
    }

    public void write(Writer writer) {
        Font.DisplayMode mode = writer.frame7$mode();
        Matrix4fc pose = writer.frame7$pose();
        int light = writer.frame7$light();
        for (Run run : this.runs) {
            VertexConsumer to = writer.frame7$buffer(run.letters.getFirst().renderType(mode));
            if (to instanceof BufferBuilder out && canWriteTo(out)) {
                write(run, out, pose, light);
            } else {
                for (TextRenderable letter : run.letters) {
                    letter.render(pose, to, light, false);
                }
            }
        }
    }

    private static boolean canWriteTo(BufferBuilder out) {
        VertexFormat format = out.format;
        return (format == DefaultVertexFormat.POSITION_TEX_LIGHTMAP_COLOR || format == DefaultVertexFormat.POSITION_TEX_COLOR)
            && out.primitiveTopology == PrimitiveTopology.QUADS;
    }

    private static void write(Run run, BufferBuilder out, Matrix4fc pose, int light) {
        int corners = run.colors.length;
        if (corners == 0) {
            return;
        }

        boolean lit = out.vertexSize == LIT_CORNER;
        int size = lit ? LIT_CORNER : CORNER;
        float m00 = pose.m00();
        float m01 = pose.m01();
        float m02 = pose.m02();
        float m10 = pose.m10();
        float m11 = pose.m11();
        float m12 = pose.m12();
        float m20 = pose.m20();
        float m21 = pose.m21();
        float m22 = pose.m22();
        float m30 = pose.m30();
        float m31 = pose.m31();
        float m32 = pose.m32();
        float[] positions = run.positions;
        long[] textures = run.textures;
        int[] colors = run.colors;
        out.endLastVertex();
        long to = out.buffer.reserve(corners * size);
        for (int i = 0, at = 0; i < corners; i++, at += 3, to += size) {
            float x = positions[at];
            float y = positions[at + 1];
            float z = positions[at + 2];
            MemoryUtil.memPutFloat(to, Math.fma(m00, x, Math.fma(m10, y, Math.fma(m20, z, m30))));
            MemoryUtil.memPutFloat(to + 4L, Math.fma(m01, x, Math.fma(m11, y, Math.fma(m21, z, m31))));
            MemoryUtil.memPutFloat(to + 8L, Math.fma(m02, x, Math.fma(m12, y, Math.fma(m22, z, m32))));
            MemoryUtil.memPutLong(to + 12L, textures[i]);
            if (lit) {
                MemoryUtil.memPutInt(to + 20L, light);
                MemoryUtil.memPutInt(to + 24L, colors[i]);
            } else {
                MemoryUtil.memPutInt(to + 20L, colors[i]);
            }
        }

        out.vertices += corners;
    }
}
