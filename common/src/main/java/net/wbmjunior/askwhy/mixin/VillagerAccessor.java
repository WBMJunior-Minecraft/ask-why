package net.wbmjunior.askwhy.mixin;

import net.minecraft.world.entity.npc.villager.Villager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Read-only access to the villager numbers Ask Why explains. Nothing is changed. */
@Mixin(Villager.class)
public interface VillagerAccessor {
    @Accessor("foodLevel")
    int askwhy$foodLevel();

    @Accessor("numberOfRestocksToday")
    int askwhy$restocksToday();

    @Accessor("lastRestockGameTime")
    long askwhy$lastRestock();

    @Invoker("countFoodPointsInInventory")
    int askwhy$foodInInventory();
}
