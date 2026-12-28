package q.frame7;

import com.mojang.logging.LogUtils;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.PlayerModelPart;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

public final class OwnPlayer {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final List<String> NEED_ALL = List.of("firstperson", "realcamera", "notenoughanimations", "player-animator", "playeranimator",
        "player_animation_library", "emotecraft", "bendy-lib", "epicfight");

    public static boolean enabled = true;
    private static final boolean CHECK = Boolean.getBoolean("frame7.checkOwnPlayer");
    public static long checked;
    public static long different;

    private static final boolean ALLOWED = NEED_ALL.stream().noneMatch(FabricLoader.getInstance()::isModLoaded);
    private static final AvatarRenderState STATE = new AvatarRenderState();

    private OwnPlayer() {
    }

    @Nullable
    public static EntityRenderState read(Entity entity, Camera camera, float partialTicks) {
        if (!enabled || !ALLOWED || !RenderCache.enabled || !(entity instanceof LocalPlayer player) || camera.entity() != entity
            || camera.isPanoramicMode() || player.isSleeping() || Frame7.shaderPack()) {
            return null;
        }

        Minecraft client = Minecraft.getInstance();
        if (!client.options.getCameraType().isFirstPerson()) {
            return null;
        }

        EntityRenderer<? super LocalPlayer, ?> renderer = client.getEntityRenderDispatcher().getRenderer(player);
        AvatarRenderState state = STATE;
        state.entityType = player.getType();
        state.id = player.getId();
        state.x = net.minecraft.util.Mth.lerp((double) partialTicks, player.xOld, player.getX());
        state.y = net.minecraft.util.Mth.lerp((double) partialTicks, player.yOld, player.getY());
        state.z = net.minecraft.util.Mth.lerp((double) partialTicks, player.zOld, player.getZ());
        state.lightCoords = renderer.getPackedLightCoords(player, partialTicks);
        state.isInvisible = player.isInvisible();
        state.xRot = player.getXRot(partialTicks);
        state.isUpsideDown = player.isModelPartShown(PlayerModelPart.CAPE) && net.minecraft.client.renderer.entity.player.AvatarRenderer.isPlayerUpsideDown(player);
        if (state.isUpsideDown) {
            state.xRot *= -1.0F;
        }

        state.isAutoSpinAttack = player.isAutoSpinAttack();
        state.ticksSinceKineticHitFeedback = player.getTicksSinceLastKineticHitFeedback(partialTicks);
        state.mainArm = player.getMainArm();
        state.currentSwing = player.getCurrentSwing();
        state.swingAnimation = player.getSwingAnimation(partialTicks);
        state.useItemHand = player.getUsedItemHand();
        state.isUsingItem = player.isUsingItem();
        state.ticksUsingItem = player.getTicksUsingItem(partialTicks);
        state.skin = player.getSkin();
        state.isSpectator = player.isSpectator();
        state.showLeftSleeve = player.isModelPartShown(PlayerModelPart.LEFT_SLEEVE);
        state.showRightSleeve = player.isModelPartShown(PlayerModelPart.RIGHT_SLEEVE);
        return state;
    }

    public static void check(EntityRenderState mine, java.util.function.Supplier<EntityRenderState> vanilla) {
        if (!CHECK) {
            return;
        }

        AvatarRenderState a = (AvatarRenderState) mine;
        AvatarRenderState b = (AvatarRenderState) vanilla.get();
        checked++;
        String wrong = (a.entityType != b.entityType ? " type" : "") + (a.id != b.id ? " id" : "") + (a.x != b.x || a.y != b.y || a.z != b.z ? " place" : "")
            + (a.lightCoords != b.lightCoords ? " light" : "") + (a.isInvisible != b.isInvisible ? " invisible" : "") + (a.xRot != b.xRot ? " pitch" : "")
            + (a.isUpsideDown != b.isUpsideDown ? " upsideDown" : "") + (a.isAutoSpinAttack != b.isAutoSpinAttack ? " spin" : "")
            + (a.ticksSinceKineticHitFeedback != b.ticksSinceKineticHitFeedback ? " kinetic" : "") + (a.mainArm != b.mainArm ? " arm" : "")
            + (!java.util.Objects.equals(a.currentSwing, b.currentSwing) ? " swing" : "") + (a.swingAnimation != b.swingAnimation ? " swingAnimation" : "")
            + (a.useItemHand != b.useItemHand ? " useHand" : "") + (a.isUsingItem != b.isUsingItem ? " using" : "") + (a.ticksUsingItem != b.ticksUsingItem ? " useTicks" : "")
            + (!a.skin.equals(b.skin) ? " skin" : "") + (a.isSpectator != b.isSpectator ? " spectator" : "")
            + (a.showLeftSleeve != b.showLeftSleeve || a.showRightSleeve != b.showRightSleeve ? " sleeves" : "");
        if (!wrong.isEmpty() && different++ < 20) {
            LOGGER.error("Frame7: own player read differently:{}", wrong);
        }
    }
}
