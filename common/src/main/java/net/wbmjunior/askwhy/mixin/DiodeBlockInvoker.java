package net.wbmjunior.askwhy.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.SignalGetter;
import net.minecraft.world.level.block.DiodeBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Lets Ask Why read a repeater's or comparator's input the same way the block does. Reads only. */
@Mixin(DiodeBlock.class)
public interface DiodeBlockInvoker {
    @Invoker("getInputSignal")
    int askwhy$inputSignal(Level level, BlockPos pos, BlockState state);

    @Invoker("getAlternateSignal")
    int askwhy$sideSignal(SignalGetter level, BlockPos pos, BlockState state);
}
