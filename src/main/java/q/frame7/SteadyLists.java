package q.frame7;

import com.mojang.logging.LogUtils;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.SortedRenderLists;
import java.util.Arrays;
import net.caffeinemc.mods.sodium.client.render.chunk.occlusion.SectionTree;
import net.caffeinemc.mods.sodium.client.render.chunk.tree.Tree;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.caffeinemc.mods.sodium.client.render.viewport.CameraTransform;
import net.caffeinemc.mods.sodium.client.render.viewport.Viewport;
import net.caffeinemc.mods.sodium.client.render.viewport.frustum.Frustum;
import net.caffeinemc.mods.sodium.client.render.chunk.LocalSectionIndex;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import q.frame7.mixin.SodiumBiForestAccessor;
import q.frame7.mixin.SodiumMultiForestAccessor;
import q.frame7.mixin.SodiumTreeAccessor;
import q.frame7.mixin.SodiumVisitorAccessor;

public final class SteadyLists {
    private static final Logger LOGGER = LogUtils.getLogger();
    public static boolean enabled = true;
    public static float widen = 0.6F;
    public static float behind = 16.0F;
    private static final float ROOM = 0.25F;
    private static final float ANGLE = 0.002F;

    public static int version;
    public static boolean sameKindsKeep = true;
    public static long walks, kept, sameTrees;
    public static final long[] WHY = new long[6];
    private static boolean failed;

    @Nullable
    private static SectionTree tree;
    @Nullable
    private static SortedRenderLists lists;
    private static long section;
    private static float distance;
    private static int madeAt;
    private static final float[] PLANES = new float[16];
    private static double madeX, madeY, madeZ;

    @Nullable
    private static Viewport real;
    private static final Matrix4f CULL = new Matrix4f();
    private static final Matrix4f INVERSE = new Matrix4f();
    private static final Vector4f POINT = new Vector4f();
    private static boolean haveCull;

    private SteadyLists() {
    }

    public static boolean usable() {
        if (!enabled || failed || !RenderCache.enabled || !HiddenTerrain.hiding) {
            return false;
        }

        try {
            return !Compat.shaderPackInUse();
        } catch (ReflectiveOperationException | RuntimeException e) {
            fail(e);
            return false;
        }
    }

    public static void frame(Viewport viewport, Matrix4fc cull) {
        real = viewport;
        CULL.set(cull);
        haveCull = true;
    }

    public static void forget() {
        tree = null;
        lists = null;
    }

    public static void fail(Exception e) {
        failed = true;
        forget();
        LOGGER.error("Frame7: keeping the terrain lists failed and is off until the game is started again", e);
    }

    public static boolean canKeep(SectionTree best, Viewport viewport, float searchDistance, SortedRenderLists current) {
        int why = why(best, viewport, searchDistance, current);
        if (why >= 0) {
            WHY[why]++;
            return false;
        }

        return true;
    }

    private static int why(SectionTree best, Viewport viewport, float searchDistance, SortedRenderLists current) {
        if (lists == null || lists != current || tree == null || !haveCull) {
            return 0;
        }

        if (madeAt != version) {
            return 1;
        }

        if (distance != searchDistance) {
            return 2;
        }

        if (section != viewport.getChunkCoord().asLong()) {
            return 3;
        }

        if (tree != best) {
            if (!same(tree, best)) {
                return 4;
            }

            tree = best;
            sameTrees++;
        }

        return inside(viewport.getTransform()) ? -1 : 5;
    }

    private static boolean same(SectionTree a, SectionTree b) {
        if (a.buildDistance != b.buildDistance || a.tree.getClass() != b.tree.getClass()) {
            return false;
        }

        SodiumVisitorAccessor at = (SodiumVisitorAccessor) a, bt = (SodiumVisitorAccessor) b;
        if (at.frame7$x() != bt.frame7$x() || at.frame7$y() != bt.frame7$y() || at.frame7$z() != bt.frame7$z()) {
            return false;
        }

        if (a.tree instanceof SodiumBiForestAccessor first && b.tree instanceof SodiumBiForestAccessor second) {
            return same(first.frame7$main(), second.frame7$main()) && same(first.frame7$secondary(), second.frame7$secondary());
        }

        if (a.tree instanceof SodiumMultiForestAccessor first && b.tree instanceof SodiumMultiForestAccessor second) {
            Tree[] one = first.frame7$trees(), two = second.frame7$trees();
            if (one.length != two.length) {
                return false;
            }

            for (int i = 0; i < one.length; i++) {
                if (!same(one[i], two[i])) {
                    return false;
                }
            }

            return true;
        }

        return false;
    }

    private static boolean same(@Nullable Tree a, @Nullable Tree b) {
        if (a == null || b == null) {
            return a == b;
        }

        return Arrays.equals(((SodiumTreeAccessor) a).frame7$bits(), ((SodiumTreeAccessor) b).frame7$bits());
    }

