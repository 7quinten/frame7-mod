package q.frame7;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.object.skull.SkullModelBase;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.blockentity.SkullBlockRenderer;
import net.minecraft.client.renderer.blockentity.state.SkullBlockRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.ReloadableTexture;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.client.renderer.texture.UvMapping;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.block.SkullBlock;
import net.minecraft.world.level.block.entity.SkullBlockEntity;
import org.jspecify.annotations.Nullable;

final class HeadAtlas {
    private static final Identifier ID = Identifier.fromNamespaceAndPath("frame7", "heads");
    private static final int SIZE = 1024;
    private static final int SKIN = 64;
    private static final int ROWS = 16;
    private static final int CELL_WIDTH = SKIN + 2;
    private static final int CELL_HEIGHT = ROWS + 2;
    private static final int COLUMNS = SIZE / CELL_WIDTH;
    private static final int CAPACITY = COLUMNS * (SIZE / CELL_HEIGHT);

    private static final Map<Identifier, Cell> CELLS = new HashMap<>();
    @Nullable
    private static Sheet sheet;

    private HeadAtlas() {
    }

    static boolean submit(
        Minecraft client, SkullBlockRenderer renderer, SkullBlockEntity head, SkullBlockRenderState state, PoseStack pose, SubmitNodeStorage storage
    ) {
        ResolvableProfile owner = head.getOwnerProfile();
        if (state.skullType != SkullBlock.Types.PLAYER || owner == null) {
            return false;
        }

        Cell cell = cell(client, client.playerSkinRenderCache().getOrDefault(owner).playerSkin().body().texturePath());
        if (cell == null) {
            return false;
        }

        SkullModelBase model = renderer.modelByType.apply(state.skullType);
        SkullModelBase.State modelState = new SkullModelBase.State();
        modelState.animationPos = state.animationProgress;
        pose.pushPose();
        pose.mulPose(state.transformation);
        storage.submitModel(model, modelState, pose, RenderTypes.entityTranslucent(ID), state.lightCoords, OverlayTexture.NO_OVERLAY, -1, cell, 0);
        pose.popPose();
        return true;
    }

    static void clear() {
        CELLS.clear();
    }

    @Nullable
    private static Cell cell(Minecraft client, Identifier skin) {
        AbstractTexture texture = client.getTextureManager().getTexture(skin);
        Cell cell = CELLS.get(skin);
        if (cell != null && cell.source == texture) {
            return cell.usable ? cell : null;
        }

        int index = cell != null ? cell.index : CELLS.size();
        if (index >= CAPACITY) {
            return null;
        }

        cell = new Cell(texture, index, copy(client, texture, index));
        CELLS.put(skin, cell);
        return cell.usable ? cell : null;
    }

    private static boolean copy(Minecraft client, AbstractTexture texture, int index) {
        if (texture instanceof DynamicTexture downloaded) {
            return copy(client, downloaded.getPixels(), index);
        }

        if (texture instanceof ReloadableTexture builtIn) {
            try (TextureContents contents = builtIn.loadContents(client.getResourceManager())) {
                return copy(client, contents.image(), index);
            } catch (IOException e) {
                return false;
            }
        }

        return false;
    }

    private static boolean copy(Minecraft client, @Nullable NativeImage skin, int index) {
        if (skin == null || skin.isClosed() || skin.getWidth() != SKIN || skin.getHeight() != SKIN) {
            return false;
        }

        try (NativeImage image = new NativeImage(CELL_WIDTH, CELL_HEIGHT, false)) {
            for (int y = 0; y < CELL_HEIGHT; y++) {
                for (int x = 0; x < CELL_WIDTH; x++) {
                    image.setPixel(x, y, skin.getPixel(Math.clamp(x - 1, 0, SKIN - 1), Math.clamp(y - 1, 0, ROWS - 1)));
                }
            }

            RenderSystem.getDevice().createCommandEncoder().writeToTexture(texture(client), image, 0, 0, left(index), top(index));
        }

        return true;
    }

    private static GpuTexture texture(Minecraft client) {
        if (sheet == null) {
            sheet = new Sheet();
            client.getTextureManager().register(ID, sheet);
        }

        return sheet.getTexture();
    }

    private static int left(int index) {
        return index % COLUMNS * CELL_WIDTH;
    }

    private static int top(int index) {
        return index / COLUMNS * CELL_HEIGHT;
    }

    private static final class Cell implements UvMapping {
        private final AbstractTexture source;
        private final int index;
        private final boolean usable;

        private Cell(AbstractTexture source, int index, boolean usable) {
            this.source = source;
            this.index = index;
            this.usable = usable;
        }

        @Override
        public float getU(float offset) {
            return (left(this.index) + 1 + offset * SKIN) / SIZE;
        }

        @Override
        public float getV(float offset) {
            return (top(this.index) + 1 + offset * SKIN) / SIZE;
        }
    }

    private static final class Sheet extends AbstractTexture {
        private Sheet() {
            GpuDevice device = RenderSystem.getDevice();
            this.texture = device.createTexture("Frame7 heads", GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING, GpuFormat.RGBA8_UNORM, SIZE, SIZE, 1, 1);
            this.textureView = device.createTextureView(this.texture);
            this.sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
        }
    }
}
