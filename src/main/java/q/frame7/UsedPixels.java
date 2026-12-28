package q.frame7;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.ArrayList;
import java.util.List;

final class UsedPixels {
    static final int SIZE = 64;
    private static final int MAX_PIXELS = 512 * 512;

    private final long[] rows = new long[SIZE];
    private final List<PlayerBoxes.Cut> cuts = new ArrayList<>();

    boolean add(NativeImage image) {
        int width = image.getWidth();
        int height = image.getHeight();
        if (width * height > MAX_PIXELS) {
            return false;
        }

        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (image.getPixel(x, y) >>> 24 != 0) {
                    this.mark(x * SIZE / width, ((x + 1) * SIZE - 1) / width, y * SIZE / height, ((y + 1) * SIZE - 1) / height);
                }
            }
        }

        return true;
    }

    void add(UsedPixels other) {
        for (int y = 0; y < SIZE; y++) {
            this.rows[y] |= other.rows[y];
        }
    }

    private void mark(int left, int right, int top, int bottom) {
        for (int y = top; y <= bottom; y++) {
            this.rows[y] |= bits(left, right);
        }
    }

    boolean any(float left, float top, float right, float bottom) {
        int fromX = (int) Math.floor(left + 0.01F);
        int fromY = (int) Math.floor(top + 0.01F);
        int toX = (int) Math.ceil(right - 0.01F) - 1;
        int toY = (int) Math.ceil(bottom - 0.01F) - 1;
        if (fromX < 0 || fromY < 0 || toX >= SIZE || toY >= SIZE) {
            return true;
        }

        for (int y = fromY; y <= toY; y++) {
            if ((this.rows[y] & bits(fromX, toX)) != 0L) {
                return true;
            }
        }

        return false;
    }

    private static long bits(int from, int to) {
        return -1L >>> SIZE - 1 - (to - from) << from;
    }

    PlayerBoxes.Cut cut(PlayerBoxes.Shape shape) {
        for (PlayerBoxes.Cut cut : this.cuts) {
            if (cut.shape == shape) {
                return cut;
            }
        }

        PlayerBoxes.Cut cut = new PlayerBoxes.Cut(shape, this);
        this.cuts.add(cut);
        return cut;
    }
}
