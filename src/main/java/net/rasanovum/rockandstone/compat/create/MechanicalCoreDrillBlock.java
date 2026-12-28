package net.rasanovum.rockandstone.compat.create;

import com.simibubi.create.content.kinetics.base.KineticBlock;
import com.simibubi.create.content.kinetics.simpleRelays.ICogWheel;
import com.simibubi.create.foundation.block.IBE;
import net.minecraft.core.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;
import net.rasanovum.rockandstone.item.CoreSampleData;

public class MechanicalCoreDrillBlock extends KineticBlock implements IBE<MechanicalCoreDrillBlockEntity>, ICogWheel {
    private static final VoxelShape SHAPE = Block.box(0, 2, 0, 16, 16, 16);

    public MechanicalCoreDrillBlock(Properties props) { super(props); }

    @Override public VoxelShape getShape(BlockState s, BlockGetter w, BlockPos p, CollisionContext c) { return SHAPE; }
    @Override public Direction.Axis getRotationAxis(BlockState s) { return Direction.Axis.Y; }
    @Override public boolean hasShaftTowards(LevelReader w, BlockPos p, BlockState s, Direction f) { return false; }
    @Override public SpeedLevel getMinimumRequiredSpeedLevel() { return SpeedLevel.SLOW; }
    @Override public boolean hasAnalogOutputSignal(BlockState s) { return true; }
    @Override public int getAnalogOutputSignal(BlockState s, Level l, BlockPos p) { return l.getBlockEntity(p) instanceof MechanicalCoreDrillBlockEntity be ? be.getComparatorOutput() : 0; }
    @Override public Class<MechanicalCoreDrillBlockEntity> getBlockEntityClass() { return MechanicalCoreDrillBlockEntity.class; }
    @Override public BlockEntityType<? extends MechanicalCoreDrillBlockEntity> getBlockEntityType() { return CreateCompat.MECHANICAL_CORE_DRILL_BE.get(); }

    static InteractionResult interactDrill(Level level, BlockPos drillPos, Player player) {
        return level.getBlockEntity(drillPos) instanceof MechanicalCoreDrillBlockEntity be && be.tryTakeSample(player)
                ? InteractionResult.sidedSuccess(level.isClientSide) : InteractionResult.PASS;
    }

    //? if <1.21 {
    /*@Override public InteractionResult use(BlockState s, Level l, BlockPos p, Player pl, InteractionHand h, BlockHitResult r) { return interactDrill(l, p, pl); }
    *///?} else {
    @Override protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos p, Player pl, BlockHitResult r) { return interactDrill(l, p, pl); }
    //?}

    @Override
    public void onRemove(BlockState s, Level l, BlockPos p, BlockState ns, boolean m) {
        if (!s.is(ns.getBlock()) && l.getBlockEntity(p) instanceof MechanicalCoreDrillBlockEntity be) {
            be.setCapBlock(false);
            ItemStack held = be.getHeldSample();
            if (!held.isEmpty()) Containers.dropItemStack(l, p.getX() + 0.5, p.getY() + 0.75, p.getZ() + 0.5, held);
        }
        super.onRemove(s, l, p, ns, m);
    }

    public static class Cap extends Block {
        private static final VoxelShape CAP_SHAPE = Block.box(5, 0, 5, 11, 11, 11);

        public Cap(Properties props) { super(props); }

        @Override public RenderShape getRenderShape(BlockState s) { return RenderShape.INVISIBLE; }
        @Override public VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return CAP_SHAPE; }
        @Override public boolean canBeReplaced(BlockState s, BlockPlaceContext c) { return true; }

        @Override
        protected void spawnDestroyParticles(Level l, Player pl, BlockPos p, BlockState s) {
            Block b = Blocks.STONE;
            if (l.getBlockEntity(p.below()) instanceof MechanicalCoreDrillBlockEntity be && !be.getHeldSample().isEmpty())
                b = CoreSampleData.resolveBlockById(CoreSampleData.readVisual(be.getHeldSample()).hostBlocks()[0], Blocks.STONE);
            l.levelEvent(pl, 2001, p, Block.getId(b.defaultBlockState()));
        }

        //? if <1.21 {
        /*@Override public InteractionResult use(BlockState s, Level l, BlockPos p, Player pl, InteractionHand h, BlockHitResult r) {
            return pl.isShiftKeyDown() ? InteractionResult.PASS : interactDrill(l, p.below(), pl);
        }
        @Override public void playerWillDestroy(Level l, BlockPos p, BlockState s, Player pl) {
            super.playerWillDestroy(l, p, s, pl);
            if (!l.isClientSide) interactDrill(l, p.below(), pl);
        }
        *///?} else {
        @Override protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos p, Player pl, BlockHitResult r) {
            return pl.isShiftKeyDown() ? InteractionResult.PASS : interactDrill(l, p.below(), pl);
        }
        @Override public BlockState playerWillDestroy(Level l, BlockPos p, BlockState s, Player pl) {
            BlockState res = super.playerWillDestroy(l, p, s, pl);
            if (!l.isClientSide) interactDrill(l, p.below(), pl);
            return res;
        }
        //?}

        @Override
        public BlockState updateShape(BlockState s, Direction d, BlockState nb, LevelAccessor l, BlockPos p, BlockPos np) {
            return d == Direction.DOWN && !(nb.getBlock() instanceof MechanicalCoreDrillBlock) ? Blocks.AIR.defaultBlockState() : super.updateShape(s, d, nb, l, p, np);
        }
    }
}
