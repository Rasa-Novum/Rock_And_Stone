package net.rasanovum.rockandstone.loaders.fabric;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;
import net.rasanovum.rockandstone.RockAndStone;
import net.rasanovum.rockandstone.client.*;

public final class FabricClient implements ClientModInitializer {
    @Override public void onInitializeClient() {
        ChunkBorderOverlayRenderer.initialize();
        ColorProviderRegistry.ITEM.register(CoreSampleClient::getColor, RockAndStone.CORE_SAMPLE.get());
        CoreSampleClient.registerItemProperty();
    }
}
