package q.frame7.mixin;

import java.util.Objects;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import q.frame7.TabPicture;

@Mixin(PlayerTabOverlay.class)
public abstract class PlayerTabOverlayMixin {
    @Shadow
    private boolean visible;
    @Shadow
    @Nullable
    private Component header;
    @Shadow
    @Nullable
    private Component footer;

    @Inject(method = "setVisible", at = @At("HEAD"))
    private void frame7$toggled(boolean visible, CallbackInfo ci) {
        if (this.visible != visible) {
            TabPicture.toggled();
        }
    }

    @Inject(method = "setHeader", at = @At("HEAD"))
    private void frame7$headerChanged(@Nullable Component header, CallbackInfo ci) {
        if (!Objects.equals(this.header, header)) {
            TabPicture.changed();
        }
    }

    @Inject(method = "setFooter", at = @At("HEAD"))
    private void frame7$footerChanged(@Nullable Component footer, CallbackInfo ci) {
        if (!Objects.equals(this.footer, footer)) {
            TabPicture.changed();
        }
    }
}
