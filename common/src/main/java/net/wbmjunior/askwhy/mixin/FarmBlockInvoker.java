package net.wbmjunior.askwhy.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.FarmlandBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Lets Ask Why ask the game itself whether farmland stays wet: other mods can water it from further away. Reads only. */
@Mixin(FarmlandBlock.class)
public interface FarmBlockInvoker {
    @Invoker("isNearWater")
    static boolean askwhy$isNearWater(LevelReader level, BlockPos pos) {
        throw new AssertionError();
    }
}