    @Nullable
    public static Viewport wide(Viewport viewport) {
        if (!haveCull) {
            return null;
        }

        CameraTransform at = viewport.getTransform();
        Vector3f forward = forward(CULL);
        Matrix4f matrix = new Matrix4f().scaling(widen, widen, 1.0F).mul(CULL).translate(forward.x * behind, forward.y * behind, forward.z * behind);
        for (int i = 0; i < 4; i++) {
            float sign = (i & 1) == 0 ? 1.0F : -1.0F;
            boolean y = i >= 2;
            PLANES[i * 4] = matrix.m03() + sign * (y ? matrix.m01() : matrix.m00());
            PLANES[i * 4 + 1] = matrix.m13() + sign * (y ? matrix.m11() : matrix.m10());
            PLANES[i * 4 + 2] = matrix.m23() + sign * (y ? matrix.m21() : matrix.m20());
            PLANES[i * 4 + 3] = matrix.m33() + sign * (y ? matrix.m31() : matrix.m30());
        }
        madeX = at.x;
        madeY = at.y;
        madeZ = at.z;
        return new Viewport(new Cone(PLANES.clone()), new Vector3d(at.x, at.y, at.z));
    }

    public static void made(SectionTree best, Viewport viewport, float searchDistance, SortedRenderLists result) {
        tree = best;
        lists = result;
        section = viewport.getChunkCoord().asLong();
        distance = searchDistance;
        madeAt = version;
        walks++;
    }

    public static boolean wider(SortedRenderLists current) {
        return lists != null && lists == current && real != null;
    }

    public static boolean inRealView(RenderRegion region, int index) {
        Viewport viewport = real;
        if (viewport == null) {
            return true;
        }

        CameraTransform transform = viewport.getTransform();
        int x = (region.getChunkX() + LocalSectionIndex.unpackX(index) << 4) - transform.intX;
        int y = (region.getChunkY() + LocalSectionIndex.unpackY(index) << 4) - transform.intY;
        int z = (region.getChunkZ() + LocalSectionIndex.unpackZ(index) << 4) - transform.intZ;
        return viewport.isBoxVisibleDirect(x + 8 - transform.fracX, y + 8 - transform.fracY, z + 8 - transform.fracZ, 9.125F);
    }

    private static Vector3f forward(Matrix4fc cull) {
        Vector4f middle = cull.invert(new Matrix4f()).transform(new Vector4f(0.0F, 0.0F, 0.5F, 1.0F));
        return new Vector3f(middle.x / middle.w, middle.y / middle.w, middle.z / middle.w).normalize();
    }

    private static boolean inside(CameraTransform now) {
        if (!test((float) (now.x - madeX), (float) (now.y - madeY), (float) (now.z - madeZ))) {
            return false;
        }

        Matrix4f inverse = CULL.invert(INVERSE);
        for (int corner = 0; corner < 4; corner++) {
            inverse.transform(POINT.set((corner & 1) == 0 ? -1.0F : 1.0F, (corner & 2) == 0 ? -1.0F : 1.0F, 0.5F, 1.0F));
            if (!(POINT.w > 0.0F) || !inward(POINT.x, POINT.y, POINT.z)) {
                return false;
            }
        }

        return true;
    }

    private static boolean inward(float x, float y, float z) {
        float length = (float) Math.sqrt(x * x + y * y + z * z);
        for (int i = 0; i < 16; i += 4) {
            float a = PLANES[i], b = PLANES[i + 1], c = PLANES[i + 2];
            if (a * x + b * y + c * z < ANGLE * length * (float) Math.sqrt(a * a + b * b + c * c)) {
                return false;
            }
        }

        return true;
    }

    private static boolean test(float x, float y, float z) {
        for (int i = 0; i < 16; i += 4) {
            float a = PLANES[i], b = PLANES[i + 1], c = PLANES[i + 2];
            float length = (float) Math.sqrt(a * a + b * b + c * c);
            if (a * x + b * y + c * z + PLANES[i + 3] < ROOM * length) {
                return false;
            }
        }

        return true;
    }

    private record Cone(float[] planes) implements Frustum {
        @Override
        public boolean testSection(float x, float y, float z) {
            return this.testAab(x - 9.125F, y - 9.125F, z - 9.125F, x + 9.125F, y + 9.125F, z + 9.125F);
        }

        @Override
        public boolean testSectionExpanded(float x, float y, float z, float extend) {
            float size = 8.0F + extend;
            return this.testAab(x - size, y - size, z - size, x + size, y + size, z + size);
        }

        @Override
        public boolean testAab(float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
            float[] p = this.planes;
            for (int i = 0; i < 16; i += 4) {
                if (p[i] * (p[i] < 0.0F ? minX : maxX) + p[i + 1] * (p[i + 1] < 0.0F ? minY : maxY) + p[i + 2] * (p[i + 2] < 0.0F ? minZ : maxZ) < -p[i + 3]) {
                    return false;
                }
            }

            return true;
        }

        @Override
        public int intersectAab(float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
            float[] p = this.planes;
            boolean inside = true;
            for (int i = 0; i < 16; i += 4) {
                if (p[i] * (p[i] < 0.0F ? minX : maxX) + p[i + 1] * (p[i + 1] < 0.0F ? minY : maxY) + p[i + 2] * (p[i + 2] < 0.0F ? minZ : maxZ) < -p[i + 3]) {
                    return i / 4;
                }

                inside &= p[i] * (p[i] < 0.0F ? maxX : minX) + p[i + 1] * (p[i + 1] < 0.0F ? maxY : minY) + p[i + 2] * (p[i + 2] < 0.0F ? maxZ : minZ) >= -p[i + 3];
            }

            return inside ? -2 : -1;
        }
    }
}
