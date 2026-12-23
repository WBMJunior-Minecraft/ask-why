package net.wbmjunior.askwhy.check;

import net.minecraft.core.GlobalPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.PoiTypeTags;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.wbmjunior.askwhy.compat.Mc;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.wbmjunior.askwhy.answer.Answer;
import net.wbmjunior.askwhy.answer.T;
import net.wbmjunior.askwhy.mixin.VillagerAccessor;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Optional;

/**
 * Why a villager won't trade, restock or breed. Follows Villager.canBreed, Villager.shouldRestock and
 * VillagerMakeLove. Reads private numbers through an accessor and changes nothing.
 */
public final class VillagerCheck implements Check {
    /** VillagerMakeLove.takeVacantBed: a free bed within 48 blocks. Also how far villagers look for jobs. */
    static final int VILLAGE_RANGE = 48;
    /** Villager.allowedToRestock: a second restock needs 2400 ticks after the first. */
    static final long RESTOCK_GAP = 2400L;
    static final long HALF_DAY = 12000L;
    static final int FOOD_TO_BREED = 12;

    @Override
    public String subject() {
        return "villagers";
    }

    @Override
    public @Nullable Answer explain(ServerPlayer player, Target target) {
        if (!(target.entity() instanceof Villager villager)) return null;
        ServerLevel level = player.level();
        VillagerAccessor data = (VillagerAccessor) villager;
        Answer.Builder a = new Answer.Builder(villager.getDisplayName());
        Holder<VillagerProfession> profession = villager.getVillagerData().profession();
        int age = villager.getAge();

        if (age < 0) {
            a.info("villager.baby", T.t("villager.baby", "It's a child. It grows up in about %s and can't trade or work until then", T.duration(-age)));
        }

        // Job and trades
        if (profession.is(VillagerProfession.NITWIT)) {
            a.info("villager.nitwit", T.t("villager.nitwit", "It's a nitwit (green coat). Nitwits never take a job or trade, but they can still breed"));
        } else if (profession.is(VillagerProfession.NONE)) {
            if (age >= 0) {
                long free = level.getPoiManager().getCountInRange(p -> p.is(PoiTypeTags.ACQUIRABLE_JOB_SITE),
                        villager.blockPosition(), VILLAGE_RANGE, PoiManager.Occupancy.HAS_SPACE);
                a.blocker("villager.no_job", free == 0
                        ? T.t("villager.no_job_none", "It has no job, and there's no free workstation within 48 blocks. Place one it can walk to")
                        : T.t("villager.no_job", "It has no job yet. There are %s free workstations within 48 blocks; it needs a path to one", free));
            }
        } else {
            Optional<GlobalPos> jobSite = villager.getBrain().getMemory(MemoryModuleType.JOB_SITE);
            if (jobSite.isEmpty() || jobSite.get().dimension() != level.dimension()) {
                a.blocker("villager.lost_site", T.t("villager.lost_site", "It lost its workstation, so it can't restock. Give it a free workstation of its kind"));
            } else {
                a.point(jobSite.get().pos());
                a.fine("villager.site", T.t("villager.site", "Its workstation is at %s (marked)", T.pos(jobSite.get().pos())));
            }
            int outOfStock = 0;
            int total = 0;
            // Read the trades without rolling them: getOffers() makes them on first use.
            MerchantOffers offers = ((net.wbmjunior.askwhy.mixin.AbstractVillagerAccessor) villager).askwhy$offers();
            for (MerchantOffer offer : offers == null ? List.<MerchantOffer>of() : offers) {
                total++;
                if (offer.isOutOfStock()) outOfStock++;
            }
            if (outOfStock > 0) {
                a.slows("villager.sold_out", T.t("villager.sold_out", "%s of its %s trades are sold out until it restocks", outOfStock, total));
                restock(a, level.getGameTime(), data.askwhy$restocksToday(), data.askwhy$lastRestock());
            } else if (total > 0) {
                a.fine("villager.stocked", T.t("villager.stocked", "All %s trades are in stock", total));
            }
        }

        // Breeding
        int food = data.askwhy$foodLevel() + data.askwhy$foodInInventory();
        if (age > 0) {
            a.slows("villager.cooldown", T.t("villager.cooldown", "It had a child recently and can breed again in %s", T.duration(age)));
        }
        if (age >= 0) {
            if (food < FOOD_TO_BREED) {
                a.blocker("villager.hungry", T.t("villager.hungry", "Not enough food to breed: it has %s of the %s food points it needs. Throw it bread, carrots, potatoes or beetroot", food, FOOD_TO_BREED));
            } else {
                a.fine("villager.fed", T.t("villager.fed", "It has enough food to breed (%s points)", food));
            }
            long beds = level.getPoiManager().getCountInRange(p -> p.is(Mc.HOME_POI),
                    villager.blockPosition(), VILLAGE_RANGE, PoiManager.Occupancy.HAS_SPACE);
            if (beds == 0) {
                a.blocker("villager.no_bed", T.t("villager.no_bed", "No free bed within 48 blocks. A new villager needs a bed nobody has claimed"));
            } else {
                a.fine("villager.beds", T.t("villager.beds", "%s free beds within 48 blocks for a child", beds));
            }
            if (villager.isSleeping()) {
                a.info("villager.sleeping", T.t("villager.sleeping", "It's asleep. Villagers don't breed while sleeping"));
            }
        }
        return a.build();
    }

    /** Villager.shouldRestock and allowedToRestock: two restocks, 2 minutes apart, and the count resets half a day after the last one. */
    public static void restock(Answer.Builder a, long now, int today, long lastRestock) {
        long since = now - lastRestock;
        if (today >= 2 && since <= HALF_DAY) {
            a.blocker("villager.restocked_twice", T.t("villager.restocked_twice",
                    "It already restocked twice. It can restock again in %s, or sooner if a new day starts", T.duration(HALF_DAY - since + 1)));
        } else if (today == 1 && since <= RESTOCK_GAP) {
            a.slows("villager.restock_wait", T.t("villager.restock_wait", "It restocked a moment ago and can restock again in %s", T.duration(RESTOCK_GAP - since + 1)));
        } else {
            a.info("villager.restock_how", T.t("villager.restock_how", "It restocks when it works at its workstation during the day, up to twice a day"));
        }
    }
}
