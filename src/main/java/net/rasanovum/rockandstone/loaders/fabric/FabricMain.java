package net.rasanovum.rockandstone.loaders.fabric;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.biome.v1.ModificationPhase;
import net.fabricmc.fabric.api.resource.IdentifiableResourceReloadListener;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.PreparableReloadListener.PreparationBarrier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.rasanovum.rockandstone.RockAndStone;
import net.rasanovum.rockandstone.RockAndStoneConfig;
import net.rasanovum.rockandstone.util.DynamicOreRequirements;
import net.rasanovum.rosetta.loaders.Platform;
import net.rasanovum.rosetta.registry.RegistrationContext;
import net.rasanovum.rosetta.util.RegistryCompat;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

public final class FabricMain implements ModInitializer {
    @Override
    public void onInitialize() {
        //? if <1.21 {
        /*if (Platform.INSTANCE.isModLoaded("create")) net.rasanovum.rockandstone.compat.create.CreateCompat.registerBeforeFlush();
        *///?}
        RockAndStone.REGISTRAR.register(RegistrationContext.create());
        //? if <1.21 {
        /*if (Platform.INSTANCE.isModLoaded("create")) net.rasanovum.rockandstone.compat.create.CreateCompat.registerAfterFlush();
        *///?}
        RockAndStone.initialize();
        RockAndStone.registerAdvancementTrigger();
        registerDataPackListener();

        BiomeModifications.create(RegistryCompat.getLocation(RockAndStone.MOD_ID, "dynamic_ore_removal"))
                .add(ModificationPhase.POST_PROCESSING,
                        BiomeSelectors.foundInOverworld(),
                        context -> {
                            if (!RockAndStoneConfig.doOreReplacement) {
                                return;
                            }

                            for (String customOrePath : DynamicOreRequirements.activeFilters().keySet()) {
                                ResourceLocation targetLocation = DynamicOreRequirements.targetFeatureId(customOrePath)
                                        .orElseThrow();
                                ResourceKey<PlacedFeature> targetKey =
                                        ResourceKey.create(Registries.PLACED_FEATURE, targetLocation);

                                try {
                                    boolean removed = context.getGenerationSettings().removeFeature(
                                            GenerationStep.Decoration.UNDERGROUND_ORES,
                                            targetKey
                                    );
                                    if (removed) {
                                        RockAndStone.LOGGER.debug("Removed {} and replaced with {}",
                                                targetLocation, customOrePath);
                                    }
                                } catch (IllegalArgumentException exception) {
                                    if (RockAndStoneConfig.doRockAndStoneDebug) {
                                        RockAndStone.LOGGER.debug(
                                                "No registered target {}; retaining existing generation and adding {}",
                                                targetLocation,
                                                customOrePath
                                        );
                                    }
                                }
                            }
                        }
                );

        BiomeModifications.create(RegistryCompat.getLocation(RockAndStone.MOD_ID, "dynamic_ore_injector"))
                .add(ModificationPhase.ADDITIONS,
                        BiomeSelectors.foundInOverworld(),
                        context -> {
                            if (!RockAndStoneConfig.doOreReplacement) {
                                return;
                            }

                            for (String customOrePath : DynamicOreRequirements.activeFilters().keySet()) {
                                ResourceLocation customLocation =
                                        RegistryCompat.getLocation(RockAndStone.MOD_ID, customOrePath);
                                ResourceKey<PlacedFeature> customKey =
                                        ResourceKey.create(Registries.PLACED_FEATURE, customLocation);

                                context.getGenerationSettings().addFeature(
                                        GenerationStep.Decoration.UNDERGROUND_ORES,
                                        customKey
                                );
                            }
                        }
                );
    }

    private static void registerDataPackListener() {
        ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(new IdentifiableResourceReloadListener() {
            private final PreparableReloadListener delegate = DynamicOreRequirements.createReloadListener();

            @Override
            public ResourceLocation getFabricId() {
                return RegistryCompat.getLocation(RockAndStone.MOD_ID, "dynamic_ore_requirements");
            }

            @Override
            public CompletableFuture<Void> reload(
                    PreparationBarrier preparationBarrier,
                    ResourceManager resourceManager,
                    ProfilerFiller preparationsProfiler,
                    ProfilerFiller reloadProfiler,
                    Executor backgroundExecutor,
                    Executor gameExecutor
            ) {
                return delegate.reload(preparationBarrier, resourceManager, preparationsProfiler,
                        reloadProfiler, backgroundExecutor, gameExecutor);
            }
        });
    }
}
