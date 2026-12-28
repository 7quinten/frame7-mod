package q.frame7;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BeaconBeamOwner;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class BeaconBeams {
    private static final int TOP = 2048;
    public static boolean enabled = true;

    private BeaconBeams() {
    }

    public static boolean inView(BlockEntity blockEntity, Vec3 camera) {
        Frustum frustum = Seen.Frame.frustum;
        if (!enabled || frustum == null || !(blockEntity instanceof BeaconBeamOwner owner)) {
            return true;
        }

        List<BeaconBeamOwner.Section> sections = owner.getBeamSections();
        if (sections.isEmpty()) {
            return true;
        }

        int height = TOP;
        for (int i = 0; i < sections.size() - 1; i++) {
            height += sections.get(i).getHeight();
        }

        BlockPos pos = blockEntity.getBlockPos();
        float distance = (float) camera.subtract(Vec3.atCenterOf(pos)).horizontalDistance();
        LocalPlayer player = Minecraft.getInstance().player;
        float scale = player != null && player.isScoping() ? 1.0F : Math.max(1.0F, distance / 96.0F);
        double half = 0.25 * scale + 0.125;
        double x = pos.getX() + 0.5;
        double z = pos.getZ() + 0.5;
        return frustum.isVisible(new AABB(x - half, pos.getY(), z - half, x + half, (double) pos.getY() + height, z + half));
    }
}
