package q.frame7;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.shaderc.Shaderc;
import org.lwjgl.util.shaderc.ShadercIncludeResolve;
import org.lwjgl.util.shaderc.ShadercIncludeResult;
import org.lwjgl.util.shaderc.ShadercIncludeResultRelease;

public final class CheckTerrainShaders {
    private static final int VERTEX = 0, FRAGMENT = 1, COMPUTE = 2;
    private static int passed;
    private static final List<String> FAILED = new ArrayList<>();

    private static String file(String path) {
        try (InputStream in = CheckTerrainShaders.class.getResourceAsStream("/" + path)) {
            return in == null ? null : new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n");
        } catch (IOException e) {
            throw new IllegalStateException(path, e);
        }
    }

    private static final ShadercIncludeResolve INCLUDE = ShadercIncludeResolve.create((user, requested, type, from, depth) -> {
        String[] id = MemoryUtil.memASCII(requested).split(":");
        String text = file("assets/" + id[0] + "/shaders/include/" + id[1]);
        ShadercIncludeResult result = ShadercIncludeResult.calloc();
        result.source_name(MemoryUtil.memUTF8(text == null ? "" : id[0] + ":" + id[1], false));
        result.content(MemoryUtil.memUTF8(text == null ? "not found" : text, false));
        return result.address();
    });
    private static final ShadercIncludeResultRelease RELEASE = ShadercIncludeResultRelease.create((user, result) -> { });

    private static String compile(String source, int type, Map<String, String> defines, boolean plainOpenGl) {
        long compiler = Shaderc.shaderc_compiler_initialize(), options = Shaderc.shaderc_compile_options_initialize();
        if (plainOpenGl) {
            Shaderc.shaderc_compile_options_set_target_env(options, Shaderc.shaderc_target_env_opengl, Shaderc.shaderc_env_version_opengl_4_5);
            Shaderc.shaderc_compile_options_set_auto_map_locations(options, true);
        } else {
            Shaderc.shaderc_compile_options_set_target_env(options, Shaderc.shaderc_target_env_vulkan, 4202496);
        }
        Shaderc.shaderc_compile_options_set_auto_bind_uniforms(options, true);
        Shaderc.shaderc_compile_options_set_optimization_level(options, 0);
        Shaderc.shaderc_compile_options_set_include_callbacks(options, INCLUDE, RELEASE, 0L);
        defines.forEach((name, value) -> Shaderc.shaderc_compile_options_add_macro_definition(options, name, value));
        long result = Shaderc.shaderc_compile_into_spv(compiler, source, type, "shader", "main", options);
        String error = Shaderc.shaderc_result_get_compilation_status(result) == 0 ? null : Shaderc.shaderc_result_get_error_message(result);
        Shaderc.shaderc_result_release(result);
        Shaderc.shaderc_compile_options_release(options);
        Shaderc.shaderc_compiler_release(compiler);
        return error;
    }

    private static void check(String what, String source, int type, Map<String, String> defines, boolean plainOpenGl) {
        String error = source == null ? "our change doesn't fit this source" : compile(source, type, defines, plainOpenGl);
        if (error == null) {
            passed++;
        } else {
            FAILED.add(what + "\n" + error);
        }
    }

    private static String call(String name, String source) throws ReflectiveOperationException {
        Method method = MergedFaces.class.getDeclaredMethod(name, String.class);
        method.setAccessible(true);
        try {
            return (String) method.invoke(null, source);
        } catch (InvocationTargetException e) {
            throw new IllegalStateException(name, e.getCause());
        }
    }

    private static Object constant(String name) throws ReflectiveOperationException {
        Field field = HiddenTerrain.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(null);
    }

