package net.rasanovum.rockandstone.loaders.neoforge;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.rasanovum.rockandstone.RockAndStone;
import net.rasanovum.rockandstone.client.*;
import net.rasanovum.rockandstone.compat.create.CreateCompatClient;
import net.rasanovum.rosetta.loaders.Platform;

final class NeoForgeClientSetup {
    static void register(IEventBus bus) {
        ChunkBorderOverlayRenderer.initialize();
        bus.addListener((RegisterColorHandlersEvent.Item e) -> e.register(CoreSampleClient::getColor, RockAndStone.CORE_SAMPLE.get()));
        bus.addListener((FMLClientSetupEvent e) -> e.enqueueWork(CoreSampleClient::registerItemProperty));
        if (Platform.INSTANCE.isModLoaded("create")) CreateCompatClient.register(bus);
    }
}
