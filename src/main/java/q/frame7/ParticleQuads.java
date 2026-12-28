package q.frame7;

import net.caffeinemc.mods.sodium.api.util.ColorARGB;
import net.caffeinemc.mods.sodium.api.vertex.buffer.VertexBufferWriter;
import net.caffeinemc.mods.sodium.api.vertex.format.common.ParticleVertex;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryStack;

public final class ParticleQuads {
    private static final Quaternionf ROTATION = new Quaternionf();
    private static final Vector3f CORNER = new Vector3f();
    private static final float[] CORNERS = new float[12];
    private static int lastX = 1, lastY = 1, lastZ = 1, lastW = 1;
    private static boolean failed;
    public static boolean enabled = true;
    public static boolean batch = true;

    private ParticleQuads() {
    }

    public static boolean write(Object builder, float x, float y, float z, float xRot, float yRot, float zRot, float wRot, float scale, float u0, float u1, float v0,
        float v1, int color, int light) {
        if (!enabled || failed || !RenderCache.enabled) {
            return false;
        }

        VertexBufferWriter writer = VertexBufferWriter.sodium$tryOf((com.mojang.blaze3d.vertex.VertexConsumer) builder);
        if (writer == null) {
            return false;
        }

        try {
            int bx = Float.floatToRawIntBits(xRot), by = Float.floatToRawIntBits(yRot), bz = Float.floatToRawIntBits(zRot), bw = Float.floatToRawIntBits(wRot);
            if (bx != lastX || by != lastY || bz != lastZ || bw != lastW) {
                ROTATION.set(xRot, yRot, zRot, wRot);
                turn(0, 1.0F, -1.0F);
                turn(1, 1.0F, 1.0F);
                turn(2, -1.0F, 1.0F);
                turn(3, -1.0F, -1.0F);
                lastX = bx;
                lastY = by;
                lastZ = bz;
                lastW = bw;
            }

            int abgr = ColorARGB.toABGR(color);
            float[] c = CORNERS;
            try (MemoryStack stack = MemoryStack.stackPush()) {
                long start = stack.nmalloc(4 * ParticleVertex.STRIDE);
                long at = start;
                ParticleVertex.put(at, c[0] * scale + x, c[1] * scale + y, c[2] * scale + z, u1, v1, abgr, light);
                at += ParticleVertex.STRIDE;
                ParticleVertex.put(at, c[3] * scale + x, c[4] * scale + y, c[5] * scale + z, u1, v0, abgr, light);
                at += ParticleVertex.STRIDE;
                ParticleVertex.put(at, c[6] * scale + x, c[7] * scale + y, c[8] * scale + z, u0, v0, abgr, light);
                at += ParticleVertex.STRIDE;
                ParticleVertex.put(at, c[9] * scale + x, c[10] * scale + y, c[11] * scale + z, u0, v1, abgr, light);
                writer.sodium$push(stack, start, 4, ParticleVertex.FORMAT);
            }

            return true;
        } catch (RuntimeException e) {
            failed = true;
            org.slf4j.LoggerFactory.getLogger("frame7").error("Frame7: writing particles failed and is off until the game is started again", e);
            return false;
        }
    }

    private static final int BATCH = 64;

    public static int writeAll(com.mojang.blaze3d.vertex.VertexConsumer builder, float[] f, int[] ints, int count) {
        if (!enabled || !batch || failed || !RenderCache.enabled || count == 0) {
            return 0;
        }

        VertexBufferWriter writer = VertexBufferWriter.sodium$tryOf(builder);
        if (writer == null) {
            return 0;
        }

        int done = 0;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            long start = stack.nmalloc(Math.min(count, BATCH) * 4 * ParticleVertex.STRIDE);
            float[] c = CORNERS;
            while (done < count) {
                int n = Math.min(BATCH, count - done);
                long at = start;
                for (int p = done, end = done + n; p < end; p++) {
                    int i = p * 12;
                    float x = f[i], y = f[i + 1], z = f[i + 2], scale = f[i + 7], u0 = f[i + 8], u1 = f[i + 9], v0 = f[i + 10], v1 = f[i + 11];
                    int bx = Float.floatToRawIntBits(f[i + 3]), by = Float.floatToRawIntBits(f[i + 4]), bz = Float.floatToRawIntBits(f[i + 5]), bw = Float.floatToRawIntBits(f[i + 6]);
                    if (bx != lastX || by != lastY || bz != lastZ || bw != lastW) {
                        ROTATION.set(f[i + 3], f[i + 4], f[i + 5], f[i + 6]);
                        turn(0, 1.0F, -1.0F);
                        turn(1, 1.0F, 1.0F);
                        turn(2, -1.0F, 1.0F);
                        turn(3, -1.0F, -1.0F);
                        lastX = bx;
                        lastY = by;
                        lastZ = bz;
                        lastW = bw;
                    }
                    int abgr = ColorARGB.toABGR(ints[p * 2]);
                    int light = ints[p * 2 + 1];
                    ParticleVertex.put(at, c[0] * scale + x, c[1] * scale + y, c[2] * scale + z, u1, v1, abgr, light);
                    at += ParticleVertex.STRIDE;
                    ParticleVertex.put(at, c[3] * scale + x, c[4] * scale + y, c[5] * scale + z, u1, v0, abgr, light);
                    at += ParticleVertex.STRIDE;
                    ParticleVertex.put(at, c[6] * scale + x, c[7] * scale + y, c[8] * scale + z, u0, v0, abgr, light);
                    at += ParticleVertex.STRIDE;
                    ParticleVertex.put(at, c[9] * scale + x, c[10] * scale + y, c[11] * scale + z, u0, v1, abgr, light);
                    at += ParticleVertex.STRIDE;
                }
                writer.sodium$push(stack, start, n * 4, ParticleVertex.FORMAT);
                done += n;
            }
        } catch (RuntimeException | OutOfMemoryError e) {
            failed = true;
            org.slf4j.LoggerFactory.getLogger("frame7").error("Frame7: writing particles failed and is off until the game is started again", e);
        }
        return done;
    }

    private static void turn(int corner, float nx, float ny) {
        CORNER.set(nx, ny, 0.0F).rotate(ROTATION);
        CORNERS[corner * 3] = CORNER.x;
        CORNERS[corner * 3 + 1] = CORNER.y;
        CORNERS[corner * 3 + 2] = CORNER.z;
    }
}
