package q.frame7;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import net.caffeinemc.mods.sodium.api.util.NormI8;
import net.caffeinemc.mods.sodium.client.model.quad.properties.ModelQuadFacing;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.buffers.ChunkModelBuilder;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.material.Material;
import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.TranslucentGeometryCollector;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkVertexEncoder.Vertex;

public final class FlatWater {
    static final boolean ON = Boolean.parseBoolean(System.getProperty("frame7.water", "true"));
    public static volatile boolean merging = true;
    static volatile double from = Double.parseDouble(System.getProperty("frame7.waterFrom", "48"));
    public static final AtomicLong in = new AtomicLong(), out = new AtomicLong(), mixed = new AtomicLong();
    private static final int MERGED = 0x80;

    private record Kind(int facing, boolean flip, float y, int color, float ao, int light, float u0, float v0, float u1, float v1) {
    }

    private static final class Held {
        final Map<Kind, Vertex[][]> kinds = new LinkedHashMap<>();
        final MemorySegment scratch = Arena.ofAuto().allocate(80, 8);
        final int[] words = new int[20];
        ChunkModelBuilder builder;
        TranslucentGeometryCollector collector;
        Material material;
        boolean on;
    }

    private static final ThreadLocal<Held> HELD = ThreadLocal.withInitial(Held::new);

    private FlatWater() {
    }

    static void begin(boolean possible, double distance) {
        Held held = HELD.get();
        held.kinds.clear();
        held.collector = null;
        held.on = possible && ON && merging && distance >= from * from;
    }

    public static boolean on() {
        return HELD.get().on;
    }

    public static boolean hold(ChunkModelBuilder builder, TranslucentGeometryCollector collector, Material material, ModelQuadFacing facing, boolean flip, Vertex[] corners) {
        if (facing != ModelQuadFacing.POS_Y && facing != ModelQuadFacing.NEG_Y) {
            return false;
        }
        Vertex a = corners[0];
        float x = Float.MAX_VALUE, z = Float.MAX_VALUE;
        for (Vertex c : corners) {
            if (c.color != a.color || c.ao != a.ao || c.light != a.light || c.y != a.y) {
                return false;
            }
            x = Math.min(x, c.x);
            z = Math.min(z, c.z);
        }
        int cellX = (int) x, cellZ = (int) z;
        if (cellX != x || cellZ != z || cellX < 0 || cellX > 15 || cellZ < 0 || cellZ > 15) {
            return false;
        }
        float u0 = 0, v0 = 0, u1 = 0, v1 = 0;
        for (Vertex c : corners) {
            if (c.x == x && c.z == z) {
                u0 = c.u;
                v0 = c.v;
            } else if (c.x == x + 1 && c.z == z + 1) {
                u1 = c.u;
                v1 = c.v;
            }
        }
        for (Vertex c : corners) {
            if (c.x != x && c.x != x + 1 || c.z != z && c.z != z + 1 || c.u != (c.x == x ? u0 : u1) || c.v != (c.z == z ? v0 : v1)) {
                return false;
            }
        }
        if (u1 <= u0 || v1 <= v0) {
            return false;
        }

        Held held = HELD.get();
        Vertex[][] grid = held.kinds.computeIfAbsent(new Kind(facing.ordinal(), flip, a.y, a.color, a.ao, a.light, u0, v0, u1, v1), k -> new Vertex[256][]);
        int cell = cellZ << 4 | cellX;
        if (grid[cell] != null) {
            return false;
        }
        held.builder = builder;
        held.collector = collector;
        held.material = material;
        Vertex[] copy = Vertex.uninitializedQuad();
        for (int i = 0; i < 4; i++) {
            Vertex.copyVertexTo(corners[i], copy[i]);
        }
        grid[cell] = copy;
        return true;
    }

    static void flush() {
        Held held = HELD.get();
        if (!held.on || held.collector == null) {
            return;
        }
        held.on = false;
        boolean alone = ((Faces) held.collector).frame7$onlyUpAndDown();
        held.kinds.forEach((kind, grid) -> {
            for (int z = 0; z < 16; z++) {
                for (int x = 0; x < 16; x++) {
                    if (grid[z << 4 | x] != null) {
                        rectangle(held, kind, grid, x, z, alone);
                    }
                }
            }
        });
        held.kinds.clear();
        held.collector = null;
    }

