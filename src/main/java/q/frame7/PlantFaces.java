package q.frame7;

import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.util.concurrent.atomic.AtomicLong;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkVertexEncoder;

final class PlantFaces {
    static final boolean ON = Boolean.parseBoolean(System.getProperty("frame7.plants", "true"));
    static volatile boolean near = Boolean.parseBoolean(System.getProperty("frame7.plantsNear", "true"));
    private static final int SPAN = 29491;
    private static final int PAIR = 64, RIGHT = 32, POS_X = 16, POS_Z = 8;
    private int[] previous = new int[20], current = new int[20];
    private boolean waiting;

    static final AtomicLong paired = new AtomicLong(), alone = new AtomicLong();

    static volatile boolean stacking = Boolean.parseBoolean(System.getProperty("frame7.plantStacks", "true"));
    static volatile double stackFrom = Double.parseDouble(System.getProperty("frame7.plantStacksFrom", "96"));
    boolean stacks;
    int less;
    static final AtomicLong stacked = new AtomicLong();
    private static final int STACK = 0x80;
    private static final int TOP = 32;

    private static final class Column {
        final int[] face = new int[20];
        int height, light, step;
    }

    private final Column[] columns = new Column[512];
    private final int[] open = new int[512];
    private int opened;

    private boolean stack(MergedFaces.Sink sink, int[] face) {
        int light = face[4] & 0xFFFF;
        if ((light & 0x0F0F) != 0x0808 || (face[9] & 0xFFFF) != light || (face[14] & 0xFFFF) != light || (face[19] & 0xFFFF) != light
            || (face[2] & face[7] & face[12] & face[17] & 0xFFFFFF) != 0xFFFFFF
            || face[3] >>> 16 != face[18] >>> 16 || face[8] >>> 16 != face[13] >>> 16) {
            return false;
        }
        int x = (Math.min(coord(face, 5, 0), coord(face, 10, 0)) >> 15) - 8, z = (Math.min(coord(face, 5, 20), coord(face, 10, 20)) >> 15) - 8;
        if ((x | z) < 0 || x > 15 || z > 15) {
            return false;
        }

        int turned = face[4] >>> 16 & (POS_X | POS_Z);
        int at = (turned == 0 || turned == (POS_X | POS_Z) ? 256 : 0) | z << 4 | x;
        Column column = columns[at];
        if (column == null) {
            column = columns[at] = new Column();
        }
        if (column.height > 0) {
            if (this.grows(column, face, light)) {
                stacked.incrementAndGet();
                less++;
                return true;
            }
            write(sink, column);
        } else {
            open[opened++] = at;
        }
        System.arraycopy(face, 0, column.face, 0, 20);
        column.height = 1;
        column.light = light;
        column.step = 0;
        return true;
    }

    private boolean grows(Column column, int[] face, int light) {
        int[] below = column.face;
        if (column.height == 16 || below[0] != face[5] || below[1] != face[6] || below[15] != face[10] || below[16] != face[11]) {
            return false;
        }
        for (int i = 0; i < 20; i += 5) {
            if (below[i + 2] != face[i + 2] || below[i + 3] != face[i + 3] || below[i + 4] >>> 16 != face[i + 4] >>> 16) {
                return false;
            }
        }
        int step = (light >>> 12) - (column.light >>> 12) - (column.height - 1) * column.step;
        if ((light & 0xFF) != (column.light & 0xFF) || (column.height == 1 ? step < -1 || step > 1 : step != column.step)) {
            return false;
        }
        column.step = step;
        column.height++;
        below[0] = face[0];
        below[1] = face[1];
        below[15] = face[15];
        below[16] = face[16];
        return true;
    }

    private static void write(MergedFaces.Sink sink, Column column) {
        int[] face = column.face;
        if (column.height > 1) {
            int info = column.height - 1 | (column.step & 3) << 6;
            for (int i = 0; i < 4; i++) {
                boolean top = i == 0 || i == 3;
                int other = face[(top ? 8 : 3)] >>> 16;
                face[i * 5 + 2] = face[i * 5 + 2] & 0xFF000000 | (info | (top ? TOP : 0)) << 16 | other;
                face[i * 5 + 4] |= STACK << 16;
            }
        }
        sink.frame7$raw(face);
        column.height = 0;
    }

    void start() {
        waiting = false;
        less = 0;
        for (int i = 0; i < opened; i++) {
            columns[open[i]].height = 0;
        }
        opened = 0;
    }

    void push(MergedFaces.Sink sink, MemorySegment scratch, ChunkVertexEncoder.Vertex[] vertices, int bits) {
        sink.frame7$encoder().write(scratch.address(), bits, vertices, sink.frame7$section());
        MemorySegment.copy(scratch, ValueLayout.JAVA_INT_UNALIGNED, 0, current, 0, 20);
        if (waiting) {
            int flags = pair(previous, current);
            if (flags != 0) {
                int widths = flags >>> 8;
                for (int i = 0; i < 4; i++) {
                    previous[i * 5 + 2] = previous[i * 5 + 2] & 0xFFFFFF | (255 - widths) << 24;
                    previous[i * 5 + 4] |= (flags & 0xFF | (i >= 2 ? RIGHT : 0)) << 16;
                }
                if (!stacks || !this.stack(sink, previous)) {
                    sink.frame7$raw(previous);
                }
                paired.incrementAndGet();
                less++;
                waiting = false;
                return;
            }
            sink.frame7$raw(previous);
            alone.incrementAndGet();
        }
        int[] swap = previous;
        previous = current;
        current = swap;
        waiting = true;
    }

