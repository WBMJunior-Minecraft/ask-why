package net.wbmjunior.askwhy.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Reaches CropBlock.getGrowthSpeed, which only crops may call. Never made or registered. */
abstract class GameGrowthSpeed extends CropBlock {
    private GameGrowthSpeed(Properties properties) {
        super(properties);
    }

    static float of(BlockState crop, ServerLevel level, BlockPos pos) {
        return getGrowthSpeed(crop.getBlock(), level, pos);
    }
}
