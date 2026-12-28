package net.rasanovum.rockandstone.loaders.fabric;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;
import net.rasanovum.rockandstone.RockAndStone;
import net.rasanovum.rockandstone.client.*;
import net.rasanovum.rosetta.loaders.Platform;

public final class FabricClient implements ClientModInitializer {
    @Override public void onInitializeClient() {
        ChunkBorderOverlayRenderer.initialize();
        ColorProviderRegistry.ITEM.register(CoreSampleClient::getColor, RockAndStone.CORE_SAMPLE.get());
        CoreSampleClient.registerItemProperty();
        //? if <1.21 {
        /*if (Platform.INSTANCE.isModLoaded("create")) net.rasanovum.rockandstone.compat.create.CreateCompatClient.init();
        *///?}
    }
}
