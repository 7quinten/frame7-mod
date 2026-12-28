package q.frame7;

import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

public interface NameHolder {
    @Nullable
    Component frame7$name();

    long frame7$nameVersion();

    void frame7$name(@Nullable Component name, long version);

    @Nullable
    Component frame7$score();

    long frame7$scoreVersion();

    void frame7$score(@Nullable Component score, long version);
}
