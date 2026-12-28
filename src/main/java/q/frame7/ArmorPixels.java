package q.frame7;

import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.ReloadableTexture;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.equipment.trim.ArmorTrim;
import org.jspecify.annotations.Nullable;

public final class ArmorPixels {
    private static final int LOADS_PER_FRAME = 2;
    private static final int MAX_TRIMS = 1024;

    private static final Reference2ObjectOpenHashMap<EquipmentClientInfo, ArmorPixels[]> PIECES = new Reference2ObjectOpenHashMap<>();
    private static final Map<Identifier, @Nullable UsedPixels> TEXTURES = new HashMap<>();
    private static int loads;

    private final EquipmentClientInfo info;
    private final EquipmentClientInfo.LayerType type;
    private final List<RenderType> renderTypes = new ArrayList<>();
    private final Map<@Nullable Identifier, Worn> byTexture = new HashMap<>();
    private final Reference2ObjectOpenHashMap<@Nullable ArmorTrim, Worn> byTrim = new Reference2ObjectOpenHashMap<>();

    public record Worn(ArmorPixels piece, boolean trimmed, @Nullable UsedPixels pixels) {
        boolean includes(RenderType renderType) {
            return this.piece.renderTypes.contains(renderType);
        }
    }

    private ArmorPixels(EquipmentClientInfo info, EquipmentClientInfo.LayerType type) {
        this.info = info;
        this.type = type;
        for (EquipmentClientInfo.Layer layer : info.getLayers(type)) {
            this.renderTypes.add(RenderTypes.armorCutoutNoCull(layer.getTextureLocation(type)));
            this.renderTypes.add(RenderTypes.armorCutoutNoCullGlint(layer.getTextureLocation(type)));
        }
    }

    static void clear() {
        PIECES.clear();
        TEXTURES.clear();
    }

    static void startFrame() {
        loads = 0;
    }

    @Nullable
    public static Worn find(EquipmentClientInfo info, EquipmentClientInfo.LayerType type, @Nullable ArmorTrim trim) {
        ArmorPixels[] pieces = PIECES.get(info);
        if (pieces == null) {
            PIECES.put(info, pieces = new ArmorPixels[EquipmentClientInfo.LayerType.values().length]);
        }

        ArmorPixels piece = pieces[type.ordinal()];
        if (piece == null) {
            pieces[type.ordinal()] = piece = new ArmorPixels(info, type);
        }

        Worn worn = piece.byTrim.get(trim);
        return worn != null ? worn : piece.load(trim);
    }

    @Nullable
    private Worn load(@Nullable ArmorTrim trim) {
        Identifier trimTexture = trim == null ? null : this.texture(trim);
        Worn worn = this.byTexture.get(trimTexture);
        if (worn == null) {
            List<Identifier> textures = new ArrayList<>();
            boolean known = true;
            for (EquipmentClientInfo.Layer layer : this.info.getLayers(this.type)) {
                known &= !layer.usePlayerTexture();
                textures.add(layer.getTextureLocation(this.type));
            }

            if (trimTexture != null) {
                textures.add(trimTexture);
            }

            UsedPixels all = new UsedPixels();
            for (Identifier texture : textures) {
                if (!TEXTURES.containsKey(texture)) {
                    if (loads >= LOADS_PER_FRAME) {
                        return null;
                    }

                    loads++;
                    TEXTURES.put(texture, read(texture, texture == trimTexture));
                }

                UsedPixels used = TEXTURES.get(texture);
                if (used == null) {
                    known = false;
                } else {
                    all.add(used);
                }
            }

            this.byTexture.put(trimTexture, worn = new Worn(this, trim != null, known ? all : null));
        }

        if (this.byTrim.size() >= MAX_TRIMS) {
            this.byTrim.clear();
        }

        this.byTrim.put(trim, worn);
        return worn;
    }

    private Identifier texture(ArmorTrim trim) {
        Identifier texture = trim.pattern().value().assetId();
        for (EquipmentClientInfo.TrimOverride override : this.info.trimOverrides()) {
            if (override.predicate().matches(trim)) {
                texture = override.textureId().orElse(texture);
                break;
            }
        }

        return texture.withPath(path -> "textures/" + this.type.trimAssetPrefix() + "/" + path + ".png");
    }

    @Nullable
    private static UsedPixels read(Identifier texture, boolean trim) {
        Minecraft client = Minecraft.getInstance();
        if (!trim && !(client.getTextureManager().getTexture(texture) instanceof ReloadableTexture)) {
            return null;
        }

        try (TextureContents contents = TextureContents.load(client.getResourceManager(), texture)) {
            UsedPixels used = new UsedPixels();
            return !contents.blur() && used.add(contents.image()) ? used : null;
        } catch (IOException e) {
            return null;
        }
    }
}
