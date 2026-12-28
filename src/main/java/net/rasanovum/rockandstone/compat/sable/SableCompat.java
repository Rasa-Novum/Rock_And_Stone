package net.rasanovum.rockandstone.compat.sable;

import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.companion.SubLevelAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public final class SableCompat {
    private static final double[] PROBE_DEPTHS = {0.25, 0.75, 1.25};

    private SableCompat() {
    }

    public static BlockPos projectOut(Level level, Vec3 pos) {
        return BlockPos.containing(SableCompanion.INSTANCE.projectOutOfSubLevel(level, pos));
    }

    public static @Nullable BlockPos resolveGroundPos(Level level, BlockPos drillPos) {
        SubLevelAccess sub = SableCompanion.INSTANCE.getContaining(level, drillPos);
        if (sub == null) {
            BlockPos below = drillPos.below();
            return !level.getBlockState(below).getCollisionShape(level, below).isEmpty() ? below : null;
        }
        for (double depth : PROBE_DEPTHS) {
            Vec3 worldPt = sub.logicalPose().transformPosition(
                    new Vec3(drillPos.getX() + 0.5, drillPos.getY() - depth, drillPos.getZ() + 0.5));
            BlockPos wp = BlockPos.containing(worldPt);
            if (!SableCompanion.INSTANCE.isInPlotGrid(level, wp.getX(), wp.getZ())
                    && !level.getBlockState(wp).getCollisionShape(level, wp).isEmpty()) {
                return wp;
            }
        }
        return null;
    }
}
