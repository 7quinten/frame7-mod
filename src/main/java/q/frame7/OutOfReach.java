package q.frame7;

import java.lang.reflect.Method;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

final class OutOfReach {
    private static final BlockEntity[] NOTHING = new BlockEntity[0];
    private static final ClassValue<Boolean> PLAIN = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            for (Method method : type.getMethods()) {
                if (method.getName().equals("shouldRender") && method.getDeclaringClass() != BlockEntityRenderer.class) {
                    return false;
                }
            }

            return true;
        }
    };

    private final BlockEntity[] blocks;
    private final double reach;
    private int minX = Integer.MAX_VALUE;
    private int minY = Integer.MAX_VALUE;
    private int minZ = Integer.MAX_VALUE;
    private int maxX = Integer.MIN_VALUE;
    private int maxY = Integer.MIN_VALUE;
    private int maxZ = Integer.MIN_VALUE;

    OutOfReach(BlockEntityRenderDispatcher dispatcher, BlockEntity[] blocks) {
        this.blocks = blocks;
        double farthest = 0.0;
        for (BlockEntity block : blocks) {
            BlockEntityRenderer<?, ?> renderer = dispatcher.getRenderer(block);
            if (renderer == null) {
                continue;
            }

            farthest = Math.max(farthest, PLAIN.get(renderer.getClass()) ? renderer.getViewDistance() : Double.POSITIVE_INFINITY);
            BlockPos pos = block.getBlockPos();
            this.minX = Math.min(this.minX, pos.getX());
            this.minY = Math.min(this.minY, pos.getY());
            this.minZ = Math.min(this.minZ, pos.getZ());
            this.maxX = Math.max(this.maxX, pos.getX());
            this.maxY = Math.max(this.maxY, pos.getY());
            this.maxZ = Math.max(this.maxZ, pos.getZ());
        }

        this.reach = farthest * farthest;
    }

    BlockEntity[] from(Vec3 camera) {
        double x = outside(camera.x, this.minX + 0.5, this.maxX + 0.5);
        double y = outside(camera.y, this.minY + 0.5, this.maxY + 0.5);
        double z = outside(camera.z, this.minZ + 0.5, this.maxZ + 0.5);
        return x * x + y * y + z * z > this.reach ? NOTHING : this.blocks;
    }

    private static double outside(double value, double min, double max) {
        return value < min ? min - value : Math.max(value - max, 0.0);
    }
}
