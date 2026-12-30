package q.frame7.mixin;

import com.mojang.renderpearl.backend.vulkan.DestructionQueue;
import it.unimi.dsi.fastutil.objects.ReferenceArrayList;
import it.unimi.dsi.fastutil.objects.ReferenceList;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import q.frame7.MoreTurns;

@Mixin(DestructionQueue.class)
public abstract class DestructionQueueMixin<T> implements MoreTurns {
    @Shadow
    @Final
    private ReferenceList<ReferenceArrayList<T>> destructionQueues;

    @Override
    public void frame7$addTurn() {
        this.destructionQueues.add(new ReferenceArrayList<>());
    }
}
