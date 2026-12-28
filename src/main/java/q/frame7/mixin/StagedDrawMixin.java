package q.frame7.mixin;

import net.minecraft.client.renderer.StagedVertexBuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import q.frame7.Instanced;

@Mixin(StagedVertexBuffer.Draw.class)
public abstract class StagedDrawMixin implements Instanced.Holder {
    @Unique
    private Instanced.Drawing frame7$drawing;

    @Override
    public Instanced.Drawing frame7$drawing() {
        return this.frame7$drawing;
    }

    @Override
    public void frame7$setDrawing(Instanced.Drawing drawing) {
        this.frame7$drawing = drawing;
    }
}
