package q.frame7;

import com.mojang.renderpearl.backend.opengl.GlStateManager;
import java.util.Arrays;

public final class DriverState {
    private static final int UNKNOWN = -1;
    private static final int UNITS = 128;
    private static final int FIRST_UNIT = 33984;
    private static final int BASE_LEVEL = 33084;

    private static boolean on;
    private static int age;

    private static int program = UNKNOWN;
    private static int array = UNKNOWN;
    private static int polygonMode = UNKNOWN;
    private static final int[] SCISSOR = new int[4];
    private static final int[] UNIFORM_BUFFER = new int[UNITS];
    private static final long[] UNIFORM_OFFSET = new long[UNITS];
    private static final long[] UNIFORM_LENGTH = new long[UNITS];
    private static final int[] SAMPLER = new int[UNITS];
    private static final int[] TEXTURE = new int[UNITS];
    private static int[] baseLevel = new int[0];
    private static int[] maxLevel = new int[0];
    private static Slots slots;
    private static int unit;
    private static int texture;

    private DriverState() {
    }

    public static final class Slots {
        private final int[] buffer = new int[16];
        private final long[] offset = new long[16];
        private int indexBuffer;
        private int age = UNKNOWN;

        private Slots current() {
            if (this.age != DriverState.age) {
                this.age = DriverState.age;
                this.indexBuffer = UNKNOWN;
                Arrays.fill(this.buffer, UNKNOWN);
            }

            return this;
        }
    }

    public static boolean isOn() {
        return on;
    }

    public static void beginFrame() {
        boolean now;
        try {
            now = RenderCache.enabled && Backend.openGl() && !Compat.shaderPackInUse();
        } catch (ReflectiveOperationException e) {
            now = false;
        }

        if (now != on) {
            on = now;
            Arrays.fill(baseLevel, UNKNOWN);
            Arrays.fill(maxLevel, UNKNOWN);
        }

        if (now) {
            age++;
            program = UNKNOWN;
            array = UNKNOWN;
            polygonMode = UNKNOWN;
            SCISSOR[2] = UNKNOWN;
            slots = null;
            Arrays.fill(UNIFORM_BUFFER, UNKNOWN);
            Arrays.fill(SAMPLER, UNKNOWN);
            Arrays.fill(TEXTURE, UNKNOWN);
        }
    }

    public static boolean hasProgram(int id) {
        boolean same = program == id;
        program = id;
        return same;
    }

    public static boolean hasArray(int id) {
        boolean same = array == id;
        if (!same) {
            array = id;
            slots = null;
        }

        return same;
    }

    public static void use(Slots to) {
        slots = to.current();
    }

    public static boolean hasVertexBuffer(int slot, int id, long offset) {
        if (slots == null) {
            return false;
        }

        Slots now = slots.current();
        boolean same = now.buffer[slot] == id && now.offset[slot] == offset;
        now.buffer[slot] = id;
        now.offset[slot] = offset;
        return same;
    }

    public static boolean hasIndexBuffer(int id) {
        if (slots == null) {
            return false;
        }

        Slots now = slots.current();
        boolean same = now.indexBuffer == id;
        now.indexBuffer = id;
        return same;
    }

    public static boolean hasUniformBuffer(int binding, int id, long offset, long length) {
        if (binding >= UNITS) {
            return false;
        }

        boolean same = UNIFORM_BUFFER[binding] == id && UNIFORM_OFFSET[binding] == offset && UNIFORM_LENGTH[binding] == length;
        UNIFORM_BUFFER[binding] = id;
        UNIFORM_OFFSET[binding] = offset;
        UNIFORM_LENGTH[binding] = length;
        return same;
    }

    public static boolean hasPolygonMode(int mode) {
        boolean same = polygonMode == mode;
        polygonMode = mode;
        return same;
    }

    public static boolean hasScissor(int x, int y, int width, int height) {
        int[] box = SCISSOR;
        boolean same = box[0] == x && box[1] == y && box[2] == width && box[3] == height;
        box[0] = x;
        box[1] = y;
        box[2] = width;
        box[3] = height;
        return same;
    }

    public static void unit(int to) {
        unit = to;
    }

    public static void activate() {
        GlStateManager._activeTexture(FIRST_UNIT + unit);
    }

    public static void texture(int id) {
        texture = id;
    }

    public static boolean hasTexture(int id) {
        texture = id;
        return unit < UNITS && TEXTURE[unit] == id;
    }

    public static void bound(int activeUnit, int id) {
        if (activeUnit < UNITS) {
            TEXTURE[activeUnit] = id;
        }
    }

    public static boolean hasSampler(int at, int id) {
        if (at >= UNITS) {
            return false;
        }

        boolean same = SAMPLER[at] == id;
        SAMPLER[at] = id;
        return same;
    }

    public static boolean hasLevel(int name, int value) {
        if (texture >= baseLevel.length) {
            int from = baseLevel.length;
            int size = Math.max(texture + 1, Math.max(1024, from * 2));
            baseLevel = Arrays.copyOf(baseLevel, size);
            maxLevel = Arrays.copyOf(maxLevel, size);
            Arrays.fill(baseLevel, from, size, UNKNOWN);
            Arrays.fill(maxLevel, from, size, UNKNOWN);
        }

        int[] levels = name == BASE_LEVEL ? baseLevel : maxLevel;
        boolean same = levels[texture] == value;
        levels[texture] = value;
        return same;
    }

    public static void bufferDeleted() {
        age++;
        Arrays.fill(UNIFORM_BUFFER, UNKNOWN);
    }

    public static void textureDeleted(int id) {
        if (id >= 0 && id < baseLevel.length) {
            baseLevel[id] = UNKNOWN;
            maxLevel[id] = UNKNOWN;
        }

        for (int i = 0; i < UNITS; i++) {
            if (TEXTURE[i] == id) {
                TEXTURE[i] = UNKNOWN;
            }
        }
    }

    public static void samplerDeleted() {
        Arrays.fill(SAMPLER, UNKNOWN);
    }

    public static void programDeleted() {
        program = UNKNOWN;
    }

    public static void arrayDeleted() {
        array = UNKNOWN;
        slots = null;
    }
}
