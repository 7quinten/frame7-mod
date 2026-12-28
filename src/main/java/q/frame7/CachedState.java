package q.frame7;

import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import org.jspecify.annotations.Nullable;

public interface CachedState {
    @Nullable
    BlockEntityRenderState frame7$get();

    void frame7$store(BlockEntityRenderState state);
}
