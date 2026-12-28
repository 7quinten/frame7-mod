package q.frame7;

import net.minecraft.client.renderer.culling.Frustum;

public interface Seen {
    long frame7$seen();

    void frame7$seen(long seen);

    final class Frame {
        public static long number;
        public static Frustum frustum;

        private Frame() {
        }
    }
}
