package q.frame7.mixin;

import it.unimi.dsi.fastutil.objects.ReferenceArrayList;
import net.caffeinemc.mods.sodium.client.model.quad.properties.ModelQuadFacing;
import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.TranslucentGeometryCollector;
import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.quad.TQuad;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import q.frame7.FlatWater;

@Mixin(value = TranslucentGeometryCollector.class, remap = false)
public abstract class SodiumWaterFacesMixin implements FlatWater.Faces {
    @Shadow
    private ReferenceArrayList<TQuad>[] quadLists;

    @Override
    public boolean frame7$onlyUpAndDown() {
        for (int i = 0; i < this.quadLists.length; i++) {
            if (this.quadLists[i] != null && i != ModelQuadFacing.POS_Y.ordinal() && i != ModelQuadFacing.NEG_Y.ordinal()) {
                return false;
            }
        }
        return true;
    }
}