    public interface Faces {
        boolean frame7$onlyUpAndDown();
    }

    private static void rectangle(Held held, Kind kind, Vertex[][] grid, int x, int z, boolean alone) {
        int w = 1, h = 1;
        if (alone) {
            while (x + w < 16 && grid[z << 4 | x + w] != null) {
                w++;
            }
            grow:
            while (z + h < 16) {
                for (int i = 0; i < w; i++) {
                    if (grid[z + h << 4 | x + i] == null) {
                        break grow;
                    }
                }
                h++;
            }
        }
        ModelQuadFacing facing = ModelQuadFacing.VALUES[kind.facing()];
        var buffer = held.builder.getVertexBuffer(facing);
        MergedFaces.Sink sink = (MergedFaces.Sink) buffer;
        Vertex[] face = grid[z << 4 | x];
        int[] words = held.words;
        if (w * h > 1) {
            sink.frame7$encoder().write(held.scratch.address(), held.material.bits(), face, sink.frame7$section());
            MemorySegment.copy(held.scratch, ValueLayout.JAVA_INT_UNALIGNED, 0, words, 0, 20);
            if (!fits(words, face, x, z)) {
                w = 1;
                h = 1;
            }
        }
        for (int j = 0; j < h; j++) {
            Arrays.fill(grid, z + j << 4 | x, (z + j << 4 | x) + w, null);
        }
        in.addAndGet(w * h);
        out.incrementAndGet();
        if (!alone) {
            mixed.incrementAndGet();
        }

        int sizes = w - 1 | h - 1 << 4, spans = 0;
        if (w * h > 1) {
            spans = span(words, face, x, true) | span(words, face, z, false) << 4;
            for (Vertex c : face) {
                c.x += c.x == x ? 0 : w - 1;
                c.z += c.z == z ? 0 : h - 1;
            }
        }
        int normal = facing.getPackedAlignedNormal();
        if (held.collector.appendQuad(face, facing, kind.flip() ? NormI8.flipPacked(normal) : normal)) {
            return;
        }
        if (w * h == 1) {
            buffer.push(face, held.material);
            return;
        }

        sink.frame7$encoder().write(held.scratch.address(), held.material.bits(), face, sink.frame7$section());
        MemorySegment.copy(held.scratch, ValueLayout.JAVA_INT_UNALIGNED, 0, words, 0, 20);
        for (int i = 0; i < 4; i++) {
            int alongX = sizes | (face[i].x == x ? 0 : 1 << 8) | (face[i].z == z ? 0 : 1 << 9);
            words[i * 5] |= alongX >>> 10 | spans >>> 10 << 20;
            words[i * 5 + 1] |= alongX & 1023 | (spans & 1023) << 20;
            words[i * 5 + 4] |= MERGED << 16;
        }
        sink.frame7$raw(words);
    }

    private static boolean fits(int[] words, Vertex[] face, int x, int z) {
        for (int i = 0; i < 4; i++) {
            if ((words[i * 5] & 0x01F0001F) != 0 || (words[i * 5 + 1] & 0x3FF003FF) != 0 || (words[i * 5 + 4] >>> 16 & 0xC0) != 0) {
                return false;
            }
        }
        return span(words, face, x, true) >= 0 && span(words, face, z, false) >= 0;
    }

    private static int span(int[] words, Vertex[] face, int start, boolean alongX) {
        int low = 0, high = 0, shift = alongX ? 0 : 16;
        for (int i = 0; i < 4; i++) {
            int at = words[i * 5 + 3] >>> shift & 0x7FFF;
            if ((alongX ? face[i].x : face[i].z) == start) {
                low = at;
            } else {
                high = at;
            }
        }
        int size = high - low + 2;
        return low > 0 && high > low && Integer.bitCount(size) == 1 ? Integer.numberOfTrailingZeros(size) : -1;
    }

