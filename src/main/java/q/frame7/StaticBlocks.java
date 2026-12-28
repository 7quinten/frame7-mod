package q.frame7;

import java.util.Iterator;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.ChestRenderer;
import net.minecraft.client.renderer.blockentity.state.ChestRenderState;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.sprite.SpriteId;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemInstance;
import net.minecraft.world.level.block.AbstractChestBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.CopperChestBlock;
import net.minecraft.world.level.block.DecoratedPotBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.TrappedChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.DecoratedPotBlockEntity;
import net.minecraft.world.level.block.entity.DecoratedPotPattern;
import net.minecraft.world.level.block.entity.LidBlockEntity;
import net.minecraft.world.level.block.entity.PotDecorations;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class StaticBlocks {
    public static boolean enabled = true;
    private static final int GRACE_TICKS = 12;

    private static final double MAX_MOVING_DISTANCE = 60.0;

    private static final Map<Long, Long> MOVING = new ConcurrentHashMap<>();
    private static @Nullable ClientLevel level;
    private static volatile @Nullable Models models;

    private StaticBlocks() {
    }

    public static boolean isCandidate(BlockState state) {
        return state.getBlock() instanceof AbstractChestBlock<?> || state.getBlock() instanceof DecoratedPotBlock;
    }

    public static @Nullable StaticModel modelFor(BlockState state, BlockPos pos, @Nullable BlockEntity blockEntity) {
        if (!RenderCache.enabled || !enabled || Editors.INSTALLED || blockEntity == null || MOVING.containsKey(pos.asLong())) {
            return null;
        }

        Models current = currentModels();
        if (blockEntity instanceof DecoratedPotBlockEntity pot) {
            return current == null ? null : current.pot(state, pot.getDecorations());
        }

        return current == null ? null : current.chest(state);
    }

    public static void startMoving(ClientLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!isCandidate(state) || isFar(pos)) {
            return;
        }

        hold(level, pos, state);
        BlockPos other = otherHalf(pos, state);
        if (other != null) {
            hold(level, other, level.getBlockState(other));
        }
    }

    private static void hold(ClientLevel level, BlockPos pos, BlockState state) {
        if (MOVING.put(pos.asLong(), RenderCache.tick + GRACE_TICKS) == null) {
            level.sendBlockUpdated(pos, state, state, 8);
        }
    }

    public static void endTick(@Nullable ClientLevel current) {
        if (current != level) {
            level = current;
            MOVING.clear();
        }

        if (current == null || MOVING.isEmpty()) {
            return;
        }

        for (Iterator<Map.Entry<Long, Long>> it = MOVING.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Long, Long> entry = it.next();
            BlockPos pos = BlockPos.of(entry.getKey());
            if (isFar(pos) || RenderCache.tick >= entry.getValue() && !isMoving(current, pos)) {
                it.remove();
                BlockState state = current.getBlockState(pos);
                current.sendBlockUpdated(pos, state, state, 0);
            }
        }
    }

    private static boolean isFar(BlockPos pos) {
        return !Vec3.atCenterOf(pos).closerThan(Minecraft.getInstance().gameRenderer.mainCamera().position(), MAX_MOVING_DISTANCE);
    }

    private static boolean isMoving(ClientLevel level, BlockPos pos) {
        if (level.destructionProgress().containsKey(pos.asLong()) || isLidOpen(level, pos)) {
            return true;
        }

        BlockPos other = otherHalf(pos, level.getBlockState(pos));
        return other != null && isLidOpen(level, other);
    }

    private static boolean isLidOpen(ClientLevel level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof LidBlockEntity lid && (lid.getOpenNess(0.0F) > 0.0F || lid.getOpenNess(1.0F) > 0.0F);
    }

    private static @Nullable BlockPos otherHalf(BlockPos pos, BlockState state) {
        return state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE
            ? ChestBlock.getConnectedBlockPos(pos, state)
            : null;
    }

    private static @Nullable Models currentModels() {
        TextureAtlasSprite marker = sprite(Sheets.CHEST_REGULAR.single());
        if (marker == null) {
            return null;
        }

        Models current = models;
        if (current == null || current.marker != marker) {
            models = current = new Models(marker);
        }

        return current;
    }

    private static @Nullable TextureAtlasSprite sprite(SpriteId id) {
        TextureAtlasSprite sprite = Minecraft.getInstance().getAtlasManager().get(new SpriteId(TextureAtlas.LOCATION_BLOCKS, id.texture()));
        return sprite.contents().name().equals(id.texture()) ? sprite : null;
    }

    private static final class Models {
        private final TextureAtlasSprite marker;
        private final boolean christmas = ChestRenderer.xmasTextures();
        private final Map<BlockState, Optional<StaticModel>> chests = new ConcurrentHashMap<>();
        private final Map<PotKey, Optional<StaticModel>> pots = new ConcurrentHashMap<>();

        private record PotKey(Direction facing, PotDecorations decorations) {
        }

        private Models(TextureAtlasSprite marker) {
            this.marker = marker;
        }

        private @Nullable StaticModel chest(BlockState state) {
            return this.chests.computeIfAbsent(state, s -> Optional.ofNullable(this.buildChest(s))).orElse(null);
        }

        private @Nullable StaticModel pot(BlockState state, PotDecorations decorations) {
            PotKey key = new PotKey(state.getValue(BlockStateProperties.HORIZONTAL_FACING), decorations);
            return this.pots.computeIfAbsent(key, k -> Optional.ofNullable(buildPot(k))).orElse(null);
        }

        private @Nullable StaticModel buildChest(BlockState state) {
            ChestType type = state.getValueOrElse(ChestBlock.TYPE, ChestType.SINGLE);
            TextureAtlasSprite sprite = sprite(Sheets.chooseSprite(this.material(state), type));
            if (sprite == null) {
                return null;
            }

            EntityModelSet entityModels = Minecraft.getInstance().getEntityModels();
            ModelPart root = entityModels.bakeLayer(ChestRenderer.LAYERS.select(type));
            return StaticModel.chest(root, state.getValue(BlockStateProperties.HORIZONTAL_FACING), sprite);
        }

        private ChestRenderState.ChestMaterialType material(BlockState state) {
            if (state.getBlock() instanceof CopperChestBlock copper) {
                return switch (copper.getState()) {
                    case UNAFFECTED -> ChestRenderState.ChestMaterialType.COPPER_UNAFFECTED;
                    case EXPOSED -> ChestRenderState.ChestMaterialType.COPPER_EXPOSED;
                    case WEATHERED -> ChestRenderState.ChestMaterialType.COPPER_WEATHERED;
                    case OXIDIZED -> ChestRenderState.ChestMaterialType.COPPER_OXIDIZED;
                };
            } else if (state.getBlock() instanceof EnderChestBlock) {
                return ChestRenderState.ChestMaterialType.ENDER_CHEST;
            } else if (this.christmas) {
                return ChestRenderState.ChestMaterialType.CHRISTMAS;
            } else {
                return state.getBlock() instanceof TrappedChestBlock ? ChestRenderState.ChestMaterialType.TRAPPED : ChestRenderState.ChestMaterialType.REGULAR;
            }
        }

        private static @Nullable StaticModel buildPot(PotKey key) {
            TextureAtlasSprite base = sprite(Sheets.DECORATED_POT_BASE);
            TextureAtlasSprite front = side(key.decorations.front());
            TextureAtlasSprite back = side(key.decorations.back());
            TextureAtlasSprite left = side(key.decorations.left());
            TextureAtlasSprite right = side(key.decorations.right());
            if (base == null || front == null || back == null || left == null || right == null) {
                return null;
            }

            EntityModelSet entityModels = Minecraft.getInstance().getEntityModels();
            ModelPart body = entityModels.bakeLayer(ModelLayers.DECORATED_POT_BASE);
            ModelPart sides = entityModels.bakeLayer(ModelLayers.DECORATED_POT_SIDES);
            return StaticModel.pot(body, sides, key.facing, base, front, back, left, right);
        }

        private static @Nullable TextureAtlasSprite side(Optional<? extends ItemInstance> item) {
            Holder<DecoratedPotPattern> pattern = item.isPresent() ? item.get().get(DataComponents.PROVIDES_POTTERY_PATTERN) : null;
            return sprite(pattern == null ? Sheets.DECORATED_POT_SIDE : Sheets.DECORATED_POT_MAPPER.apply(pattern.value().assetId()));
        }
    }
}
