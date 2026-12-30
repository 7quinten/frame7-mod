package q.frame7;

import java.util.List;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import org.objectweb.asm.tree.ClassNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.service.MixinService;

public final class MixinPlugin implements IMixinConfigPlugin {
    private static final Logger LOGGER = LoggerFactory.getLogger("Frame7");
    private static final Set<String> FRAMES_AHEAD = Set.of("q.frame7.mixin.FramesAheadMixin", "q.frame7.mixin.VulkanFramesAheadMixin");
    private static final Set<String> VULKAN = Set.of("q.frame7.mixin.VulkanFramesAheadMixin", "q.frame7.mixin.VulkanFenceMixin", "q.frame7.mixin.VulkanSurfaceMixin");
    private static final List<String> OWN_VULKAN = List.of("iris", "polydium");
    private static final String LUNAR_PACKAGE = "com.moonsworth.";
    private static final List<String> LUNAR_FILES = List.of(
        "mixins.lunar_lib-render_modern.json",
        "com/moonsworth/lunar/ichor",
        "com/moonsworth/lunar/ichor/",
        "com/moonsworth/lunar/genesis/Genesis.class"
    );

    private boolean lunar;
    private boolean ownVulkan;

    @Override
    public void onLoad(String mixinPackage) {
        for (String mod : OWN_VULKAN) {
            this.ownVulkan |= FabricLoader.getInstance().isModLoaded(mod);
        }
        String sign = lunarSign();
        this.lunar = sign != null;
        if (this.lunar) {
            LOGGER.info("Frame7: running on Lunar Client ({}), so the processor stays one frame ahead of the graphics card, as in vanilla", sign);
        }
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        return !(this.lunar && FRAMES_AHEAD.contains(mixinClassName)) && !(this.ownVulkan && VULKAN.contains(mixinClassName));
    }

    static String lunarSign() {
        for (String property : System.getProperties().stringPropertyNames()) {
            if (property.startsWith("lunar.") || property.startsWith("ichor.") || property.startsWith(LUNAR_PACKAGE)) {
                return "system property " + property;
            }
        }
        if (System.getProperty("sun.java.command", "").contains(LUNAR_PACKAGE)) {
            return "start command";
        }
        if (System.getProperty("java.class.path", "").contains(".lunarclient")) {
            return "class path";
        }

        for (StackTraceElement caller : Thread.currentThread().getStackTrace()) {
            if (caller.getClassName().startsWith(LUNAR_PACKAGE)) {
                return "started by " + caller.getClassName();
            }
        }

        ClassLoader[] loaders = {MixinPlugin.class.getClassLoader(), Thread.currentThread().getContextClassLoader(), ClassLoader.getSystemClassLoader()};
        for (ClassLoader loader : loaders) {
            for (String file : LUNAR_FILES) {
                if (loader != null && loader.getResource(file) != null) {
                    return "file " + file;
                }
            }
        }

        try {
            String service = MixinService.getService().getClass().getName();
            if (service.startsWith(LUNAR_PACKAGE)) {
                return "mixin service " + service;
            }
            for (ModContainer mod : FabricLoader.getInstance().getAllMods()) {
                if (mod.getMetadata().getId().startsWith("lunar")) {
                    return "mod " + mod.getMetadata().getId();
                }
            }
        } catch (RuntimeException | LinkageError e) {
            LOGGER.warn("Frame7: could not look at the list of mods to see if this is Lunar Client", e);
        }
        return null;
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }
}
