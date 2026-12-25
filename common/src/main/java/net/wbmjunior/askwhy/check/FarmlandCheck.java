package net.wbmjunior.askwhy.check;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.piston.MovingPistonBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.wbmjunior.askwhy.answer.Answer;
import net.wbmjunior.askwhy.answer.T;
import net.wbmjunior.askwhy.mixin.FarmBlockInvoker;
import org.jspecify.annotations.Nullable;

/** Why farmland is dry, and whether it will turn back to dirt. Mirrors FarmBlock.randomTick. */
public final class FarmlandCheck implements Check {
    @Override
    public String subject() {
        return "farmland";
    }

    @Override
    public @Nullable Answer explain(ServerPlayer player, Target target) {
        if (!target.isBlock()) return null;
        ServerLevel level = player.serverLevel();
        BlockPos pos = target.pos();
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof FarmBlock) || !state.hasProperty(FarmBlock.MOISTURE)) return null;

        Answer.Builder a = new Answer.Builder(state.getBlock().getName());
        int moisture = state.getValue(FarmBlock.MOISTURE);
        boolean near = FarmBlockInvoker.askwhy$isNearWater(level, pos);
        BlockPos water = near ? nearestWater(level, pos) : null;
        boolean raining = level.isRainingAt(pos.above());
        boolean keptByCrop = level.getBlockState(pos.above()).is(BlockTags.MAINTAINS_FARMLAND);

        if (water != null) {
            a.fine("farmland.water", T.t("farmland.water", "Water within 4 blocks keeps it wet (marked)"));
            a.point(water);
        } else if (near) {
            a.fine("farmland.water", T.t("farmland.watered", "Something from another mod keeps it wet"));
        } else if (raining) {
            a.fine("farmland.rain", T.t("farmland.rain", "Rain is keeping it wet for now"));
        } else {
            a.slows("farmland.no_water", T.t("farmland.no_water",
                    "No water within 4 blocks across (on the same level or one above), so it dries out. Crops on dry farmland grow about half as fast"));
        }
        a.info("farmland.moisture", moisture > 0
                ? T.t("farmland.wet", "Wet now (moisture %s of 7)", moisture)
                : T.t("farmland.dry", "Dry now"));

        if (!near && !raining && moisture == 0 && !keptByCrop) {
            a.blocker("farmland.revert", T.t("farmland.revert", "Dry and with nothing planted, it will turn back into dirt. Plant something or bring water closer"));
        }
        // FarmBlock.canSurvive: fence gates and blocks a piston is moving count as solid but don't press on it.
        BlockState onTop = level.getBlockState(pos.above());
        if (onTop.isSolid() && !(onTop.getBlock() instanceof FenceGateBlock) && !(onTop.getBlock() instanceof MovingPistonBlock)) {
            a.blocker("farmland.covered", T.t("farmland.covered", "A solid block on top turns it back into dirt"));
        }
        a.info("farmland.trample", T.t("farmland.trample", "Jumping or falling onto it can trample it back to dirt"));
        return a.build();
    }

    /** FarmBlock.isNearWater: any water from (-4, 0, -4) to (4, 1, 4). Returns the nearest one, or null. */
    static @Nullable BlockPos nearestWater(ServerLevel level, BlockPos pos) {
        BlockPos best = null;
        double bestDist = Double.MAX_VALUE;
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-4, 0, -4), pos.offset(4, 1, 4))) {
            if (level.getFluidState(p).is(FluidTags.WATER)) {
                double d = p.distSqr(pos);
                if (d < bestDist) {
                    bestDist = d;
                    best = p.immutable();
                }
            }
        }
        return best;
    }
}
