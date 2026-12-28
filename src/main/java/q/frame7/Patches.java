package q.frame7;

import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.util.List;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;
import org.jspecify.annotations.Nullable;

final class Patches implements GuiElementRenderState {
    private static final Matrix3x2fc NO_POSE = new Matrix3x2f();
    private static final int CELL = 16;
    private static final int MARGIN = 3;

    private final GuiPicture picture;
    private final int[] rectangles;
    private final ScreenRectangle bounds;
    private final float u;
    private final float v;

    private Patches(GuiPicture picture, int[] rectangles, Window window) {
        this.picture = picture;
        this.rectangles = rectangles;
        this.u = (float) window.getGuiScale() / window.getWidth();
        this.v = (float) window.getGuiScale() / window.getHeight();
        int left = Integer.MAX_VALUE;
        int top = Integer.MAX_VALUE;
        int right = 0;
        int bottom = 0;
        for (int i = 0; i < rectangles.length; i += 4) {
            left = Math.min(left, rectangles[i]);
            top = Math.min(top, rectangles[i + 1]);
            right = Math.max(right, rectangles[i + 2]);
            bottom = Math.max(bottom, rectangles[i + 3]);
        }

        this.bounds = new ScreenRectangle(left, top, right - left, bottom - top);
    }

    static @Nullable Patches of(GuiPicture picture, Window window, int width, int height) {
        Grid grid = new Grid(width, height);
        picture.state.forEachElement(element -> grid.mark(element.bounds()), GuiRenderState.TraverseRange.ALL);
        picture.state.forEachItem(item -> grid.mark(item.bounds()));
        picture.state.forEachText(text -> grid.mark(text.bounds()));
        int[] rectangles = grid.rectangles();
        return rectangles.length == 0 ? null : new Patches(picture, rectangles, window);
    }

    static boolean canSave(GuiRenderState state) {
        boolean[] fine = {true};
        state.forEachElement(element -> fine[0] &= blendsNormally(element.pipeline()), GuiRenderState.TraverseRange.ALL);
        state.forEachPictureInPicture(model -> fine[0] = false);
        return fine[0];
    }

    private static boolean blendsNormally(RenderPipeline pipeline) {
        if (pipeline == RenderPipelines.GUI || pipeline == RenderPipelines.GUI_TEXTURED) {
            return true;
        }

        List<ColorTargetState> targets = pipeline.getColorTargetStates();
        if (targets.size() != 1 || targets.getFirst() == null || targets.getFirst().writeMask() != ColorTargetState.WRITE_ALL) {
            return false;
        }

        BlendFunction blend = targets.getFirst().blendFunction().orElse(null);
        return blend == null || blend.equals(BlendFunction.TRANSLUCENT) || blend.equals(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA);
    }

    @Override
    public void buildVertices(VertexConsumer vertices) {
        for (int i = 0; i < this.rectangles.length; i += 4) {
            int left = this.rectangles[i];
            int top = this.rectangles[i + 1];
            int right = this.rectangles[i + 2];
            int bottom = this.rectangles[i + 3];
            this.corner(vertices, left, top);
            this.corner(vertices, left, bottom);
            this.corner(vertices, right, bottom);
            this.corner(vertices, right, top);
        }
    }

    private void corner(VertexConsumer vertices, int x, int y) {
        vertices.addVertexWith2DPose(NO_POSE, x, y).setUv(x * this.u, 1.0F - y * this.v).setColor(-1);
    }

    @Override
    public RenderPipeline pipeline() {
        return RenderPipelines.GUI_TEXTURED_PREMULTIPLIED_ALPHA;
    }

    @Override
    public TextureSetup textureSetup() {
        return this.picture.textureSetup();
    }

    @Override
    public @Nullable ScreenRectangle scissorArea() {
        return null;
    }

    @Override
    public ScreenRectangle bounds() {
        return this.bounds;
    }

    private static final class Grid {
        private final int width;
        private final int height;
        private final int columns;
        private final int rows;
        private final boolean[] used;

        Grid(int width, int height) {
            this.width = width;
            this.height = height;
            this.columns = (width + CELL - 1) / CELL;
            this.rows = (height + CELL - 1) / CELL;
            this.used = new boolean[this.columns * this.rows];
        }

        void mark(@Nullable ScreenRectangle part) {
            if (part == null || part.width() <= 0 || part.height() <= 0) {
                return;
            }

            int x0 = Math.max(0, Math.floorDiv(part.left() - MARGIN, CELL));
            int y0 = Math.max(0, Math.floorDiv(part.top() - MARGIN, CELL));
            int x1 = Math.min(this.columns - 1, Math.floorDiv(part.right() + MARGIN - 1, CELL));
            int y1 = Math.min(this.rows - 1, Math.floorDiv(part.bottom() + MARGIN - 1, CELL));
            for (int y = y0; y <= y1; y++) {
                for (int x = x0; x <= x1; x++) {
                    this.used[y * this.columns + x] = true;
                }
            }
        }

        int[] rectangles() {
            IntArrayList found = new IntArrayList();
            for (int y = 0; y < this.rows; y++) {
                for (int x = 0; x < this.columns; x++) {
                    if (this.used[y * this.columns + x]) {
                        int right = x + 1;
                        while (right < this.columns && this.used[y * this.columns + right]) {
                            right++;
                        }

                        int bottom = y;
                        do {
                            for (int i = x; i < right; i++) {
                                this.used[bottom * this.columns + i] = false;
                            }

                            bottom++;
                        } while (bottom < this.rows && this.full(bottom, x, right));

                        found.add(x * CELL);
                        found.add(y * CELL);
                        found.add(Math.min(this.width, right * CELL));
                        found.add(Math.min(this.height, bottom * CELL));
                    }
                }
            }

            return found.toIntArray();
        }

        private boolean full(int row, int left, int right) {
            for (int x = left; x < right; x++) {
                if (!this.used[row * this.columns + x]) {
                    return false;
                }
            }

            return true;
        }
    }
}
