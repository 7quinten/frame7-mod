package q.frame7;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.logging.LogUtils;
import com.mojang.renderpearl.api.device.GpuDevice;
import org.slf4j.Logger;

public final class Backend {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static volatile int openGl = -1;

    private Backend() {
    }

    public static boolean openGl() {
        int known = openGl;
        if (known >= 0) {
            return known == 1;
        }

        GpuDevice device = RenderSystem.tryGetDevice();
        if (device == null) {
            return false;
        }

        String name = device.getDeviceInfo().backendName();
        known = "OpenGL".equals(name) ? 1 : 0;
        openGl = known;
        if (known == 0) {
            LOGGER.info("Frame7: the game runs on {}, so the parts that talk to OpenGL directly are off: leaving out hidden terrain, merged faces, "
                + "two frames ahead and skipping repeated driver calls. Everything else works as usual.", name);
        }

        return known == 1;
    }
}