    public static void main(String[] args) throws ReflectiveOperationException {
        String vertex = file("assets/sodium/shaders/blocks/block_layer_opaque.vsh"), fragment = file("assets/sodium/shaders/blocks/block_layer_opaque.fsh");
        String smooth = TerrainTexture.patch(fragment);
        if (smooth.equals(fragment)) {
            FAILED.add("the skipped smooth texture reads don't fit this source");
        }

        String mergedVertex = call("patchVertex", vertex), mergedFragment = call("patchFragment", smooth);
        Matcher region = ((Pattern) constant("REGION_VALUES")).matcher(mergedVertex == null ? vertex : mergedVertex);
        String ownVertex = region.find() ? region.replaceFirst(Matcher.quoteReplacement((String) constant("REGION_INPUT"))) : null;
        Matcher plainRegion = ((Pattern) constant("REGION_VALUES")).matcher(vertex);
        String ownPlain = plainRegion.find() ? plainRegion.replaceFirst(Matcher.quoteReplacement((String) constant("REGION_INPUT"))) : null;

        String corners = file("assets/sodium/shaders/include/chunk_vertex.glsl");
        List<String> always = corners.contains("USE_VERTEX_COMPRESSION") ? List.of("USE_VERTEX_COMPRESSION", "USE_FOG") : List.of();
        Map<String, String> transparency = Map.of("OIT", "", "OIT_WAVELET_RANK", "2", "OIT_COEFF_COUNT", args[0], "OIT_COEFF_ATTACHMENT_COUNT", args[1]);
        for (String round : new String[] {"", "USE_SPHERICAL_FOG"}) {
            for (String pass : new String[] {"solid", "cutout", "translucent"}) {
                for (String stage : pass.equals("translucent") ? new String[] {"", "OIT_DEPTH_BOUNDS", "OIT_TRANSMITTANCE", "OIT_ACCUMULATE"} : new String[] {""}) {
                    Map<String, String> defines = new LinkedHashMap<>();
                    always.forEach(define -> defines.put(define, ""));
                    if (!round.isEmpty()) {
                        defines.put(round, "");
                    }
                    if (!pass.equals("solid")) {
                        defines.put("ALPHA_CUTOUT", pass.equals("cutout") ? "0.5" : "0.01");
                    }
                    if (!stage.isEmpty()) {
                        defines.putAll(transparency);
                        defines.put(stage, "");
                        if (!stage.equals("OIT_ACCUMULATE")) {
                            defines.put("OIT_ALPHA_ONLY", "");
                        }
                    }

                    String what = pass + " " + stage + " " + round;
                    check("Sodium's own vertex shader, " + what, vertex, VERTEX, defines, false);
                    check("Sodium's own pixel shader, " + what, fragment, FRAGMENT, defines, false);
                    if (pass.equals("translucent")) {
                        defines.put(FlatWater.DEFINE, "");
                    }
                    check("merged vertex shader, " + what, mergedVertex, VERTEX, defines, false);
                    check("merged pixel shader, " + what, mergedFragment, FRAGMENT, defines, false);
                    if (!pass.equals("translucent")) {
                        check("our own draws, vertex shader, " + what, ownVertex, VERTEX, defines, false);
                        check("our own draws without merged faces, " + what, ownPlain, VERTEX, defines, false);
                    }
                }
            }
        }

        check("picking the terrain", (String) constant("SELECT"), COMPUTE, Map.of(), true);
        check("boxes, corners", (String) constant("BOX_CORNERS"), VERTEX, Map.of(), true);
        check("boxes, pixels", (String) constant("BOX_PIXELS"), FRAGMENT, Map.of(), true);
        if (mergedVertex != null && compile(mergedVertex.replace("u_ProjectionMatrix", "u_ProjectionMatix"), VERTEX, Map.of(), false) == null) {
            FAILED.add("a wrong name wasn't noticed, so this check is worth nothing");
        }

        FAILED.forEach(failed -> System.out.println("FAIL " + failed));
        System.out.println((always.isEmpty() ? "Sodium 0.9.4: " : "Sodium 0.9.2: ") + passed + " shaders compile, " + FAILED.size() + " problems");
        if (!FAILED.isEmpty()) {
            System.exit(1);
        }
    }
}
