package q.frame7;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.caffeinemc.mods.sodium.api.config.ConfigEntryPoint;
import net.caffeinemc.mods.sodium.api.config.StorageEventHandler;
import net.caffeinemc.mods.sodium.api.config.option.OptionFlag;
import net.caffeinemc.mods.sodium.api.config.option.OptionImpact;
import net.caffeinemc.mods.sodium.api.config.structure.BooleanOptionBuilder;
import net.caffeinemc.mods.sodium.api.config.structure.ConfigBuilder;
import net.caffeinemc.mods.sodium.api.config.structure.OptionGroupBuilder;
import net.caffeinemc.mods.sodium.api.config.structure.OptionPageBuilder;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;

public final class Options implements ConfigEntryPoint {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("frame7.json");
    private static final StorageEventHandler STORAGE = Options::save;

    private record Part(String group, String id, OptionImpact impact, boolean rebuild, BooleanSupplier get, Consumer<Boolean> set) {
        boolean standard() {
            return !this.id.equals("fewer_switches");
        }
    }

    private static final String[] GROUPS = {"terrain", "objects", "effects", "screen", "processor"};
    private static final List<Part> PARTS = List.of(
        new Part("terrain", "hidden_terrain", OptionImpact.HIGH, true, () -> HiddenTerrain.enabled, on -> HiddenTerrain.enabled = on),
        new Part("terrain", "steady_lists", OptionImpact.MEDIUM, true, () -> SteadyLists.enabled, on -> SteadyLists.enabled = on),
        new Part("terrain", "merged_faces", OptionImpact.MEDIUM, true, () -> MergedFaces.active, on -> MergedFaces.active = on),
        new Part("objects", "instances", OptionImpact.HIGH, false, () -> Instanced.enabled, on -> Instanced.enabled = on),
        new Part("objects", "keyframes", OptionImpact.HIGH, false, () -> Keyframes.active, on -> Keyframes.active = on),
        new Part("objects", "saved_blocks", OptionImpact.HIGH, true, () -> StaticBlocks.enabled, on -> {
            StaticBlocks.enabled = on;
            Retained.enabled = on;
            RenderCache.blockStates = on;
        }),
        new Part("objects", "name_tags", OptionImpact.LOW, false, () -> SavedText.enabled, on -> SavedText.enabled = on),
        new Part("objects", "own_hands", OptionImpact.LOW, false, () -> OwnPlayer.enabled, on -> {
            OwnPlayer.enabled = on;
            Instanced.hands = on;
        }),
        new Part("effects", "particles", OptionImpact.MEDIUM, false, () -> ParticleQuads.enabled, on -> {
            ParticleQuads.enabled = on;
            ParticleCollisions.enabled = on;
        }),
        new Part("effects", "weather", OptionImpact.LOW, false, () -> Weather.enabled, on -> Weather.enabled = on),
        new Part("effects", "beacon_beams", OptionImpact.LOW, false, () -> BeaconBeams.enabled, on -> BeaconBeams.enabled = on),
        new Part("screen", "hud_picture", OptionImpact.MEDIUM, false, () -> HudPicture.enabled, on -> HudPicture.enabled = on),
        new Part("screen", "tab_picture", OptionImpact.LOW, false, () -> TabPicture.enabled, on -> TabPicture.enabled = on),
        new Part("screen", "fewer_switches", OptionImpact.HIGH, false, () -> FewerSwitches.enabled, on -> FewerSwitches.enabled = on),
        new Part("processor", "frames_ahead", OptionImpact.MEDIUM, false, () -> FramesAhead.allowed, on -> FramesAhead.allowed = on),
        new Part("processor", "own_core", OptionImpact.MEDIUM, false, () -> OwnCore.enabled, on -> OwnCore.enabled = on),
        new Part("processor", "leaving_chunks", OptionImpact.LOW, false, () -> LeavingChunks.enabled, on -> LeavingChunks.enabled = on)
    );

    @Override
    public void registerConfigLate(ConfigBuilder builder) {
        String version = FabricLoader.getInstance().getModContainer("frame7").map(mod -> mod.getMetadata().getVersion().getFriendlyString()).orElse("?");
        OptionPageBuilder page = builder.createOptionPage().setName(Component.translatable("frame7.options.page"));
        page.addOptionGroup(builder.createOptionGroup()
            .setName(Component.translatable("frame7.options.group.frame7"))
            .addOption(builder.createBooleanOption(id("frame7"))
                .setName(Component.translatable("frame7.options.frame7"))
                .setTooltip(Component.translatable("frame7.options.frame7.tooltip"))
                .setImpact(OptionImpact.HIGH)
                .setFlags(OptionFlag.REQUIRES_RENDERER_RELOAD)
                .setDefaultValue(true)
                .setStorageHandler(STORAGE)
                .setBinding(on -> RenderCache.enabled = on, () -> RenderCache.enabled)));

        for (String group : GROUPS) {
            OptionGroupBuilder options = builder.createOptionGroup().setName(Component.translatable("frame7.options.group." + group));
            for (Part part : PARTS) {
                if (!part.group().equals(group)) {
                    continue;
                }

                BooleanOptionBuilder option = builder.createBooleanOption(id(part.id()))
                    .setName(Component.translatable("frame7.options." + part.id()))
                    .setTooltip(Component.translatable("frame7.options." + part.id() + ".tooltip"))
                    .setImpact(part.impact())
                    .setDefaultValue(part.standard())
                    .setStorageHandler(STORAGE)
                    .setBinding(part.set(), () -> part.get().getAsBoolean());
                if (part.rebuild()) {
                    option.setFlags(OptionFlag.REQUIRES_RENDERER_RELOAD);
                }

                String needs = switch (part.id()) {
                    case "steady_lists" -> "hidden_terrain";
                    case "keyframes" -> "instances";
                    default -> null;
                };
                if (needs != null) {
                    option.setEnabledProvider(state -> state.readBooleanOption(id(needs)), id(needs));
                }

                options.addOption(option);
            }

            page.addOptionGroup(options);
        }

        builder.registerModOptions("frame7", "Frame7", version).addPage(page);
    }

    public static void load() {
        if (!Files.exists(FILE)) {
            return;
        }

        try {
            JsonObject saved = JsonParser.parseString(Files.readString(FILE)).getAsJsonObject();
            for (Part part : PARTS) {
                if (saved.has(part.id())) {
                    part.set().accept(saved.get(part.id()).getAsBoolean());
                }
            }
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("Frame7: config/frame7.json can't be read, so the parts not read yet stay as they start", e);
        }
    }

    private static void save() {
        JsonObject saved = new JsonObject();
        for (Part part : PARTS) {
            saved.addProperty(part.id(), part.get().getAsBoolean());
        }

        try {
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, new GsonBuilder().setPrettyPrinting().create().toJson(saved));
        } catch (IOException e) {
            LOGGER.warn("Frame7: config/frame7.json can't be written", e);
        }
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("frame7", path);
    }
}
