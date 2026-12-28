package net.rasanovum.rockandstone.loaders.neoforge;

import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.registries.RegisterEvent;
import net.rasanovum.rockandstone.RockAndStone;
import net.rasanovum.rockandstone.compat.create.CreateCompat;
import net.rasanovum.rockandstone.loaders.neoforge.worldgen.SurfaceSampleFeature;
import net.rasanovum.rockandstone.util.AdvancementTrigger;
import net.rasanovum.rockandstone.util.DynamicOreRequirements;
import net.rasanovum.rosetta.loaders.Platform;
import net.rasanovum.rosetta.registry.RegistrationContext;
import net.rasanovum.rosetta.util.RegistryCompat;

@Mod(RockAndStone.MOD_ID)
public final class NeoForgeMain {
    public NeoForgeMain(IEventBus modEventBus) {
        RockAndStone.REGISTRAR.register(BuiltInRegistries.FEATURE, "surface_samples", SurfaceSampleFeature::new);
        if (Platform.INSTANCE.isModLoaded("create")) CreateCompat.register(modEventBus);
        RockAndStone.REGISTRAR.register(RegistrationContext.create(modEventBus));
        RockAndStone.initialize();
        if (FMLEnvironment.dist.isClient()) {
            NeoForgeClientSetup.register(modEventBus);
        }

        modEventBus.addListener(NeoForgeMain::register);
        NeoForge.EVENT_BUS.addListener(NeoForgeMain::addReloadListener);
    }

    private static void register(RegisterEvent event) {
        if (event.getRegistryKey().equals(BuiltInRegistries.TRIGGER_TYPES.key())) {
            event.register(BuiltInRegistries.TRIGGER_TYPES.key(),
                    RegistryCompat.getLocation(RockAndStone.MOD_ID, "geological_hotspot"),
                    () -> {
                        AdvancementTrigger trigger = new AdvancementTrigger();
                        RockAndStone.HOTSPOT_TRIGGER = trigger;
                        return trigger;
                    });
        }
    }

    private static void addReloadListener(AddReloadListenerEvent event) {
        event.addListener(DynamicOreRequirements.createReloadListener());
    }
}
