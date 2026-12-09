package com.norwood.wfcore.client.preview;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.client.preview.editor.WfEditorScreen;
import com.norwood.wfcore.common.worldgen.preview.LithostitchedCompat;
import com.norwood.wfcore.common.worldgen.preview.PreviewEngine;
import com.norwood.wfcore.common.worldgen.preview.PreviewSource;
import com.norwood.wfcore.common.worldgen.road.WorldgenPackProvider;
import com.norwood.wfcore.common.worldgen.wfworld.WfConfig;
import com.norwood.wfcore.common.worldgen.wfworld.WfPack;
import com.norwood.wfcore.common.worldgen.wfworld.live.WfBase;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationContext;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterPresetEditorsEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.stream.Stream;

/**
 * Create World: {@link #WARFACTORY} preselected once per screen; its Customize and the "Preview" button open the wfworld
 * editor over the selected datapacks. Apply writes the pack to the screen's temp datapack dir (copied into the world
 * on create) as {@code file/wfworld}, replacing {@code wf_worldgen}.
 */
@EventBusSubscriber(modid = WFCore.MOD_ID, value = Dist.CLIENT)
public final class CreateWorldPreview {

    public static final ResourceKey<WorldPreset> WARFACTORY = ResourceKey.create(Registries.WORLD_PRESET,
            ResourceLocation.fromNamespaceAndPath(WFCore.MOD_ID, "warfactory"));
    private static final Set<CreateWorldScreen> DEFAULTED = Collections.newSetFromMap(new WeakHashMap<>());

    private CreateWorldPreview() {}

