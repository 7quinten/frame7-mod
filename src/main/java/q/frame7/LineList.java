package q.frame7;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import java.nio.ByteOrder;
import java.util.AbstractList;
import java.util.ArrayList;
import java.util.Arrays;
import net.minecraft.client.renderer.gizmos.DrawableGizmoPrimitives;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Math;
import org.joml.Matrix4fc;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;

public final class LineList extends AbstractList<DrawableGizmoPrimitives.Line> {
    private static final int CORNER = 24;
    private static final boolean LITTLE_ENDIAN = ByteOrder.nativeOrder() == ByteOrder.LITTLE_ENDIAN;
    private static int expected = 64;

    private static final double[] NO_ENDS = new double[0];
    private static final int[] NO_COLORS = new int[0];
    private static final float[] NO_WIDTHS = new float[0];

    private double[] ends = NO_ENDS;
    private int[] colors = NO_COLORS;
    private float[] widths = NO_WIDTHS;
    private int size;

    private LineList() {
    }

    public static DrawableGizmoPrimitives.Group group(boolean opaque) {
        return new DrawableGizmoPrimitives.Group(opaque, new LineList(), new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
    }

    @Override
    public DrawableGizmoPrimitives.Line get(int index) {
        int at = java.util.Objects.checkIndex(index, this.size) * 6;
        double[] e = this.ends;
        return new DrawableGizmoPrimitives.Line(
            new Vec3(e[at], e[at + 1], e[at + 2]), new Vec3(e[at + 3], e[at + 4], e[at + 5]), this.colors[index], this.widths[index]
        );
    }

    @Override
    public int size() {
        return this.size;
    }

    @Override
    public boolean add(DrawableGizmoPrimitives.Line line) {
        this.line(line.start(), line.end(), line.color(), line.width());
        return true;
    }

    public void line(Vec3 start, Vec3 end, int color, float width) {
        this.line(start.x, start.y, start.z, end.x, end.y, end.z, color, width);
    }

    public void box(AABB box, int color, float width) {
        double x0 = box.minX;
        double y0 = box.minY;
        double z0 = box.minZ;
        double x1 = box.maxX;
        double y1 = box.maxY;
        double z1 = box.maxZ;
        if (x0 == x1 && y0 == y1 && z0 == z1) {
            return;
        }

        this.line(x0, y0, z0, x1, y0, z0, color, width);
        this.line(x0, y0, z0, x0, y1, z0, color, width);
        this.line(x0, y0, z0, x0, y0, z1, color, width);
        this.line(x1, y0, z0, x1, y1, z0, color, width);
        this.line(x1, y1, z0, x0, y1, z0, color, width);
        this.line(x0, y1, z0, x0, y1, z1, color, width);
        this.line(x0, y1, z1, x0, y0, z1, color, width);
        this.line(x0, y0, z1, x1, y0, z1, color, width);
        this.line(x1, y0, z1, x1, y0, z0, color, width);
        this.line(x0, y1, z1, x1, y1, z1, color, width);
        this.line(x1, y0, z1, x1, y1, z1, color, width);
        this.line(x1, y1, z0, x1, y1, z1, color, width);
    }

    private void line(double x0, double y0, double z0, double x1, double y1, double z1, int color, float width) {
        if (x0 == x1 && y0 == y1 && z0 == z1) {
            return;
        }

        int index = this.size++;
        if (index == this.colors.length) {
            int length = index == 0 ? expected : index * 2;
            this.ends = Arrays.copyOf(this.ends, length * 6);
            this.colors = Arrays.copyOf(this.colors, length);
            this.widths = Arrays.copyOf(this.widths, length);
        }

        double[] e = this.ends;
        int at = index * 6;
        e[at] = x0;
        e[at + 1] = y0;
        e[at + 2] = z0;
        e[at + 3] = x1;
        e[at + 4] = y1;
        e[at + 5] = z1;
        this.colors[index] = color;
        this.widths[index] = width;
    }

    public static boolean canWriteTo(BufferBuilder out) {
        return LITTLE_ENDIAN && out.primitiveTopology == PrimitiveTopology.LINES && out.vertexSize == CORNER;
    }

    public void write(BufferBuilder out, Vec3 camera, Matrix4fc view) {
        expected = Mth.clamp(this.size, 64, 1 << 16);
        double camX = camera.x;
        double camY = camera.y;
        double camZ = camera.z;
        float m02 = view.m02();
        float m12 = view.m12();
        float m22 = view.m22();
        float m32 = view.m32();
        boolean open = false;
        float lastX = 0.0F;
        float lastY = 0.0F;
        float lastZ = 0.0F;
        long lastLook = 0L;
        float lastWidth = 0.0F;
        int corners = 0;
        double[] e = this.ends;
        for (int i = 0; i < this.size; i++) {
            int at = i * 6;
            float x0 = (float) (e[at] - camX);
            float y0 = (float) (e[at + 1] - camY);
            float z0 = (float) (e[at + 2] - camZ);
            float x1 = (float) (e[at + 3] - camX);
            float y1 = (float) (e[at + 4] - camY);
            float z1 = (float) (e[at + 5] - camZ);
            float depth0 = Math.fma(m02, x0, Math.fma(m12, y0, Math.fma(m22, z0, m32)));
            float depth1 = Math.fma(m02, x1, Math.fma(m12, y1, Math.fma(m22, z1, m32)));
            boolean behind0 = depth0 > -0.05F;
            boolean behind1 = depth1 > -0.05F;
            if (behind0 || behind1) {
                float difference = depth1 - depth0;
                if (behind0 && behind1 || Math.abs(difference) < 1.0E-9F) {
                    continue;
                }

                float cut = Mth.clamp((-0.05F - depth0) / difference, 0.0F, 1.0F);
                float x = Math.fma(x1 - x0, cut, x0);
                float y = Math.fma(y1 - y0, cut, y0);
                float z = Math.fma(z1 - z0, cut, z0);
                if (behind0) {
                    x0 = x;
                    y0 = y;
                    z0 = z;
                } else {
                    x1 = x;
                    y1 = y;
                    z1 = z;
                }
            }

            int normal = normal(x1 - x0) | normal(y1 - y0) << 8 | normal(z1 - z0) << 16;
            long look = ARGB.toABGR(this.colors[i]) & 0xFFFFFFFFL | (long) normal << 32;
            float width = this.widths[i];
            if (!open) {
                out.endLastVertex();
            }

            long to = out.buffer.reserve(open ? 4 * CORNER : 3 * CORNER);
            if (open) {
                corner(to, lastX, lastY, lastZ, lastLook, lastWidth);
                to += CORNER;
                corners++;
            }

            corner(to, x0, y0, z0, look, width);
            corner(to + CORNER, x0, y0, z0, look, width);
            corner(to + 2 * CORNER, x1, y1, z1, look, width);
            corners += 3;
            open = true;
            lastX = x1;
            lastY = y1;
            lastZ = z1;
            lastLook = look;
            lastWidth = width;
        }

        out.vertices += corners;
    }

    private static void corner(long to, float x, float y, float z, long look, float width) {
        MemoryUtil.memPutFloat(to, x);
        MemoryUtil.memPutFloat(to + 4L, y);
        MemoryUtil.memPutFloat(to + 8L, z);
        MemoryUtil.memPutLong(to + 12L, look);
        MemoryUtil.memPutFloat(to + 20L, width);
    }

    private static int normal(float value) {
        return (int) (Mth.clamp(value, -1.0F, 1.0F) * 127.0F) & 0xFF;
    }

    public interface Holder {
        @Nullable
        LineList frame7$lines(int color);
    }
}
