package q.frame7;

import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

public final class Gear {
    private static final int SLOTS = 4;

    private final ItemStack[] worn = new ItemStack[SLOTS];
    private final ItemStack[] copies = new ItemStack[SLOTS];
    private final long[] wornAt = new long[SLOTS];
    private final Held right = new Held();
    private final Held left = new Held();

    public interface Holder {
        Gear frame7$gear();
    }

    public @Nullable ItemStack worn(int slot, ItemStack now) {
        return this.worn[slot] == now && this.wornAt[slot] == RenderCache.tick ? this.copies[slot] : null;
    }

    public void wear(int slot, ItemStack now, ItemStack copy) {
        this.worn[slot] = now;
        this.copies[slot] = copy;
        this.wornAt[slot] = RenderCache.tick;
    }

    public Held held(ItemDisplayContext hand) {
        return hand == ItemDisplayContext.THIRD_PERSON_LEFT_HAND ? this.left : this.right;
    }

    public static final class Held {
        private final ItemStackRenderState state = new ItemStackRenderState();
        private @Nullable ItemStack item;
        private @Nullable ItemStack used;
        private int usedFor;
        private long at;

        public ItemStackRenderState read(ItemStack now, LivingEntity entity, Reader reader) {
            ItemStack nowUsed = entity.getUseItem();
            int nowUsedFor = entity.getUseItemRemainingTicks();
            if (this.item != now || this.used != nowUsed || this.usedFor != nowUsedFor || this.at != RenderCache.tick) {
                reader.read(this.state);
                this.item = now;
                this.used = nowUsed;
                this.usedFor = nowUsedFor;
                this.at = RenderCache.tick;
            }

            return this.state;
        }
    }

    public interface Reader {
        void read(ItemStackRenderState to);
    }
}