    void finish(MergedFaces.Sink sink) {
        if (waiting) {
            sink.frame7$raw(previous);
            alone.incrementAndGet();
            waiting = false;
        }
        for (int i = 0; i < opened; i++) {
            write(sink, columns[open[i]]);
        }
        opened = 0;
    }

    private static int coord(int[] q, int p, int shift) {
        return ((q[p] >>> shift) & 1023) << 10 | ((q[p + 1] >>> shift) & 1023);
    }

    private static int pair(int[] a, int[] b) {
        for (int i = 0; i < 20; i += 5) {
            int j = 15 - i;
            if (a[i] != b[j] || a[i + 1] != b[j + 1] || a[i + 2] != b[i + 2]
                || a[i + 3] != b[i + 3] || a[i + 4] != b[i + 4] || (a[i + 4] & 0xF80000) != 0
                || a[i + 2] >>> 24 != 0xFF) {
                return 0;
            }
        }
        int top = coord(a, 0, 10), bottom = coord(a, 5, 10);
        if (top <= bottom || coord(a, 10, 10) != bottom || coord(a, 15, 10) != top) {
            return 0;
        }
        int dx = edge(a, 0), dz = edge(a, 20);
        int wx = Math.abs(dx) - (SPAN - 1), wz = Math.abs(dz) - (SPAN - 1);
        if (dx == 0 || dz == 0 || wx < 0 || wx > 2 || wz < 0 || wz > 2) {
            return 0;
        }
        return PAIR | (dx > 0 ? POS_X : 0) | (dz > 0 ? POS_Z : 0) | (wx + 3 * wz) << 8;
    }

    private static int edge(int[] a, int shift) {
        int left = coord(a, 0, shift), right = coord(a, 15, shift);
        return coord(a, 5, shift) == left && coord(a, 10, shift) == right ? right - left : 0;
    }

    static final String POSITION = "vec3 position = (_vert_position + translation) - u_CameraOffset;";
    static final String ORIENT = """
            if ((_material_params & 64u) != 0u) {
                // The exact width along each axis, in Sodium's 1/32768 block steps, kept in the colour's last byte
                uint frame7_widths = 255u - uint(round(_vert_color.a * 255.0));
                _vert_color.a = 1.0;
                vec2 dir = mix(vec2(-1.0), vec2(1.0), bvec2(_material_params & 16u, _material_params & 8u));
                vec2 span = dir * (vec2(float(29490u + frame7_widths % 3u), float(29490u + frame7_widths / 3u)) / 32768.0);
                bool right = (_material_params & 32u) != 0u;
                // All four vertices must make the same decision. Recover the exact same left
                // endpoint in local coordinates before adding the camera-relative translation.
                vec2 left = _vert_position.xz - (right ? span : vec2(0.0));
                vec2 normal = vec2(-span.y, span.x);
                vec3 eye = -transpose(mat3(u_ModelViewMatrix)) * u_ModelViewMatrix[3].xyz;
                if (dot(normal, left + translation.xz - u_CameraOffset.xz - eye.xz) > 0.0) {
                    _vert_position.xz += right ? -span : span;
                }
            }
            """;

    static final String STACK_VERTEX = """
                if ((_material_params & 192u) == 192u) {
                    uvec4 frame7_bytes = uvec4(round(a_Color * 255.0));
                    uint frame7_otherEnd = frame7_bytes.x | (frame7_bytes.y << 8u);
                    float frame7_other = ((frame7_otherEnd >> 15u) != 0u ? 1.0 : -1.0) * u_TexCoordShrink.y + float(frame7_otherEnd & 32767u) / 32768.0;
                    bool frame7_top = (frame7_bytes.z & 32u) != 0u;
                    v_Color = vec4(position, -1.0 - float((a_LightAndData.x >> 4u) | (a_LightAndData.y & 240u) | ((frame7_bytes.z & 15u) << 8u) | ((frame7_bytes.z >> 6u) << 12u)));
                    v_FragDistance = frame7_top ? vec2(frame7_other, v_TexCoord.y) : vec2(v_TexCoord.y, frame7_other);
                    v_TexCoord.y = frame7_top ? float((frame7_bytes.z & 15u) + 1u) : 0.0;
                } else
        """;
    static final String STACK_FRAGMENT = """
                if (v_Color.w < -0.5) {
                    uint frame7_info = uint(round(-1.0 - v_Color.w));
                    float frame7_cell = clamp(floor(v_TexCoord.y), 0.0, float((frame7_info >> 8u) & 15u));
                    vec2 frame7_scale = vec2(1.0, v_FragDistance.y - v_FragDistance.x);
                    vec2 frame7_uvAt = vec2(v_TexCoord.x, v_FragDistance.x + (v_TexCoord.y - frame7_cell) * frame7_scale.y);
                    vec2 du = frame7_dx * frame7_scale;
                    vec2 dv = frame7_dy * frame7_scale;
                    int frame7_step = int((frame7_info >> 12u) & 3u);
                    uint frame7_sky = uint(int((frame7_info >> 4u) & 15u) + (frame7_step == 3 ? -1 : frame7_step) * int(frame7_cell));
                    frame7_FragDistance = frame7_distance(v_Color.xyz);
                    color = u_UseRGSS ? frame7_sampleRGSS(u_BlockTex, frame7_uvAt, u_TexelSize, du, dv) : sampleNearest(u_BlockTex, frame7_uvAt, u_TexelSize, du, dv, sqrt(du * du + dv * dv));
                    color *= frame7_light(((frame7_info & 15u) * 16u + 8u) | ((frame7_sky * 16u + 8u) << 8u));
                } else
        """;
}
