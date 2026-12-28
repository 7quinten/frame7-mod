package q.frame7;

import com.mojang.logging.LogUtils;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import org.slf4j.Logger;

public final class EmptyDisplays {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int MANY = 50;
    private static final int MAX_REPORTS = 10;
    private static int reported;
    private static int reports;

    private EmptyDisplays() {
    }

    public static boolean contains(Minecraft client, Entity entity) {
        return entity instanceof Display display
            && RenderCache.enabled
            && isEmpty(display)
            && !entity.displayFireAnimation()
            && !client.shouldEntityAppearGlowing(entity);
    }

    private static boolean isEmpty(Display display) {
        Display.RenderState state = display.renderState();
        if (state == null) {
            return true;
        }

        boolean empty = switch (display) {
            case Display.BlockDisplay block -> block.blockRenderState() == null || block.blockRenderState().blockState().isAir();
            case Display.ItemDisplay item -> item.itemRenderState() == null || item.itemRenderState().itemStack().isEmpty();
            default -> false;
        };
        return empty && state.shadowRadius().get(0.0F) <= 0.0F && state.shadowRadius().get(1.0F) <= 0.0F;
    }

    public static void report(Minecraft client) {
        if (client.level == null || RenderCache.tick % 100L != 0L || reports >= MAX_REPORTS) {
            return;
        }

        int displays = 0;
        int empty = 0;
        int neverRead = 0;
        int withBlock = 0;
        int waiting = 0;
        Object2IntMap<String> places = new Object2IntOpenHashMap<>();
        Display example = null;
        for (Entity entity : client.level.entitiesForRendering()) {
            if (entity instanceof Display display) {
                displays++;
                if (contains(client, display)) {
                    empty++;
                    neverRead += display.renderState() == null ? 1 : 0;
                    waiting += display.updateRenderState ? 1 : 0;
                    if (display instanceof Display.BlockDisplay block && !block.getBlockState().isAir()) {
                        withBlock++;
                        example = display;
                    } else if (example == null) {
                        example = display;
                    }

                    places.mergeInt(BlockPos.containing(display.position()).toShortString(), 1, Integer::sum);
                }
            }
        }

        if (empty < MANY || java.lang.Math.abs(empty - reported) <= reported / 4) {
            return;
        }

        reported = empty;
        reports++;
        String place = places.object2IntEntrySet().stream().max(java.util.Comparator.comparingInt(Object2IntMap.Entry::getIntValue))
            .map(entry -> entry.getIntValue() + " at " + entry.getKey()).orElse("");
        Entity vehicle = example.getVehicle();
        LOGGER.info(
            "Frame7: {} of {} displays show nothing and are skipped ({} never got a render state, {} wait for a tick, {} do have a block). Most: {}."
                + " Example: {}, {} ticks old, block {}, offset {}, on {}",
            empty, displays, neverRead, waiting, withBlock, place, example.getType().toShortString(), example.tickCount,
            example instanceof Display.BlockDisplay block ? block.getBlockState() : "-", example.getEntityData().get(Display.DATA_TRANSLATION_ID),
            vehicle == null ? "nothing" : vehicle.getType().toShortString() + " " + vehicle.tickCount + " ticks old"
        );
    }
}