    @EventBusSubscriber(modid = WFCore.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Editors {
        @SubscribeEvent
        public static void onPresetEditors(RegisterPresetEditorsEvent event) {
            event.register(WARFACTORY, (screen, ctx) -> editor(screen));
        }
    }

    @SubscribeEvent
    public static void onInit(ScreenEvent.Init.Post event) {
        if (event.getScreen() instanceof CreateWorldScreen screen) {
            if (DEFAULTED.add(screen)) {
                var ui = screen.getUiState();
                ui.getSettings().worldgenLoadContext().registryOrThrow(Registries.WORLD_PRESET).getHolder(WARFACTORY)
                        .ifPresent(p -> ui.setWorldType(new WorldCreationUiState.WorldTypeEntry(p)));
            }
            event.addListener(Button.builder(Component.translatable("screen.wfcore.worldgen_preview.button"),
                    b -> Minecraft.getInstance().setScreen(editor(screen))).bounds(8, screen.height - 26, 80, 20)
                    .build());
        }
    }

    /** Editor, or the plain viewer when the selection cannot host one (no lithosphere, non-noise overworld). */
    static Screen editor(CreateWorldScreen screen) {
        WorldCreationContext ctx = screen.getUiState().getSettings();
        WfBase base;
        try {
            base = base(screen, ctx);
        } catch (RuntimeException e) {
            WFCore.LOGGER.warn("wfworld editor unavailable, opening viewer", e);
            return viewer(screen);
        }
        WfConfig initial = base.initial;
        long seed = ctx.options().seed();
        String typed = screen.getUiState().getSeed();
        if (!typed.isBlank()) {
            initial.worldSeed = seed;
        }
        return new WfEditorScreen(screen, base, (cfg, pack) -> apply(screen, cfg, pack));
    }

    private static WfBase base(CreateWorldScreen screen, WorldCreationContext ctx) {
        PackRepository repo = screen.getDataPackSelectionSettings(ctx.dataConfiguration()).getSecond();
        LevelStem stem = ctx.selectedDimensions().dimensions().get(LevelStem.OVERWORLD);
        if (stem == null) {
            throw new IllegalStateException("no overworld stem");
        }
        return new WfBase("new world", ctx.worldgenLoadContext(), repo.openAllSelected(), true, stem, null);
    }

    private static void apply(CreateWorldScreen screen, WfConfig cfg, WfPack pack) {
        Path dir = screen.getTempDataPackDir().resolve(WfBase.PACK_DIR);
        try {
            if (Files.exists(dir)) {
                try (Stream<Path> s = Files.walk(dir)) {
                    for (Path p : s.sorted(Comparator.reverseOrder()).toList()) {
                        Files.delete(p);
                    }
                }
            }
            for (Map.Entry<String, byte[]> e : pack.files.entrySet()) {
                Path f = dir.resolve(e.getKey());
                Files.createDirectories(f.getParent());
                Files.write(f, e.getValue());
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        var ui = screen.getUiState();
        ui.setSeed(Long.toString(cfg.worldSeed));
        PackRepository repo = screen.getDataPackSelectionSettings(ui.getSettings().dataConfiguration()).getSecond();
        repo.reload();
        List<String> ids = new ArrayList<>(repo.getSelectedIds());
        String mine = "file/" + WfBase.PACK_DIR;
        ids.remove(WorldgenPackProvider.PACK_ID);
        ids.remove(mine);
        ids.add(mine);
        repo.setSelected(ids);
        screen.tryApplyNewDataPacks(repo, false, c -> Minecraft.getInstance().setScreen(screen));
    }

    private static Screen viewer(CreateWorldScreen screen) {
        var ui = screen.getUiState();
        WorldCreationContext ctx = ui.getSettings();
        long seed = ctx.options().seed();
        var backend = new LocalBackend(() -> engine(ctx, seed, LevelStem.OVERWORLD), true);
        return new WorldPreviewScreen(screen, backend, ctx.worldgenLoadContext(), new WorldPreviewScreen.SeedHooks(
                ui.getSeed().isBlank() ? Long.toString(seed) : ui.getSeed(), text -> {
                    ui.setSeed(text);
                    Minecraft.getInstance().setScreen(viewer(screen));
                }), null, false);
    }

    /**
     * Lithostitched wraps + biome injectors applied the way server start would; registry fields captured while wrapped,
     * then undone (shared registries: the creating server reapplies them).
     */
    static PreviewEngine engine(WorldCreationContext ctx, long seed, ResourceKey<LevelStem> stemKey) {
        var registries = ctx.worldgenLoadContext();
        LevelStem stem = ctx.selectedDimensions().dimensions().get(stemKey);
        if (stem == null || !(stem.generator() instanceof NoiseBasedChunkGenerator generator)) {
            throw new IllegalStateException(stemKey.location() + " is not noise-generated ("
                    + (stem == null ? "absent" : stem.generator().getClass().getSimpleName())
                    + "): pick a noise world type, e.g. Warfactory");
        }
        ResourceKey<Level> dimension = Registries.levelStemToLevel(stemKey);
        NoiseGeneratorSettings settings = generator.generatorSettings().value();
        LithostitchedCompat compat = new LithostitchedCompat();
        try {
            var biomes = generator.getBiomeSource();
            if (LithostitchedCompat.present()) {
                compat.wrapFunctions(registries);
                settings = compat.wrapRouter(registries, dimension, settings);
            }
            RandomState randomState = RandomState.create(settings, registries.lookupOrThrow(Registries.NOISE), seed);
            if (LithostitchedCompat.present()) {
                biomes = LithostitchedCompat.injectBiomes(registries, stemKey, settings, randomState, seed, biomes);
            }
            DimensionType type = stem.type().value();
            PreviewEngine engine = new PreviewEngine(new PreviewSource("new world, seed " + seed, seed, settings,
                    randomState, biomes, settings.noiseSettings().clampToHeightAccessor(LevelHeightAccessor.create(
                            type.minY(), type.height())), settings.seaLevel(), registries, dimension, null));
            engine.captureRegistryFields();
            return engine;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("lithostitched emulation: " + e, e);
        } finally {
            compat.restore();
        }
    }
}
