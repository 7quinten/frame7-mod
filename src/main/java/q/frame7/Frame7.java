package q.frame7;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;

public final class Frame7 implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        Options.load();
        KeyMapping toggle = KeyMappingHelper.registerKeyMapping(
            new KeyMapping("key.frame7.toggle", InputConstants.KEY_F9, KeyMapping.Category.MISC)
        );
        ClientTickEvents.START_CLIENT_TICK.register(client -> {
            RenderCache.tick++;
            SavedText.namesChanged();
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            StaticBlocks.endTick(client.level);
            EmptyDisplays.report(client);
            while (toggle.consumeClick()) {
                int fps = client.getFps();
                RenderCache.enabled = !RenderCache.enabled;
                client.levelExtractor.allChanged();
                if (client.player != null) {
                    client.player.sendOverlayMessage(Component.translatable(RenderCache.enabled ? "frame7.on" : "frame7.off", fps));
                }
            }
        });
    }

    public static boolean shaderPack() {
        try {
            return Compat.shaderPackInUse();
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }
}
