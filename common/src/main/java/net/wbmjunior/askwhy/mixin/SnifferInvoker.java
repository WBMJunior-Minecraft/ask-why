package net.wbmjunior.askwhy.mixin;

import net.minecraft.world.entity.animal.sniffer.Sniffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Lets Ask Why see whether a sniffer is busy digging. Reads only. */
@Mixin(Sniffer.class)
public interface SnifferInvoker {
    @Invoker("getState")
    Sniffer.State askwhy$state();
}
