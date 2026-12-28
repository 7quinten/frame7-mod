package q.frame7;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.ShaderSource;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import java.nio.ByteBuffer;
import java.util.Random;
import net.minecraft.resources.Identifier;
import org.lwjgl.system.MemoryUtil;
import static org.lwjgl.util.shaderc.Shaderc.*;

public final class CheckKeyframes {
    private static void require(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        mask();
        VertexFormat box = VertexFormat.builder(1)
            .addAttribute("BoxRow0", GpuFormat.RGBA32_FLOAT)
            .addAttribute("BoxRow1", GpuFormat.RGBA32_FLOAT)
            .addAttribute("BoxRow2", GpuFormat.RGBA32_FLOAT)
            .addAttribute("BoxUv", GpuFormat.RG32_FLOAT)
            .addAttribute("BoxSize", GpuFormat.RGBA32_FLOAT)
            .addAttribute("BoxTint", GpuFormat.RGBA8_UNORM)
            .addAttribute("BoxLight", GpuFormat.RGBA8_UINT)
            .addAttribute("BoxForm", GpuFormat.RGBA8_UINT)
            .addAttribute("BoxUsed", GpuFormat.RGB32_UINT).build();
        check(KeyShaders.boxLayout(box), KeyPacking.BOX);
        KeyShaders.Layout items = KeyShaders.itemLayout();
        require(items.sourceBytes == 72 && items.bytes == 176 && items.stored.getElements().size() == 12, "item layout");
        check(items, KeyPacking.GENERAL);
        check(KeyShaders.layout(DefaultVertexFormat.ENTITY, false), KeyPacking.ENTITY);
        check(KeyShaders.layout(DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP, false), KeyPacking.TEXT);
        check(KeyShaders.layout(DefaultVertexFormat.ENTITY, true), KeyPacking.GENERAL);
        check(KeyShaders.layout(DefaultVertexFormat.ENTITY_GLINT_SPECIAL, false), KeyPacking.GENERAL);
        facing(KeyShaders.facingLayout(DefaultVertexFormat.POSITION_TEX_LIGHTMAP_COLOR));
        facing(KeyShaders.facingLayout(DefaultVertexFormat.POSITION_TEX_COLOR));
    }

    private static boolean shaderVisible(KeyVisibility v, int packed) {
        int owner = (packed >>> 3) & 1023;
        int word = v.words[4 * (owner >>> 7) + ((owner >>> 5) & 3)];
        return (word & (1 << (owner & 31))) != 0;
    }

    private static void mask() {
        KeyVisibility v = new KeyVisibility();
        for (int i = 0; i < 1024; i++) require(v.acquire() == i, "id collision");
        require(v.acquire() == -1, "overflow must fall back");
        for (int frame = 0; frame < 5; frame++) {
            v.beginFrame();
            for (int i = frame; i < 1024; i += 5) v.show(i);
            for (int i = 0; i < 1024; i++) {
                for (int level = 0; level < 5; level++) {
                    int w = KeyVisibility.packed(i, level);
                    require((w & 7) == level && shaderVisible(v, w) == (i % 5 == frame), "mask mismatch");
                }
            }
        }
        v.show(31);
        v.release(31);
        require(v.acquire() == 31 && !shaderVisible(v, KeyVisibility.packed(31, 0)), "stale id");
        v.clear();
        require(v.acquire() == 0 && !shaderVisible(v, 0), "reset");
        KeyVisibility.Visit visit = new KeyVisibility.Visit();
        visit.record(4, 10, 4.5, 70, 19.2);
        require(visit.recent(4, 50_000_009L), "valid same-tick return");
        require(!visit.recent(4, 50_000_010L), "pause expiry");
        require(!visit.recent(5, 11), "tick expiry");
        require(!visit.recent(4, 9), "clock");
        require(visit.samePosition(4.5, 70, 19.2), "stationary");
        require(!visit.samePosition(14.5, 70, 19.2), "pearl");
        require(!visit.samePosition(4.5, 70.001, 19.2), "vertical movement");
        require(!visit.samePosition(4.5, 70, -9), "horizontal movement");
        for (int previous = 0; previous < 5; previous++) {
            for (int level = 0; level < 5; level++) {
                for (int pair = 0; pair <= 3; pair++) {
                    boolean allowed = KeyVisibility.reusable(previous, level, (pair & 1) != 0, (pair & 2) != 0);
                    require(allowed == (previous == level && pair == 3), "invalid pose reuse");
                }
            }
        }
        System.out.println("PASS mask, capacity, recycling, expiry, teleport and pair validity");
    }

    private static void facing(KeyShaders.Layout l) {
        final int count = 9;
        Random random = new Random(11);
        ByteBuffer src = MemoryUtil.memAlloc(count * l.sourceBytes);
        ByteBuffer out = MemoryUtil.memAlloc(count * l.bytes);
        try {
            require(l.facing && l.bytes == l.sourceBytes + 36 + 8, "facing size " + l.bytes);
            require(l != KeyShaders.layout(l.source, false), "facing text must have a layout of its own");
            for (int i = 0; i < src.capacity(); i++) src.put(i, (byte) random.nextInt());
            for (int slot = 0; slot < 3; slot++) {
                KeyPacking.writeFacing(l, MemoryUtil.memAddress(out), MemoryUtil.memAddress(src), count, slot, 100 + slot, 41, slot == 0, slot + 1, slot + 2, slot + 3);
            }
            for (int i = 0; i < count; i++) {
                int at = i * l.bytes;
                for (int b = 0; b < l.sourceBytes; b++) require(out.get(at + b) == src.get(i * l.sourceBytes + b), "facing source");
                for (int slot = 0; slot < 3; slot++) {
                    require(out.getFloat(at + l.pivotAt(slot)) == slot + 1 && out.getFloat(at + l.pivotAt(slot) + 8) == slot + 3, "facing pivot");
                    require(out.getShort(at + l.tags + slot * 2) == 100 + slot, "facing tag");
                }
            }
        } finally {
            MemoryUtil.memFree(src);
            MemoryUtil.memFree(out);
        }
        shader(l);
        System.out.println("PASS facing text " + l.sourceBytes + " -> " + l.bytes);
    }

