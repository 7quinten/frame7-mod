package q.frame7;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.FilterMode;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.jspecify.annotations.Nullable;

public final class GuiPicture {
    private static @Nullable GuiPicture drawing;

    private final String name;
    final GuiRenderState state = new GuiRenderState();
    private @Nullable GuiRenderer renderer;
    private @Nullable RenderTarget texture;
    private int guiScale;

    GuiPicture(String name) {
        this.name = name;
    }

    public static RenderTarget target(RenderTarget screen) {
        return drawing != null && drawing.texture != null ? drawing.texture : screen;
    }

    GuiGraphicsExtractor canvas(Minecraft client, GuiGraphicsExtractor screen) {
        this.state.reset();
        GuiGraphicsExtractor canvas = new GuiGraphicsExtractor(client, this.state, 0, 0);
        canvas.pose().set(screen.pose());
        return canvas;
    }

    boolean fits(Window window) {
        return this.texture != null
            && this.texture.width == window.getWidth()
            && this.texture.height == window.getHeight()
            && this.guiScale == window.getGuiScale();
    }

    void fit(Window window) {
        if (this.texture == null) {
            this.texture = new TextureTarget(this.name, window.getWidth(), window.getHeight(), GpuFormat.RGBA8_UNORM, GpuFormat.D32_FLOAT);
        } else if (this.texture.width != window.getWidth() || this.texture.height != window.getHeight()) {
            this.texture.resize(window.getWidth(), window.getHeight());
        }

        this.guiScale = window.getGuiScale();
    }

    void draw(GameRenderer gameRenderer) {
        if (this.renderer == null) {
            this.renderer = new GuiRenderer(this.state, gameRenderer.featureRenderDispatcher(), List.of());
        }

        RenderSystem.getDevice()
            .createCommandEncoder()
            .clearColorAndDepthTextures(this.texture.getColorTexture(), GuiRenderer.CLEAR_COLOR, this.texture.getDepthTexture(), 0.0);
        drawing = this;
        try {
            this.renderer.render();
            this.renderer.endFrame();
        } finally {
            drawing = null;
        }
    }

    TextureSetup textureSetup() {
        return TextureSetup.singleTexture(this.texture.getColorTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
    }
}
