package q.frame7;

import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

public final class TerrainTexture {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final boolean ON = !"false".equals(System.getProperty("frame7.skipSmooth"));
    private static final String SHARE = "    float blendFactor = smoothstep(transitionStart, transitionEnd, maxTexelSize);\n";
    private static final String SKIP = """
            if (blendFactor <= 0.0) {
                return sampleNearest(source, uv, pixelSize, du, dv, texelScreenSize);
            }
        """;
    private static final String MIX = "return mix(nearestColor, rgssColor, blendFactor);";
    private static final String NEAREST = "vec4 nearestColor = sampleNearest(source, uv, pixelSize, du, dv, texelScreenSize);";
    private static boolean told;

    private TerrainTexture() {
    }

    public static String patch(String source) {
        if (!ON) {
            return source;
        }

        int at = source.indexOf(SHARE);
        if (at < 0 || source.indexOf(SHARE, at + 1) >= 0 || !source.contains(MIX) || !source.contains(NEAREST)) {
            if (!told) {
                told = true;
                LOGGER.warn("Frame7: the terrain shader reads its texture in another way than expected, so that stays as it is");
            }
            return source;
        }

        return source.substring(0, at + SHARE.length()) + SKIP + source.substring(at + SHARE.length());
    }
}