    private static void check(KeyShaders.Layout l, KeyPacking expected) {
        require(l.packing == expected, "unexpected layout " + l.source);
        final int count = 13;
        Random random = new Random(7);
        ByteBuffer src = MemoryUtil.memAlloc(count * l.sourceBytes);
        ByteBuffer fast = MemoryUtil.memAlloc(count * l.bytes + 32);
        ByteBuffer ref = MemoryUtil.memAlloc(fast.capacity());
        try {
            for (int i = 0; i < fast.capacity(); i++) {
                byte initial = (byte) random.nextInt();
                fast.put(i, initial);
                ref.put(i, initial);
            }
            for (int step = 0; step < 30; step++) {
                for (int i = 0; i < src.capacity(); i++) src.put(i, (byte) random.nextInt());
                int slot = step % 3;
                int owner = KeyVisibility.packed(step * 31, step % 5);
                boolean fresh = step % 5 == 0;
                int tag = 49151 - step;
                KeyPacking.write(l, MemoryUtil.memAddress(fast) + 16, MemoryUtil.memAddress(src), count, slot, tag, owner, fresh, true);
                KeyPacking.write(l, MemoryUtil.memAddress(ref) + 16, MemoryUtil.memAddress(src), count, slot, tag, owner, fresh, false);
                require(fast.equals(ref), "record mismatch at " + fast.mismatch(ref));
                for (int i = 0; i < count; i++) {
                    int t = 16 + i * l.bytes + l.tags;
                    require(Short.toUnsignedInt(fast.getShort(t + 6)) == owner, "owner");
                    require(Short.toUnsignedInt(fast.getShort(t + slot * 2)) == tag, "tag");
                    if (fresh) require(fast.getShort(t + ((slot + 1) % 3) * 2) == -1, "stale tag");
                }
            }
        } finally {
            MemoryUtil.memFree(src);
            MemoryUtil.memFree(fast);
            MemoryUtil.memFree(ref);
        }
        shader(l);
        System.out.println("PASS packing and shader " + l.packing + " " + l.sourceBytes + " -> " + l.bytes);
    }

    private static void shader(KeyShaders.Layout l) {
        String base = l.source == KeyItems.COPY ? """
            #version 330
            #ifdef SPECIAL_GLINT
            layout(location = 6) in vec2 UV3;
            #endif
            vec3 Position, Normal;
            vec2 UV0;
            ivec2 UV1, UV2;
            vec4 Color;
            """ + ItemMeshes.UNPACK + "void main() {frame7_unpack();gl_Position=vec4(Position,1.0);}" : l.instanced ? """
            #version 450
            layout(location = 0) in vec4 BoxRow0;
            layout(location = 1) in vec4 BoxRow1;
            layout(location = 2) in vec4 BoxRow2;
            void main() { gl_Position = BoxRow0 + BoxRow1 + BoxRow2; }
            """ : """
            #version 450
            layout(location = 0) in vec3 Position;
            layout(location = 1) in vec2 UV0;
            layout(location = 2) in vec3 Normal;
            void main() { gl_Position = vec4(Position + Normal + vec3(UV0, 0.0), 1.0); }
            """;
        String source = KeyShaders.source(new ShaderSource() {
            public String getShader(Identifier id, ShaderType type) { return base; }
            public CachedIncludeSource getInclude(Identifier id) { return null; }
            public void close() {}
        }, "key" + l.id + "/minecraft/test");
        require(source != null, "shader generation");
        if (l.source == KeyItems.COPY) {
            int slot = 0;
            for (VertexFormat part : new VertexFormat[]{KeyShaders.itemCorners(), l.stored}) {
                for (var field : part.getElements()) {
                    require(source.matches("(?s).*layout\\(location = " + slot++ + "\\) in \\w+ " + field.name() + ";.*"),
                        "missing binding " + field.name());
                }
            }
        }
        long compiler = shaderc_compiler_initialize();
        long opts = shaderc_compile_options_initialize();
        long result = 0;
        try {
            shaderc_compile_options_set_target_env(opts, shaderc_target_env_opengl, shaderc_env_version_opengl_4_5);
            shaderc_compile_options_set_auto_bind_uniforms(opts, true);
            result = shaderc_compile_into_spv(compiler, source, shaderc_vertex_shader, "test.vert", "main", opts);
            require(result != 0 && shaderc_result_get_compilation_status(result) == shaderc_compilation_status_success,
                result == 0 ? "no shader output" : shaderc_result_get_error_message(result));
        } finally {
            if (result != 0) shaderc_result_release(result);
            shaderc_compile_options_release(opts);
            shaderc_compiler_release(compiler);
        }
    }
}
