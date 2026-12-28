package net.rasanovum.rockandstone.compat.create;

import com.simibubi.create.api.behaviour.display.DisplaySource;
import com.simibubi.create.api.registry.CreateBuiltInRegistries;
import com.simibubi.create.api.stress.BlockStressValues;
import com.simibubi.create.content.kinetics.mechanicalArm.*;
import com.simibubi.create.content.logistics.item.filter.attribute.ItemAttributeType;
import com.simibubi.create.content.redstone.displayLink.DisplayLinkContext;
import com.simibubi.create.content.redstone.displayLink.source.SingleLineDisplaySource;
import com.simibubi.create.content.redstone.displayLink.target.DisplayTargetStats;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.Vec3;
import net.rasanovum.rockandstone.RockAndStone;
import net.rasanovum.rosetta.registry.*;
//? if fabric {
/*import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
*///?} else {
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.capabilities.*;
//?}

public final class CreateCompat {
    public static ModRegistrar.BlockItemEntry<MechanicalCoreDrillBlock, BlockItem> MECHANICAL_CORE_DRILL;
    public static RegistryHandle<MechanicalCoreDrillBlock.Cap> CORE_SAMPLE_CAP;
    public static RegistryHandle<BlockEntityType<MechanicalCoreDrillBlockEntity>> MECHANICAL_CORE_DRILL_BE;
    public static RegistryHandle<DisplaySource> DRILL_DISPLAY_SOURCE;
    public static RegistryHandle<ItemAttributeType> ATTR_CONTAINS_ORE, ATTR_DOMINANT_ORE, ATTR_YIELD_TIER;

    private static void queueRegistrations() {
        MECHANICAL_CORE_DRILL = RockAndStone.REGISTRAR.blockWithItem("mechanical_core_drill", MechanicalCoreDrillBlock::new,
                BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.5f, 6f).sound(SoundType.METAL).noOcclusion(), new Item.Properties());
        CORE_SAMPLE_CAP = RockAndStone.REGISTRAR.block("core_sample_cap", MechanicalCoreDrillBlock.Cap::new,
                BlockBehaviour.Properties.of().mapColor(MapColor.STONE).instabreak().sound(SoundType.STONE).noOcclusion().noLootTable());
        MECHANICAL_CORE_DRILL_BE = RockAndStone.REGISTRAR.blockEntity("mechanical_core_drill",
                (p, s) -> new MechanicalCoreDrillBlockEntity(MECHANICAL_CORE_DRILL_BE.get(), p, s), MECHANICAL_CORE_DRILL.block());
        RockAndStone.REGISTRAR.register(CreateBuiltInRegistries.ARM_INTERACTION_POINT_TYPE, "mechanical_core_drill", DrillArmType::new);
        DRILL_DISPLAY_SOURCE = RockAndStone.REGISTRAR.register(CreateBuiltInRegistries.DISPLAY_SOURCE, "mechanical_core_drill_status", DrillDisplaySource::new);
        ATTR_CONTAINS_ORE = RockAndStone.REGISTRAR.register(CreateBuiltInRegistries.ITEM_ATTRIBUTE_TYPE, "core_sample_contains_ore", () -> CoreSampleItemAttributes.OreAttr.type(false));
        ATTR_DOMINANT_ORE = RockAndStone.REGISTRAR.register(CreateBuiltInRegistries.ITEM_ATTRIBUTE_TYPE, "core_sample_dominant_ore", () -> CoreSampleItemAttributes.OreAttr.type(true));
        ATTR_YIELD_TIER = RockAndStone.REGISTRAR.register(CreateBuiltInRegistries.ITEM_ATTRIBUTE_TYPE, "core_sample_yield_tier", CoreSampleItemAttributes.YieldTier::type);
        RockAndStone.REGISTRAR.creativeTab(CreativeModeTabs.TOOLS_AND_UTILITIES).add(MECHANICAL_CORE_DRILL.item());
    }

    private static void registerBlockBehaviours() {
        BlockStressValues.IMPACTS.register(MECHANICAL_CORE_DRILL.block().get(), () -> 4.0);
        DisplaySource.BY_BLOCK.add(MECHANICAL_CORE_DRILL.block().get(), DRILL_DISPLAY_SOURCE.get());
    }

    //? if fabric {
    /*public static void registerBeforeFlush() { queueRegistrations(); }
    public static void registerAfterFlush() {
        registerBlockBehaviours();
        ItemStorage.SIDED.registerForBlockEntity((be, d) -> be.itemStorage(), MECHANICAL_CORE_DRILL_BE.get());
    }
    *///?} else {
    public static void register(IEventBus bus) {
        queueRegistrations();
        bus.addListener((FMLCommonSetupEvent e) -> e.enqueueWork(CreateCompat::registerBlockBehaviours));
        bus.addListener((RegisterCapabilitiesEvent e) -> e.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK, MECHANICAL_CORE_DRILL_BE.get(), (be, d) -> be.itemHandler()));
    }
    //?}

    private static final class DrillArmType extends ArmInteractionPointType {
        @Override public boolean canCreatePoint(Level l, BlockPos p, BlockState s) { return s.getBlock() instanceof MechanicalCoreDrillBlock; }
        @Override public ArmInteractionPoint createPoint(Level l, BlockPos p, BlockState s) {
            return new ArmInteractionPoint(this, l, p, s) {
                { this.mode = Mode.TAKE; }
                @Override public void cycleMode() { this.mode = Mode.TAKE; }
                @Override protected Vec3 getInteractionPositionVector() { return Vec3.atLowerCornerOf(pos).add(0.5, 1.35, 0.5); }
            };
        }
    }

    private static final class DrillDisplaySource extends SingleLineDisplaySource {
        @Override protected MutableComponent provideLine(DisplayLinkContext ctx, DisplayTargetStats stats) {
            return ctx.getSourceBlockEntity() instanceof MechanicalCoreDrillBlockEntity be ? be.statusLine(false) : EMPTY_LINE;
        }
        @Override protected boolean allowsLabeling(DisplayLinkContext ctx) { return true; }
        @Override public int getPassiveRefreshTicks() { return 20; }
    }
}
