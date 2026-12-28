package q.frame7.mixin;

import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import q.frame7.ArmorPixels;
import q.frame7.PlayerBoxes;

@Mixin(AvatarRenderState.class)
public abstract class AvatarRenderStateMixin implements PlayerBoxes.Wearer {
    @Unique
    private static final int FRAME7$PIECES = 5;
    @Unique
    private PlayerBoxes.Pose frame7$pose;
    @Unique
    private Object[] frame7$worn;

    @Override
    public PlayerBoxes.Pose frame7$pose() {
        return this.frame7$pose;
    }

    @Override
    public void frame7$setPose(PlayerBoxes.Pose pose) {
        this.frame7$pose = pose;
    }

    @Override
    public ArmorPixels.@Nullable Worn frame7$worn(PlayerModel model) {
        if (this.frame7$worn != null) {
            for (int i = 0; i < this.frame7$worn.length; i += 2) {
                if (this.frame7$worn[i] == model) {
                    return (ArmorPixels.Worn) this.frame7$worn[i + 1];
                }
            }
        }

        return null;
    }

    @Override
    public void frame7$wear(PlayerModel model, ArmorPixels.@Nullable Worn worn) {
        if (this.frame7$worn == null) {
            this.frame7$worn = new Object[FRAME7$PIECES * 2];
        }

        for (int i = 0; i < this.frame7$worn.length; i += 2) {
            if (this.frame7$worn[i] == model || this.frame7$worn[i] == null) {
                this.frame7$worn[i] = model;
                this.frame7$worn[i + 1] = worn;
                return;
            }
        }
    }
}
