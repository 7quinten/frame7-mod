package q.frame7.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import q.frame7.LightSort;

@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.util.sorting.RadixSort", remap = false)
public abstract class SodiumRadixSortMixin {
    @Inject(method = "sortIndirect([I[IZ)V", at = @At("HEAD"), cancellable = true, require = 0)
    private static void frame7$lightSort(int[] order, int[] keys, boolean stable, CallbackInfo ci) {
        if (LightSort.sort(order, keys)) {
            ci.cancel();
        }
    }
}