    public static final String DEFINE = "FRAME7_WATER";
    public static volatile boolean shader = true;
    static String widen(String source, String way) {
        String distance = "layout(location = 2) " + way + " vec2 v_FragDistance;", fade = "layout(location = 3) " + way + " float " + SodiumFit.FADE + ";";
        if (source.split(java.util.regex.Pattern.quote(distance), -1).length != 2 || source.split(java.util.regex.Pattern.quote(fade), -1).length != 2) {
            return null;
        }
        return source.replace(distance, """

            #ifdef FRAME7_WATER
            layout(location = 2) WAY vec4 frame7_Wide2;
            #define v_FragDistance frame7_Wide2.xy
            #define frame7_Face frame7_Wide2.z
            #else
            """.replace("WAY", way) + distance + "\n#endif\n").replace(fade, """

            #ifdef FRAME7_WATER
            layout(location = 3) WAY vec4 frame7_Wide3;
            #define FADE frame7_Wide3.x
            #define frame7_Origin frame7_Wide3.yzw
            #else
            """.replace("WAY", way).replace("FADE", SodiumFit.FADE) + fade + "\n#endif\n");
    }

    static final String SPAN = """
        #ifdef FRAME7_WATER
        // How much of the atlas a block covers. Sodium moves both ends one step inwards, and out again by a little less
        vec2 frame7_span(uint bits) {
            return vec2(uvec2((1u << (bits & 15u)) - 2u, (1u << ((bits >> 4u) & 15u)) - 2u)) / 32768.0 + 2.0 * u_TexCoordShrink;
        }
        #endif
        """;
    static final String VERTEX_FIRST = """
        #ifdef FRAME7_WATER
            bool frame7_water = (_material_params & 128u) != 0u;
            uvec3 frame7_raw = _deinterleave_u20x3(a_Position);
            if (frame7_water) {
                _vert_position.xz = vec2(frame7_raw.xz >> 15u) + VERTEX_OFFSET;
            }
        #endif
        """;
    static final String VERTEX_LAST = """
        #ifdef FRAME7_WATER
            frame7_Origin = vec3(0.0);
            frame7_Wide2.zw = vec2(0.0);
            if (frame7_water) {
                vec2 frame7_side = vec2(uvec2(frame7_raw.x >> 8u, frame7_raw.x >> 9u) & 1u);
                vec2 frame7_size = vec2(uvec2(frame7_raw.x, frame7_raw.x >> 4u) & 15u) + 1.0;
                uint frame7_spans = frame7_raw.z & 255u;
                v_FragDistance = v_TexCoord - frame7_side * frame7_span(frame7_spans);
                v_TexCoord = frame7_side * frame7_size;
                frame7_Origin = vec3(position.x - v_TexCoord.x, position.y, position.z - v_TexCoord.y);
                frame7_Face = float((frame7_raw.x & 255u) << 8u | frame7_spans);
            }
        #else
        """;
    static final String FRAGMENT = """
        #ifdef FRAME7_WATER
            vec4 color;
            frame7_FragDistance = v_FragDistance;
            vec2 frame7_dx = dFdx(v_TexCoord);
            vec2 frame7_dy = dFdy(v_TexCoord);
            if (frame7_Face > 0.5) {
                uint frame7_bits = uint(round(frame7_Face));
                vec2 frame7_last = vec2(uvec2(frame7_bits >> 8u, frame7_bits >> 12u) & 15u);
                vec2 frame7_scale = frame7_span(frame7_bits);
                vec2 frame7_uvAt = v_FragDistance + (v_TexCoord - clamp(floor(v_TexCoord), vec2(0.0), frame7_last)) * frame7_scale;
                vec2 du = frame7_dx * frame7_scale;
                vec2 dv = frame7_dy * frame7_scale;
                color = u_UseRGSS ? frame7_sampleRGSS(u_BlockTex, frame7_uvAt, u_TexelSize, du, dv) : sampleNearest(u_BlockTex, frame7_uvAt, u_TexelSize, du, dv, sqrt(du * du + dv * dv));
                frame7_FragDistance = getFragDistance(frame7_Origin + vec3(v_TexCoord.x, 0.0, v_TexCoord.y));
            } else {
                color = u_UseRGSS ? sampleRGSS(u_BlockTex, v_TexCoord, u_TexelSize) : sampleNearest(u_BlockTex, v_TexCoord, u_TexelSize);
            }
            color *= v_Color;
        #else
        """;
    static final String END = "\n#endif\n";
}
