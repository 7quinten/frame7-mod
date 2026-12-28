package q.frame7.mixin;

import net.minecraft.world.entity.Avatar;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import q.frame7.Gear;

@Mixin(Avatar.class)
public abstract class AvatarMixin implements Gear.Holder {
    @Unique
    private @Nullable Gear frame7$gear;

    @Override
    public Gear frame7$gear() {
        if (this.frame7$gear == null) {
            this.frame7$gear = new Gear();
        }

        return this.frame7$gear;
    }
}
