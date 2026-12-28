package q.frame7.mixin;

import java.util.List;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.SyncedDataHolder;
import net.minecraft.network.syncher.SynchedEntityData;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import q.frame7.Retainable;
import q.frame7.Retained;

@Mixin(SynchedEntityData.class)
public abstract class SynchedEntityDataMixin {
    @Shadow
    @Final
    private SyncedDataHolder entity;

    @Inject(method = "assignValues", at = @At("TAIL"))
    private void frame7$onServerData(List<SynchedEntityData.DataValue<?>> items, CallbackInfo ci) {
        this.frame7$changed();
    }

    @Inject(
        method = "set(Lnet/minecraft/network/syncher/EntityDataAccessor;Ljava/lang/Object;Z)V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/network/syncher/SynchedEntityData$DataItem;setDirty(Z)V")
    )
    private <T> void frame7$onLocalData(EntityDataAccessor<T> accessor, T value, boolean forceDirty, CallbackInfo ci) {
        this.frame7$changed();
    }

    @Unique
    private void frame7$changed() {
        if (this.entity instanceof Retainable thing && thing.frame7$state() != Retainable.NONE) {
            Retained.changed(thing);
        }
    }
}
