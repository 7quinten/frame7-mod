package q.frame7.mixin;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.jspecify.annotations.Nullable;
import q.frame7.Instanced;
import q.frame7.Keyframes;
import q.frame7.RetainedFrame;

@Mixin(targets = "net.minecraft.client.renderer.feature.RenderTypeFeatureRenderer$Group")
public abstract class RenderTypeGroupMixin implements RetainedFrame.Refreshable, Instanced.Group {
    @Shadow
    @Final
    private StagedVertexBuffer stagedBuffer;
    @Shadow
    @Final
    private boolean canReorder;
    @Shadow
    @Final
    private List<StagedVertexBuffer.Draw> draws;
    @Shadow
    @Final
    private List<PreparedRenderType> drawRenderTypes;
    @Unique
    private List<RenderType> frame7$renderTypes;

    @Inject(method = "getOrAddDraw", at = @At("HEAD"), cancellable = true)
    private void frame7$reuseDraw(RenderType renderType, CallbackInfoReturnable<StagedVertexBuffer.Draw> cir) {
        if ((RetainedFrame.isBuilding() || Keyframes.building) && this.canReorder && this.frame7$renderTypes != null && renderType.canConsolidateConsecutiveGeometry()) {
            int index = this.frame7$renderTypes.indexOf(renderType);
            if (index >= 0) {
                cir.setReturnValue(this.draws.get(index));
            }
        }
    }

    @Inject(method = "getOrAddDraw", at = @At("RETURN"))
    private void frame7$rememberRenderType(RenderType renderType, CallbackInfoReturnable<StagedVertexBuffer.Draw> cir) {
        if (!RetainedFrame.isBuilding() && !Keyframes.building) {
            return;
        }

        if (this.frame7$renderTypes == null) {
            this.frame7$renderTypes = new ArrayList<>();
        }

        if (this.frame7$renderTypes.size() < this.draws.size()) {
            this.frame7$renderTypes.add(renderType);
        }
    }

    @Override
    public void frame7$refresh() {
        for (int i = 0; i < this.draws.size(); i++) {
            this.drawRenderTypes.set(i, this.frame7$renderTypes.get(i).prepare());
            this.stagedBuffer.requestIndexCount(this.draws.get(i));
        }
    }

    @Override
    public StagedVertexBuffer frame7$buffer() {
        return this.stagedBuffer;
    }

    @Override
    public boolean frame7$anyOrder() {
        return this.canReorder;
    }

    @Override
    public void frame7$add(StagedVertexBuffer.Draw draw, PreparedRenderType renderType) {
        this.draws.add(draw);
        this.drawRenderTypes.add(renderType);
        this.frame7$padRenderTypes();
    }

    @Unique
    private void frame7$padRenderTypes() {
        if (!Keyframes.building) {
            return;
        }

        if (this.frame7$renderTypes == null) {
            this.frame7$renderTypes = new ArrayList<>();
        }

        while (this.frame7$renderTypes.size() < this.draws.size()) {
            this.frame7$renderTypes.add(null);
        }
    }

    @Override
    public List<StagedVertexBuffer.Draw> frame7$draws() {
        return this.draws;
    }

    @Override
    public @Nullable RenderType frame7$renderType(int draw) {
        return this.frame7$renderTypes != null && draw < this.frame7$renderTypes.size() ? this.frame7$renderTypes.get(draw) : null;
    }

    @Override
    public void frame7$addFirst(StagedVertexBuffer.Draw draw, PreparedRenderType renderType) {
        this.draws.add(0, draw);
        this.drawRenderTypes.add(0, renderType);
        if (Keyframes.building && this.frame7$renderTypes != null) {
            this.frame7$renderTypes.add(0, null);
        }

        this.frame7$padRenderTypes();
    }
}
