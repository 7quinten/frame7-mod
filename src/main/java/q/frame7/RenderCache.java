package q.frame7;

import net.minecraft.client.renderer.blockentity.AbstractSignRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.CampfireRenderer;
import net.minecraft.client.renderer.blockentity.ChestRenderer;
import net.minecraft.client.renderer.blockentity.ShelfRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.blockentity.state.ChestRenderState;

public final class RenderCache {
    public static boolean enabled = true;
    public static boolean blockStates = true;
    public static long tick;

    private RenderCache() {
    }

    public static boolean isCacheable(BlockEntityRenderer<?, ?> renderer, BlockEntityRenderState state, float partialTicks) {
        if (renderer instanceof ChestRenderer) {
            return state instanceof ChestRenderState chest && chest.open == 0.0F && partialTicks > 0.0F;
        }

        return renderer instanceof ShelfRenderer || renderer instanceof AbstractSignRenderer<?> || renderer instanceof CampfireRenderer;
    }
}
