package net.rasanovum.rockandstone.compat.create;

import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import net.rasanovum.rockandstone.RockAndStone;
import net.rasanovum.rockandstone.client.ChunkBorderOverlayRenderer;
import net.rasanovum.rosetta.util.RegistryCompat;
//? if fabric {
/*import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
*///?} else {
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
//?}

public final class CreateCompatClient {
    public static PartialModel DRILL_HEAD, DRILL_COLLAR;

    private static void initPartials() {
        DRILL_HEAD = PartialModel.of(RegistryCompat.getLocation(RockAndStone.MOD_ID, "block/mechanical_core_drill/head"));
        DRILL_COLLAR = PartialModel.of(RegistryCompat.getLocation(RockAndStone.MOD_ID, "block/mechanical_core_drill/collar"));
        ChunkBorderOverlayRenderer.addTrigger(CreateCompat.MECHANICAL_CORE_DRILL.item()::get);
    }

    //? if fabric {
    /*public static void init() {
        initPartials();
        BlockRenderLayerMap.INSTANCE.putBlock(CreateCompat.MECHANICAL_CORE_DRILL.block().get(), RenderType.cutout());
        BlockEntityRenderers.register(CreateCompat.MECHANICAL_CORE_DRILL_BE.get(), MechanicalCoreDrillRenderer::new);
    }
    *///?} else {
    public static void register(IEventBus bus) {
        initPartials();
        bus.addListener((EntityRenderersEvent.RegisterRenderers e) ->
                e.registerBlockEntityRenderer(CreateCompat.MECHANICAL_CORE_DRILL_BE.get(), MechanicalCoreDrillRenderer::new));
    }
    //?}
}
