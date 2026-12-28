package q.frame7.mixin;

import net.minecraft.network.chat.MutableComponent;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import q.frame7.SavedText;

@Mixin(MutableComponent.class)
public abstract class MutableComponentMixin implements SavedText.Owner {
    @Unique
    private @Nullable SavedText frame7$saved;
    @Unique
    private boolean frame7$kept;

    @Override
    public @Nullable SavedText frame7$saved() {
        return this.frame7$saved;
    }

    @Override
    public void frame7$saved(SavedText saved) {
        this.frame7$saved = saved;
    }

    @Override
    public boolean frame7$kept() {
        return this.frame7$kept;
    }

    @Override
    public void frame7$keep() {
        this.frame7$kept = true;
    }
}
