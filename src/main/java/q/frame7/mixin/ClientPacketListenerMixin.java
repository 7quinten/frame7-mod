package q.frame7.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundForgetLevelChunkPacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundSetChunkCacheCenterPacket;
import net.minecraft.network.protocol.game.ClientboundSetChunkCacheRadiusPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import q.frame7.LeavingChunks;

@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {
    @WrapMethod(method = "handleForgetLevelChunk")
    private void frame7$later(ClientboundForgetLevelChunkPacket packet, Operation<Void> original) {
        if (!Minecraft.getInstance().isSameThread() || !LeavingChunks.later(packet.pos(), () -> original.call(packet))) {
            original.call(packet);
        }
    }

    @Inject(method = "handleLevelChunkWithLight", at = @At("HEAD"))
    private void frame7$arriving(ClientboundLevelChunkWithLightPacket packet, CallbackInfo ci) {
        if (Minecraft.getInstance().isSameThread()) {
            LeavingChunks.arriving(packet.x(), packet.z());
        }
    }

    @Inject(method = "handleSetChunkCacheCenter", at = @At("HEAD"))
    private void frame7$newMiddle(ClientboundSetChunkCacheCenterPacket packet, CallbackInfo ci) {
        if (Minecraft.getInstance().isSameThread()) {
            LeavingChunks.all();
        }
    }

    @Inject(method = "handleSetChunkCacheRadius", at = @At("HEAD"))
    private void frame7$newSize(ClientboundSetChunkCacheRadiusPacket packet, CallbackInfo ci) {
        if (Minecraft.getInstance().isSameThread()) {
            LeavingChunks.all();
        }
    }
}
