package q.frame7;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;

public final class MapAtlas {
    private static final int SIZE = 2048;
    private static final int MAP = 128;
    private static final int CELL = MAP + 2;
    private static final int COLUMNS = SIZE / CELL;
    private static final int PER_SHEET = COLUMNS * COLUMNS;
    private static final int MAX_SHEETS = 8;
    private static final long UPDATE_NANOS = 500_000L;

    private static final Map<Identifier, Cell> CELLS = new HashMap<>();
    private static final List<Sheet> SHEETS = new ArrayList<>();
    private static final Set<Source> OUTDATED = new LinkedHashSet<>();
    @Nullable
    private static NativeImage scratch;
    private static boolean open;

    private MapAtlas() {
    }

    public interface Source {
        void frame7$bringUpToDate();
    }

    static void open(boolean on) {
        open = on;
    }

    public static boolean submit(SubmitNodeCollector collector, PoseStack pose, Identifier map, int light) {
        Cell cell = open ? cell(map) : null;
        if (cell == null) {
            return false;
        }

        float u0 = cell.u(0);
        float u1 = cell.u(MAP);
        float v0 = cell.v(0);
        float v1 = cell.v(MAP);
        collector.submitCustomGeometry(pose, RenderTypes.text(cell.sheet.id), (last, buffer) -> {
            buffer.addVertex(last, 0.0F, 128.0F, -0.01F).setColor(-1).setUv(u0, v1).setLight(light);
            buffer.addVertex(last, 128.0F, 128.0F, -0.01F).setColor(-1).setUv(u1, v1).setLight(light);
            buffer.addVertex(last, 128.0F, 0.0F, -0.01F).setColor(-1).setUv(u1, v0).setLight(light);
            buffer.addVertex(last, 0.0F, 0.0F, -0.01F).setColor(-1).setUv(u0, v0).setLight(light);
        });
        return true;
    }

    public static void outdated(Identifier map, Source source) {
        if (CELLS.containsKey(map)) {
            OUTDATED.add(source);
        }
    }

    public static void closed(Source source) {
        OUTDATED.remove(source);
    }

    static void update() {
        if (OUTDATED.isEmpty()) {
            return;
        }

        long end = System.nanoTime() + UPDATE_NANOS;
        Iterator<Source> sources = OUTDATED.iterator();
        do {
            Source source = sources.next();
            sources.remove();
            source.frame7$bringUpToDate();
        } while (sources.hasNext() && System.nanoTime() < end);
    }

    public static void uploaded(Identifier map, DynamicTexture texture) {
        Cell cell = CELLS.get(map);
        if (cell != null && cell.source == texture) {
            copy(texture, cell);
        }
    }

    static void clear() {
        CELLS.clear();
        OUTDATED.clear();
    }

    @Nullable
    private static Cell cell(Identifier map) {
        AbstractTexture texture = Minecraft.getInstance().getTextureManager().getTexture(map);
        Cell cell = CELLS.get(map);
        if (cell != null && cell.source == texture) {
            return cell.usable ? cell : null;
        }

        int index = cell != null ? cell.index : CELLS.size();
        if (index >= PER_SHEET * MAX_SHEETS) {
            return null;
        }

        while (SHEETS.size() <= index / PER_SHEET) {
            SHEETS.add(new Sheet(SHEETS.size()));
        }

        cell = new Cell(texture, SHEETS.get(index / PER_SHEET), index);
        cell.usable = texture instanceof DynamicTexture pixels && copy(pixels, cell);
        CELLS.put(map, cell);
        return cell.usable ? cell : null;
    }

    private static boolean copy(DynamicTexture texture, Cell cell) {
        NativeImage map = texture.getPixels();
        if (map == null || map.isClosed() || map.getWidth() != MAP || map.getHeight() != MAP || map.format() != NativeImage.Format.RGBA) {
            return false;
        }

        if (scratch == null) {
            scratch = new NativeImage(CELL, CELL, false);
        }

        int row = MAP * 4;
        for (int y = 0; y < CELL; y++) {
            long from = map.getPointer() + (long) Math.clamp(y - 1, 0, MAP - 1) * row;
            long to = scratch.getPointer() + (long) y * CELL * 4;
            MemoryUtil.memPutInt(to, MemoryUtil.memGetInt(from));
            MemoryUtil.memCopy(from, to + 4, row);
            MemoryUtil.memPutInt(to + 4 + row, MemoryUtil.memGetInt(from + row - 4));
        }

        RenderSystem.getDevice().createCommandEncoder().writeToTexture(cell.sheet.getTexture(), scratch, 0, 0, cell.left, cell.top);
        return true;
    }

    private static final class Cell {
        private final AbstractTexture source;
        private final Sheet sheet;
        private final int index;
        private final int left;
        private final int top;
        private boolean usable;

        private Cell(AbstractTexture source, Sheet sheet, int index) {
            this.source = source;
            this.sheet = sheet;
            this.index = index;
            this.left = index % PER_SHEET % COLUMNS * CELL;
            this.top = index % PER_SHEET / COLUMNS * CELL;
        }

        private float u(int pixel) {
            return (this.left + 1 + pixel) / (float) SIZE;
        }

        private float v(int pixel) {
            return (this.top + 1 + pixel) / (float) SIZE;
        }
    }

    private static final class Sheet extends AbstractTexture {
        private final Identifier id;

        private Sheet(int number) {
            this.id = Identifier.fromNamespaceAndPath("frame7", "maps/" + number);
            GpuDevice device = RenderSystem.getDevice();
            this.texture = device.createTexture(
                "Frame7 maps " + number, GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING, GpuFormat.RGBA8_UNORM, SIZE, SIZE, 1, 1
            );
            this.textureView = device.createTextureView(this.texture);
            this.sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
            Minecraft.getInstance().getTextureManager().register(this.id, this);
        }
    }
}
