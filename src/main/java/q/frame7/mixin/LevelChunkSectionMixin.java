package q.frame7.mixin;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import q.frame7.SectionEdits;

@Mixin(LevelChunkSection.class)
public abstract class LevelChunkSectionMixin implements SectionEdits {
    @Unique
    private int frame7$edits;

    @Inject(method = "setBlockState(IIILnet/minecraft/world/level/block/state/BlockState;Z)Lnet/minecraft/world/level/block/state/BlockState;", at = @At("HEAD"))
    private void frame7$onSet(int x, int y, int z, BlockState state, boolean checkThreading, CallbackInfoReturnable<BlockState> cir) {
        this.frame7$edits++;
    }

    @Inject(method = "read", at = @At("HEAD"))
    private void frame7$onRead(FriendlyByteBuf buffer, CallbackInfo ci) {
        this.frame7$edits++;
    }

    @Override
    public int frame7$edits() {
        return this.frame7$edits;
    }
}
