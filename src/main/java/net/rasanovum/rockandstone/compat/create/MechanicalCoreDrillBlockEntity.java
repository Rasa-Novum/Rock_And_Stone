package net.rasanovum.rockandstone.compat.create;

import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.redstone.displayLink.DisplayLinkBlock;
import com.simibubi.create.foundation.utility.CreateLang;
import net.minecraft.ChatFormatting;
import net.minecraft.core.*;
import net.minecraft.core.particles.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.rasanovum.rockandstone.RockAndStoneConfig;
import net.rasanovum.rockandstone.item.CoreSampleData;
import net.rasanovum.rosetta.loaders.Platform;
import org.jetbrains.annotations.Nullable;

import java.util.List;
//? if fabric {
/*import net.fabricmc.fabric.api.transfer.v1.item.*;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.base.SingleSlotStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.*;
import net.fabricmc.fabric.api.transfer.v1.transaction.base.SnapshotParticipant;
*///?} else {
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.*;
//?}

public class MechanicalCoreDrillBlockEntity extends KineticBlockEntity {
    public static final int IDLE = 0, DRILLING = 1, RISING = 2, HOLDING = 3, RETRACTING = 4;
    private static final float STEP = 1f / 22f;

    private int phase = IDLE, idleCooldown, soundTimer;
    private float progress, prevDrillDepth, drillDepth, prevSampleRise, sampleRise, prevSpinDeg, spinDeg;
    private ItemStack heldSample = ItemStack.EMPTY;

