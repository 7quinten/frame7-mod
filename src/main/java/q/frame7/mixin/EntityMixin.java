package q.frame7.mixin;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import q.frame7.NameHolder;
import q.frame7.Retainable;
import q.frame7.Seen;

@Mixin(Entity.class)
public abstract class EntityMixin implements Retainable, NameHolder, Seen {
    @Unique
    private byte frame7$state;
    @Unique
    private long frame7$restUntil;
    @Unique
    private byte frame7$restless;
    @Unique
    private @Nullable Component frame7$name;
    @Unique
    private @Nullable Component frame7$score;
    @Unique
    private long frame7$nameVersion;
    @Unique
    private long frame7$scoreVersion;
    @Unique
    private long frame7$seen;

    @Override
    public long frame7$seen() {
        return this.frame7$seen;
    }

    @Override
    public void frame7$seen(long seen) {
        this.frame7$seen = seen;
    }

    @Override
    public byte frame7$state() {
        return this.frame7$state;
    }

    @Override
    public void frame7$state(byte state) {
        this.frame7$state = state;
    }

    @Override
    public long frame7$restUntil() {
        return this.frame7$restUntil;
    }

    @Override
    public void frame7$restUntil(long tick) {
        this.frame7$restUntil = tick;
    }

    @Override
    public byte frame7$restless() {
        return this.frame7$restless;
    }

    @Override
    public void frame7$restless(byte times) {
        this.frame7$restless = times;
    }

    @Override
    public @Nullable Component frame7$name() {
        return this.frame7$name;
    }

    @Override
    public long frame7$nameVersion() {
        return this.frame7$nameVersion;
    }

    @Override
    public void frame7$name(@Nullable Component name, long version) {
        this.frame7$name = name;
        this.frame7$nameVersion = version;
    }

    @Override
    public @Nullable Component frame7$score() {
        return this.frame7$score;
    }

    @Override
    public long frame7$scoreVersion() {
        return this.frame7$scoreVersion;
    }

    @Override
    public void frame7$score(@Nullable Component score, long version) {
        this.frame7$score = score;
        this.frame7$scoreVersion = version;
    }
}
