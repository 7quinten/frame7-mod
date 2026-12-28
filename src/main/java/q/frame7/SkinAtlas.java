package q.frame7;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import java.io.IOException;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.ReloadableTexture;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.client.renderer.texture.UvMapping;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

final class SkinAtlas {
    static final Identifier ID = Identifier.fromNamespaceAndPath("frame7", "skins");
    private static final int SIZE = 2048;
    private static final int SKIN = 64;
    private static final int CELL = SKIN + 2;
    private static final int COLUMNS = SIZE / CELL;
    private static final int COPIES_PER_FRAME = 2;
    private static final int UNUSED_TICKS = 100;
    private static final int VISIBLE_ALPHA = 26;
    private static final boolean[] USED = usedPixels();

    private static final Reference2ObjectOpenHashMap<RenderType, Cell> CELLS = new Reference2ObjectOpenHashMap<>();
    private static final @Nullable Cell[] SLOTS = new Cell[COLUMNS * COLUMNS];
    private static int copies;
    @Nullable
    private static Sheet sheet;

    private SkinAtlas() {
    }

    static void clear() {
        CELLS.clear();
        Arrays.fill(SLOTS, null);
    }

    static void startFrame() {
        copies = 0;
    }

    @Nullable
    static Cell find(RenderType renderType) {
        Cell cell = CELLS.get(renderType);
        if (cell == null) {
            RenderSetup.TextureBinding binding = renderType.state.textures.get("Sampler0");
            if (binding == null) {
                return null;
            }

            CELLS.put(renderType, cell = new Cell(renderType, binding.location()));
        }

        cell.lastUsed = RenderCache.tick;
        Minecraft client = Minecraft.getInstance();
        AbstractTexture texture = client.getTextureManager().getTexture(cell.skin);
        if (cell.source != texture) {
            if (copies >= COPIES_PER_FRAME) {
                return null;
            }

            copies++;
            cell.load(client, texture);
        }

        return cell.solid ? cell : null;
    }

    private static int freeSlot() {
        for (int slot = 0; slot < SLOTS.length; slot++) {
            Cell taken = SLOTS[slot];
            if (taken == null) {
                return slot;
            }

            if (taken.lastUsed < RenderCache.tick - UNUSED_TICKS) {
                CELLS.remove(taken.renderType);
                return slot;
            }
        }

        return -1;
    }

    private static boolean[] usedPixels() {
        int[][] boxes = {
            {0, 0, 8, 8, 8}, {32, 0, 8, 8, 8}, {16, 16, 8, 12, 4}, {16, 32, 8, 12, 4}, {40, 16, 4, 12, 4}, {40, 32, 4, 12, 4},
            {32, 48, 4, 12, 4}, {48, 48, 4, 12, 4}, {0, 16, 4, 12, 4}, {0, 32, 4, 12, 4}, {16, 48, 4, 12, 4}, {0, 48, 4, 12, 4}
        };
        boolean[] used = new boolean[SKIN * SKIN];
        for (int[] box : boxes) {
            int width = box[2];
            int height = box[3];
            int depth = box[4];
            for (int y = 0; y < depth + height; y++) {
                boolean ends = y < depth;
                int from = ends ? depth : 0;
                int to = ends ? depth + 2 * width : 2 * depth + 2 * width;
                for (int x = from; x < to; x++) {
                    used[(box[1] + y) * SKIN + box[0] + x] = true;
                }
            }
        }

        return used;
    }

    private static GpuTexture texture(Minecraft client) {
        if (sheet == null) {
            sheet = new Sheet();
            client.getTextureManager().register(ID, sheet);
        }

        return sheet.getTexture();
    }

    static final class Cell implements UvMapping {
        private final RenderType renderType;
        private final Identifier skin;
        @Nullable
        private AbstractTexture source;
        private int slot = -1;
        private boolean solid;
        private UsedPixels used = new UsedPixels();
        private long lastUsed;

        private Cell(RenderType renderType, Identifier skin) {
            this.renderType = renderType;
            this.skin = skin;
        }

        private void load(Minecraft client, AbstractTexture texture) {
            this.source = texture;
            this.solid = false;
            if (texture instanceof DynamicTexture downloaded) {
                this.copy(client, downloaded.getPixels());
            } else if (texture instanceof ReloadableTexture builtIn) {
                try (TextureContents contents = builtIn.loadContents(client.getResourceManager())) {
                    this.copy(client, contents.image());
                } catch (IOException e) {
                    this.solid = false;
                }
            }
        }

        private void copy(Minecraft client, @Nullable NativeImage image) {
            if (image == null || image.isClosed() || image.getWidth() != SKIN || image.getHeight() != SKIN || !isSolid(image)) {
                return;
            }

            if (this.slot < 0) {
                this.slot = freeSlot();
                if (this.slot < 0) {
                    return;
                }

                SLOTS[this.slot] = this;
            }

            try (NativeImage cell = new NativeImage(CELL, CELL, false)) {
                for (int y = 0; y < CELL; y++) {
                    for (int x = 0; x < CELL; x++) {
                        cell.setPixel(x, y, image.getPixel(Math.clamp(x - 1, 0, SKIN - 1), Math.clamp(y - 1, 0, SKIN - 1)));
                    }
                }

                RenderSystem.getDevice().createCommandEncoder().writeToTexture(texture(client), cell, 0, 0, this.left(), this.top());
            }

            this.used = new UsedPixels();
            this.solid = this.used.add(image);
        }

        UsedPixels used() {
            return this.used;
        }

        private static boolean isSolid(NativeImage image) {
            for (int i = 0; i < USED.length; i++) {
                int alpha = image.getPixel(i % SKIN, i / SKIN) >>> 24;
                if (USED[i] && alpha >= VISIBLE_ALPHA && alpha != 255) {
                    return false;
                }
            }

            return true;
        }

        private int left() {
            return this.slot % COLUMNS * CELL;
        }

        private int top() {
            return this.slot / COLUMNS * CELL;
        }

        @Override
        public float getU(float offset) {
            return (this.left() + 1 + offset * SKIN) / SIZE;
        }

        @Override
        public float getV(float offset) {
            return (this.top() + 1 + offset * SKIN) / SIZE;
        }
    }

    private static final class Sheet extends AbstractTexture {
        private Sheet() {
            GpuDevice device = RenderSystem.getDevice();
            this.texture = device.createTexture("Frame7 skins", GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING, GpuFormat.RGBA8_UNORM, SIZE, SIZE, 1, 1);
            this.textureView = device.createTextureView(this.texture);
            this.sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
        }
    }
}
