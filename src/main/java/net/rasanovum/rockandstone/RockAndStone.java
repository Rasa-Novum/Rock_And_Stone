package net.rasanovum.rockandstone;

import com.mojang.brigadier.CommandDispatcher;
import eu.midnightdust.lib.config.MidnightConfig;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.placement.PlacementModifierType;
import net.rasanovum.rockandstone.item.CoreItems;
import net.rasanovum.rockandstone.util.AdvancementTrigger;
import net.rasanovum.rockandstone.util.DynamicOreRequirements;
import net.rasanovum.rockandstone.util.OreScanner;
import net.rasanovum.rockandstone.worldgen.NoiseFilterPlacementModifier;
import net.rasanovum.rosetta.event.ServerHooks;
import net.rasanovum.rosetta.registry.ModRegistrar;
import net.rasanovum.rosetta.registry.RegistryHandle;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class RockAndStone {
    public static final String MOD_ID = "rockandstone";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static final ModRegistrar REGISTRAR = new ModRegistrar(MOD_ID);
    public static final RegistryHandle<PlacementModifierType<NoiseFilterPlacementModifier>> NOISE_FILTER_TYPE =
            REGISTRAR.register(
                    BuiltInRegistries.PLACEMENT_MODIFIER_TYPE,
                    "noise_filter",
                    NoiseFilterPlacementModifier::createType
            );
    public static final RegistryHandle<CoreItems.Drill> CORE_DRILL =
            REGISTRAR.item("core_drill", CoreItems.Drill::new, new Item.Properties().stacksTo(1));
    public static final RegistryHandle<CoreItems.Sample> CORE_SAMPLE =
            REGISTRAR.item("core_sample", CoreItems.Sample::new, new Item.Properties().stacksTo(16));

    static {
        REGISTRAR.creativeTab(CreativeModeTabs.TOOLS_AND_UTILITIES).add(CORE_DRILL);
    }

    public static AdvancementTrigger HOTSPOT_TRIGGER;

    private RockAndStone() {
    }

    public static void initialize() {
        MidnightConfig.init(MOD_ID, RockAndStoneConfig.class);
        ServerHooks.register(new ServerHooks.Callbacks() {
            @Override
            public void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher) {
                OreScanner.register(dispatcher);
            }

            @Override
            public void onServerLevelTick(ServerLevel level) {
                onLevelTick(level);
            }
        });
        LOGGER.info("Ore replacement via datapack is {}.",
                RockAndStoneConfig.doOreReplacement ? "enabled" : "disabled");
        LOGGER.info("We're rich!");
    }

    public static void registerAdvancementTrigger() {
        HOTSPOT_TRIGGER = AdvancementTrigger.register();
    }

    private static void onLevelTick(ServerLevel world) {
        if (world.getGameTime() % 20 != 0 || world.players().isEmpty()) {
            return;
        }

        NoiseRouter noiseRouter = world.getChunkSource().randomState().router();

        for (ServerPlayer player : world.players()) {
            BlockPos pos = player.blockPosition();
            DensityFunction.SinglePointContext contextPoint =
                    new DensityFunction.SinglePointContext(pos.getX(), pos.getY(), pos.getZ());

            double currentTemp = noiseRouter.temperature().compute(contextPoint);
            double currentHumidity = noiseRouter.vegetation().compute(contextPoint);
            double currentContinentalness = noiseRouter.continents().compute(contextPoint);
            double currentErosion = noiseRouter.erosion().compute(contextPoint);
            double weirdness = noiseRouter.ridges().compute(contextPoint);
            double currentPv = 1.0 - Math.abs(3.0 * Math.abs(weirdness) - 2.0);

            DynamicOreRequirements.activeFilters().forEach((oreName, bounds) -> {
                boolean match = currentTemp >= bounds.minTemp() && currentTemp <= bounds.maxTemp() &&
                        currentHumidity >= bounds.minHum() && currentHumidity <= bounds.maxHum() &&
                        currentErosion >= bounds.minEro() && currentErosion <= bounds.maxEro() &&
                        currentPv >= bounds.minRid() && currentPv <= bounds.maxRid() &&
                        currentContinentalness >= bounds.minCon() && currentContinentalness <= bounds.maxCon();

                if (RockAndStoneConfig.doRockAndStoneDebug) {
                    if (match) {
                        LOGGER.info("Conditions met for {}", oreName);
                    } else {
                        LOGGER.info(
                                "No conditions met for {}. Temp: {} [{}/{}] | Ero: {} [{}/{}] | PV: {} [{}/{}]",
                                oreName,
                                currentTemp, bounds.minTemp(), bounds.maxTemp(),
                                currentErosion, bounds.minEro(), bounds.maxEro(),
                                currentPv, bounds.minRid(), bounds.maxRid()
                        );
                    }
                }

                if (match && HOTSPOT_TRIGGER != null) {
                    HOTSPOT_TRIGGER.trigger(player, oreName);
                }
            });
        }
    }
}
