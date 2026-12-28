package q.frame7.mixin;

import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.core.SectionPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.world.level.LightLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import q.frame7.Retained;
import q.frame7.Weather;

@Mixin(ClientChunkCache.class)
public abstract class ClientChunkCacheMixin {
    @Inject(method = "onLightUpdate", at = @At("HEAD"))
    private void frame7$onLight(LightLayer layer, SectionPos pos, CallbackInfo ci) {
        Retained.lightChanged(pos);
    }

    @Inject(method = "replaceWithPacketData", at = @At("HEAD"))
    private void frame7$onChunk(int x, int z, ClientboundLevelChunkPacketData data, CallbackInfoReturnable<?> cir) {
        Weather.chunkChanged(x, z);
    }

    @Inject(method = "replaceBiomes", at = @At("HEAD"))
    private void frame7$onBiomes(int x, int z, FriendlyByteBuf buffer, CallbackInfo ci) {
        Weather.chunkChanged(x, z);
    }
}
