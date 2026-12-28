package q.frame7.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import q.frame7.Retained;
import q.frame7.StaticBlocks;
import q.frame7.Weather;

@Mixin(ClientLevel.class)
public abstract class ClientLevelMixin {
    @Inject(method = "destroyBlockProgress", at = @At("TAIL"))
    private void frame7$onBreaking(int id, BlockPos pos, int progress, CallbackInfo ci) {
        if (progress >= 0 && progress < 10) {
            ClientLevel level = (ClientLevel) (Object) this;
            StaticBlocks.startMoving(level, pos);
            BlockEntity blockEntity = level.getBlockEntity(pos);
            if (blockEntity != null) {
                Retained.changed(blockEntity);
            }
        }
    }

    @WrapMethod(method = "getPrecipitationAt")
    private Biome.Precipitation frame7$precipitation(BlockPos pos, Operation<Biome.Precipitation> original) {
        ClientLevel level = (ClientLevel) (Object) this;
        if (!Weather.active(level)) {
            return original.call(pos);
        }

        int x = pos.getX();
        int y = pos.getY();
        int z = pos.getZ();
        Biome.Precipitation remembered = Weather.remembered(x, y, z);
        if (remembered != null && !Weather.verify) {
            return remembered;
        }

        Biome.Precipitation vanilla = original.call(pos);
        if (remembered != null) {
            Weather.check(remembered, vanilla);
        } else {
            Weather.remember(x, y, z, vanilla);
        }

        return vanilla;
    }
}
