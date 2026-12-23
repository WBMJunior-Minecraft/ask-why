package net.wbmjunior.askwhy.mixin;

import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.item.trading.MerchantOffers;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Reads a villager's trades without making them. AbstractVillager.getOffers() rolls the trades the first
 * time it is called on the server, so asking about a villager would otherwise pick its trades early.
 */
@Mixin(AbstractVillager.class)
public interface AbstractVillagerAccessor {
    @Accessor("offers")
    @Nullable MerchantOffers askwhy$offers();
}