    public MechanicalCoreDrillBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) { super(type, pos, state); }

    @Override protected AABB createRenderBoundingBox() { return super.createRenderBoundingBox().inflate(0.25, 1.5, 0.25); }
    public ItemStack getHeldSample() { return heldSample; }
    public boolean isHoldingSample() { return phase == HOLDING && !heldSample.isEmpty(); }
    public float getDrillDepth(float pt) { return Mth.lerp(pt, prevDrillDepth, drillDepth); }
    public float getSampleRise(float pt) { return Mth.lerp(pt, prevSampleRise, sampleRise); }
    public float getSpinAngleRadians(float pt) { return Mth.lerp(pt, prevSpinDeg, spinDeg) * ((float) Math.PI / 180f); }
    public @Nullable BlockPos resolveGroundPos() {
        if (level == null) return null;
        //? if neoforge {
        if (Platform.INSTANCE.isModLoaded("sable")) {
            return net.rasanovum.rockandstone.compat.sable.SableCompat.resolveGroundPos(level, worldPosition);
        }
        //?}
        BlockPos below = worldPosition.below();
        return !level.getBlockState(below).getCollisionShape(level, below).isEmpty() ? below : null;
    }

    public boolean hasSolidGround() { return resolveGroundPos() != null; }

    public int getComparatorOutput() {
        if (!isHoldingSample()) return 0;
        CoreSampleData d = CoreSampleData.read(heldSample);
        return d != null ? Mth.clamp(1 + Math.round(d.sampleYield() * 14f / 100f), 1, 15) : 15;
    }

    public boolean tryTakeSample(Player player) {
        if (!isHoldingSample()) return false;
        if (level != null && !level.isClientSide) {
            ItemStack out = consumeSample();
            if (!player.getInventory().add(out)) player.drop(out, false);
            level.playSound(null, worldPosition, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.6f, 1.05f);
        }
        return true;
    }

    public ItemStack consumeSample() {
        if (!isHoldingSample()) return ItemStack.EMPTY;
        ItemStack out = heldSample.copy();
        heldSample = ItemStack.EMPTY;
        phase = RETRACTING;
        progress = 1f;
        setCapBlock(false);
        notifyStateChanged();
        return out;
    }

    public void setCapBlock(boolean present) {
        if (level == null || level.isClientSide) return;
        BlockPos above = worldPosition.above();
        BlockState cur = level.getBlockState(above);
        if (present && cur.isAir()) level.setBlock(above, CreateCompat.CORE_SAMPLE_CAP.get().defaultBlockState(), 3);
        else if (!present && cur.is(CreateCompat.CORE_SAMPLE_CAP.get())) level.setBlock(above, Blocks.AIR.defaultBlockState(), 3);
    }

    private void notifyStateChanged() {
        notifyUpdate();
        if (level != null && !level.isClientSide) {
            level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
            DisplayLinkBlock.notifyGatherers(level, worldPosition);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (level == null) return;
        prevDrillDepth = drillDepth; prevSampleRise = sampleRise; prevSpinDeg = spinDeg;
        boolean powered = isSpeedRequirementFulfilled() && !isOverStressed() && Math.abs(getSpeed()) > 0f;
        float rate = Mth.clamp(Math.abs(getSpeed()) / 64f, 0.25f, 4f) / 160f;

        if (level.isClientSide) {
            if (phase == DRILLING && powered && hasSolidGround()) {
                progress = Math.min(1f, progress + rate);
                spinDeg += getSpeed() * 0.3f;
                spawnDrillParticles();
            } else {
                if (phase == RISING) progress = Math.min(1f, progress + STEP);
                else if (phase == RETRACTING) progress = Math.max(0f, progress - STEP);
                float target = Math.round(spinDeg / 90f) * 90f, diff = target - spinDeg;
                spinDeg = Math.abs(diff) < 0.75f ? target : spinDeg + diff * 0.35f;
            }
            updateVisualTargets();
            return;
        }

        switch (phase) {
            case IDLE -> {
                if (idleCooldown > 0) idleCooldown--;
                else if (powered && heldSample.isEmpty() && hasSolidGround()) { phase = DRILLING; progress = 0f; notifyStateChanged(); }
            }
            case DRILLING -> {
                BlockPos ground = resolveGroundPos();
                if (ground == null) { phase = RETRACTING; notifyStateChanged(); break; }
                if (!powered) break;
                progress += rate;
                if (++soundTimer >= 12) {
                    soundTimer = 0;
                    level.playSound(null, ground, level.getBlockState(ground).getSoundType().getHitSound(), SoundSource.BLOCKS, 0.35f, 0.75f);
                }
                if (progress >= 1f && level instanceof ServerLevel sl) {
                    heldSample = CoreSampleData.createSampleStack(sl, ground, ground,
                            RockAndStoneConfig.mechanicalCoreDrillMinYield, RockAndStoneConfig.mechanicalCoreDrillMaxYield);
                    phase = RISING; progress = 0f;
                    level.playSound(null, worldPosition, SoundEvents.PISTON_EXTEND, SoundSource.BLOCKS, 0.5f, 1.15f);
                    notifyStateChanged();
                }
            }
            case RISING -> {
                if ((progress += STEP) >= 1f) {
                    progress = 1f; phase = HOLDING;
                    if (!tryPushToAbove()) setCapBlock(true);
                    notifyStateChanged();
                }
            }
            case HOLDING -> {
                if (heldSample.isEmpty()) { phase = RETRACTING; progress = 1f; setCapBlock(false); notifyStateChanged(); }
                else if ((level.getGameTime() & 3L) == 0L) {
                    if (tryPushToAbove()) level.playSound(null, worldPosition.above(), SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.4f, 1.1f);
                    else setCapBlock(true);
                }
            }
            case RETRACTING -> {
                if ((progress -= STEP) <= 0f) { progress = 0f; phase = IDLE; idleCooldown = 40; notifyStateChanged(); }
            }
        }
        updateVisualTargets();
    }

    private void updateVisualTargets() {
        drillDepth = phase == IDLE ? 0f : (phase == RISING || phase == HOLDING ? 1f : Mth.clamp(progress, 0f, 1f));
        sampleRise = phase == HOLDING ? 1f : (phase == RISING ? Mth.clamp(progress, 0f, 1f) : 0f);
    }

    private void spawnDrillParticles() {
        if ((level.getGameTime() & 1L) != 0L) return;
        BlockPos ground = resolveGroundPos();
        if (ground == null) return;
        BlockState below = level.getBlockState(ground);
        if (below.isAir()) return;
        double a = level.random.nextDouble() * Math.PI * 2.0, r = 0.22 + level.random.nextDouble() * 0.08;
        level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, below),
                ground.getX() + 0.5 + Math.cos(a) * r, ground.getY() + 1.02, ground.getZ() + 0.5 + Math.sin(a) * r,
                Math.cos(a) * 0.04, 0.06, Math.sin(a) * 0.04);
    }

    private boolean tryPushToAbove() {
        if (level == null || !isHoldingSample()) return false;
        BlockPos above = worldPosition.above();
        //? if fabric {
        /*Storage<ItemVariant> target = ItemStorage.SIDED.find(level, above, Direction.DOWN);
        if (target == null) return false;
        try (Transaction tx = Transaction.openOuter()) {
            if (target.insert(ItemVariant.of(heldSample), heldSample.getCount(), tx) >= heldSample.getCount()) { tx.commit(); consumeSample(); return true; }
        }
        return false;
        *///?} else {
        IItemHandler target = level.getCapability(Capabilities.ItemHandler.BLOCK, above, Direction.DOWN);
        if (target == null || !ItemHandlerHelper.insertItemStacked(target, heldSample.copy(), false).isEmpty()) return false;
        consumeSample();
        return true;
        //?}
    }

    public MutableComponent statusLine(boolean styled) {
        MutableComponent c = switch (phase) {
            case DRILLING -> Component.translatable("tooltip.rockandstone.mechanical_core_drill.drilling", Math.round(Mth.clamp(progress, 0f, 1f) * 100f));
            case RISING -> Component.translatable("tooltip.rockandstone.mechanical_core_drill.extracting");
            case HOLDING -> {
                CoreSampleData d = CoreSampleData.read(heldSample);
                yield d != null ? Component.translatable("tooltip.rockandstone.mechanical_core_drill.ready_yield", d.sampleYield())
                        : Component.translatable("tooltip.rockandstone.mechanical_core_drill.ready");
            }
            case RETRACTING -> Component.translatable("tooltip.rockandstone.mechanical_core_drill.retracting");
            default -> Component.translatable(hasSolidGround() ? "tooltip.rockandstone.mechanical_core_drill.idle" : "tooltip.rockandstone.mechanical_core_drill.no_ground");
        };
        if (!styled) return c;
        return c.withStyle(switch (phase) {
            case DRILLING -> ChatFormatting.GOLD; case RISING -> ChatFormatting.YELLOW; case HOLDING -> ChatFormatting.AQUA;
            default -> phase == IDLE && !hasSolidGround() ? ChatFormatting.RED : ChatFormatting.GRAY;
        });
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        super.addToGoggleTooltip(tooltip, isPlayerSneaking);
        CreateLang.builder().add(statusLine(true)).forGoggles(tooltip);
        return true;
    }

    //? if <1.21 {
    /*@Override protected void write(CompoundTag tag, boolean clientPacket) {
        super.write(tag, clientPacket); writeCommon(tag);
        if (!heldSample.isEmpty()) tag.put("HeldSample", heldSample.save(new CompoundTag()));
    }
    @Override protected void read(CompoundTag tag, boolean clientPacket) {
        super.read(tag, clientPacket); readCommon(tag);
        heldSample = tag.contains("HeldSample") ? ItemStack.of(tag.getCompound("HeldSample")) : ItemStack.EMPTY;
        updateVisualTargets(); prevDrillDepth = drillDepth; prevSampleRise = sampleRise;
    }
    *///?} else {
    @Override protected void write(CompoundTag tag, HolderLookup.Provider r, boolean clientPacket) {
        super.write(tag, r, clientPacket); writeCommon(tag);
        if (!heldSample.isEmpty()) tag.put("HeldSample", heldSample.saveOptional(r));
    }
    @Override protected void read(CompoundTag tag, HolderLookup.Provider r, boolean clientPacket) {
        super.read(tag, r, clientPacket); readCommon(tag);
        heldSample = tag.contains("HeldSample") ? ItemStack.parseOptional(r, tag.getCompound("HeldSample")) : ItemStack.EMPTY;
        updateVisualTargets(); prevDrillDepth = drillDepth; prevSampleRise = sampleRise;
    }
    //?}

    private void writeCommon(CompoundTag t) { t.putInt("Phase", phase); t.putFloat("Progress", progress); t.putInt("IdleCooldown", idleCooldown); }
    private void readCommon(CompoundTag t) { phase = t.getInt("Phase"); progress = t.getFloat("Progress"); idleCooldown = t.getInt("IdleCooldown"); }

    //? if fabric {
    /*private final SingleSlotStorage<ItemVariant> storage = new FabricOutputStorage();
    public Storage<ItemVariant> itemStorage() { return storage; }
    private final class FabricOutputStorage extends SnapshotParticipant<ItemStack> implements SingleSlotStorage<ItemVariant> {
        @Override public boolean supportsInsertion() { return false; }
        @Override public long insert(ItemVariant r, long m, TransactionContext tx) { return 0; }
        @Override public boolean isResourceBlank() { return !isHoldingSample(); }
        @Override public ItemVariant getResource() { return isHoldingSample() ? ItemVariant.of(heldSample) : ItemVariant.blank(); }
        @Override public long getAmount() { return isHoldingSample() ? heldSample.getCount() : 0; }
        @Override public long getCapacity() { return 1; }
        @Override public long extract(ItemVariant r, long m, TransactionContext tx) {
            if (!isHoldingSample() || m <= 0 || !r.matches(heldSample)) return 0;
            updateSnapshots(tx); heldSample = ItemStack.EMPTY; return 1;
        }
        @Override protected ItemStack createSnapshot() { return heldSample.copy(); }
        @Override protected void readSnapshot(ItemStack s) { heldSample = s; }
        @Override protected void onFinalCommit() {
            if (heldSample.isEmpty() && phase == HOLDING) { phase = RETRACTING; progress = 1f; setCapBlock(false); notifyStateChanged(); }
        }
    }
    *///?} else {
    private final IItemHandler handler = new IItemHandler() {
        @Override public int getSlots() { return 1; }
        @Override public ItemStack getStackInSlot(int s) { return isHoldingSample() ? heldSample : ItemStack.EMPTY; }
        @Override public ItemStack insertItem(int s, ItemStack st, boolean sim) { return st; }
        @Override public int getSlotLimit(int s) { return 1; }
        @Override public boolean isItemValid(int s, ItemStack st) { return false; }
        @Override public ItemStack extractItem(int s, int amt, boolean sim) { return !isHoldingSample() || amt <= 0 ? ItemStack.EMPTY : (sim ? heldSample.copy() : consumeSample()); }
    };
    public IItemHandler itemHandler() { return handler; }
    //?}
}
