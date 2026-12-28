package q.frame7.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import q.frame7.Retained;
import q.frame7.StaticBlocks;

@Mixin(Level.class)
public abstract class LevelMixin {
    @Inject(method = "blockEvent", at = @At("TAIL"))
    private void frame7$onBlockEvent(BlockPos pos, Block block, int b0, int b1, CallbackInfo ci) {
        if ((Object) this instanceof ClientLevel level) {
            StaticBlocks.startMoving(level, pos);
            BlockEntity blockEntity = level.getBlockEntity(pos);
            if (blockEntity != null) {
                Retained.changed(blockEntity);
            }
        }
    }
}
