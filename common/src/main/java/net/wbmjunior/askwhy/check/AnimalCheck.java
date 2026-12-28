package net.wbmjunior.askwhy.check;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.ai.sensing.Sensor;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.animal.panda.Panda;
import net.minecraft.world.entity.animal.parrot.Parrot;
import net.minecraft.world.entity.animal.polarbear.PolarBear;
import net.minecraft.world.entity.animal.turtle.Turtle;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.animal.armadillo.Armadillo;
import net.minecraft.world.entity.animal.sniffer.Sniffer;
import net.minecraft.world.entity.animal.camel.Camel;
import net.minecraft.world.entity.animal.camel.CamelHusk;
import net.minecraft.world.entity.animal.happyghast.HappyGhast;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.animal.equine.Donkey;
import net.minecraft.world.entity.animal.equine.Horse;
import net.minecraft.world.entity.animal.equine.Llama;
import net.minecraft.world.entity.animal.equine.Mule;
import net.minecraft.world.entity.animal.equine.SkeletonHorse;
import net.minecraft.world.entity.animal.equine.ZombieHorse;
import net.minecraft.world.entity.monster.hoglin.Hoglin;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.wbmjunior.askwhy.answer.Answer;
import net.wbmjunior.askwhy.answer.T;
import net.wbmjunior.askwhy.mixin.SnifferInvoker;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Set;

/** Why an animal won't breed or grow up. Follows Animal, AgeableMob, BreedGoal and the per-animal canMate rules. */
public final class AnimalCheck implements Check {
    /** Sniffer.canMate: only in these states. */
    private static final Set<Sniffer.State> SNIFFER_FREE = Set.of(Sniffer.State.IDLING, Sniffer.State.SCENTING, Sniffer.State.FEELING_HAPPY);

    @Override
    public String subject() {
        return "animals";
    }

    @Override
    public @Nullable Answer explain(ServerPlayer player, Target target) {
        if (!(target.entity() instanceof Animal animal)) return null;
        Answer.Builder a = new Answer.Builder(animal.getDisplayName());

        // These never breed: their canMate is always false, or nothing gets them ready (PolarBear.isFood is false).
        if (animal instanceof Parrot || animal instanceof CamelHusk || animal instanceof HappyGhast || animal instanceof SkeletonHorse
                || animal instanceof ZombieHorse || animal instanceof Mule
                || animal instanceof PolarBear) {
            a.blocker("animal.never", T.t("animal.never", "This animal can't be bred at all"));
            return a.build();
        }

        int age = animal.getAge();
        if (age < 0) {
            a.blocker("animal.baby", T.t("animal.baby", "It's a baby. It grows up in about %s, and feeding it speeds that up", T.duration(-age)));
        } else if (age > 0) {
            a.blocker("animal.cooldown", T.t("animal.cooldown", "It bred recently and can breed again in %s", T.duration(age)));
        }

        boolean tameOk = true;
        if (animal instanceof TamableAnimal tamable && (animal instanceof Wolf || tamable instanceof Cat)) {
            if (!tamable.isTame()) {
                a.blocker("animal.untamed", T.t("animal.untamed", "It has to be tamed before it can breed"));
                tameOk = false;
            } else if (tamable.isInSittingPose() && !standingCatPartner(animal)) {
                a.blocker("animal.sitting", T.t("animal.sitting", "It's sitting. Tell it to stand so it can walk to a partner"));
            }
        }
        if (animal instanceof AbstractHorse horse) {
            if (!horse.isTamed()) {
                a.blocker("animal.untamed_horse", T.t("animal.untamed_horse", "It has to be tamed (ridden until it accepts you) before it can breed"));
                tameOk = false;
            }
            if (horse.isVehicle() || horse.isPassenger()) {
                a.blocker("animal.ridden", T.t("animal.ridden", "Something is riding it or it's riding something. It can't breed like that"));
            }
            if (horse.getHealth() < horse.getMaxHealth()) {
                a.blocker("animal.hurt", T.t("animal.hurt", "It's hurt (%s of %s health). It only breeds at full health",
                        Math.round(horse.getHealth()), Math.round(horse.getMaxHealth())));
            }
        }

        if (animal.isInLove()) {
            a.fine("animal.in_love", T.t("animal.in_love", "It's ready to breed for another %s", T.duration(animal.getInLoveTime())));
            if (animal instanceof Panda && !bambooNear(animal)) {
                a.blocker("animal.no_bamboo", T.t("animal.no_bamboo", "Pandas only breed near bamboo, and none grows within 7 blocks. Plant some beside it"));
            }
            if (animal instanceof Sniffer sniffer && !SNIFFER_FREE.contains(((SnifferInvoker) sniffer).askwhy$state())) {
                a.blocker("animal.digging", T.t("animal.digging", "It's busy sniffing or digging. It can breed once it's done"));
            }
            int range = range(animal);
            List<Animal> nearby = partners(animal, range);
            // It walks to one it can mate with; if only a mismatched one is ready, say that one can't.
            Animal partner = null;
            for (Animal other : nearby) {
                if (other.isInLove() && animal.canMate(other) && finds(animal, other)) {
                    partner = other;
                    break;
                }
            }
            if (partner == null) {
                for (Animal other : nearby) {
                    if (other.isInLove()) {
                        partner = other;
                        break;
                    }
                }
            }
            if (partner == null) {
                if (nearby.isEmpty()) {
                    a.blocker("animal.no_partner_none", T.t("animal.no_partner_none", "No other animal of its kind is within %s blocks", range));
                } else {
                    a.blocker("animal.no_partner", T.t("animal.no_partner", "None of the %s like it within %s blocks is ready too. Feed one of them", nearby.size(), range));
                }
                for (Animal other : nearby) a.glow(other.getId());
            } else if (a.blocked()) {
                a.glow(partner.getId()); // what stops it is about this animal, not the partner
            } else if (!animal.canMate(partner)) {
                a.glow(partner.getId());
                a.blocker("animal.partner_cant", T.t("animal.partner_cant", "The partner that's ready can't breed with it. Check the glowing one with Ask Why too"));
            } else if (!finds(animal, partner)) {
                a.glow(partner.getId());
                a.blocker("animal.partner_hidden", T.t("animal.partner_hidden", "The partner that's ready (glowing) is out of its sight. It has to see it to walk there"));
            } else {
                a.glow(partner.getId());
                a.fine("animal.partner", T.t("animal.partner", "A partner is ready nearby. If they don't meet, something is in the way"));
            }
        } else if (age == 0 && tameOk && !animal.canFallInLove()) {
            // Animal.mobInteract: food does nothing while canFallInLove is false.
            a.blocker("animal.not_now", animal instanceof Turtle
                    ? T.t("animal.has_egg", "It's carrying an egg. It can breed again once it has laid it on its home beach")
                    : animal instanceof Armadillo
                    ? T.t("animal.rolled_up", "It's rolled up because something scared it. It can breed once it unrolls")
                    : animal instanceof Hoglin
                    ? T.t("animal.pacified", "Something it avoids (warped fungus, a respawn anchor or a nether portal) is close, so it won't get ready to breed")
                    : T.t("animal.not_now", "Food won't get it ready to breed right now"));
        } else if (age == 0 && tameOk) {
            ItemStack held = player.getItemInHand(InteractionHand.MAIN_HAND);
            if (held.isEmpty()) {
                a.info("animal.feed", T.t("animal.feed", "It isn't ready to breed. Feed it the food it likes to get it ready"));
            } else if (healsFirst(animal, held)) {
                // Wolf and Cat.mobInteract: a tame one that's hurt eats to heal, and doesn't get ready.
                a.blocker("animal.heals_first", T.t("animal.heals_first", "It's hurt (%s of %s health), so %s only heals it. Feed it again once it's at full health to get it ready",
                        Math.round(animal.getHealth()), Math.round(animal.getMaxHealth()), held.getHoverName()));
            } else if (readiesWith(animal, held)) {
                a.info("animal.feed_this", T.t("animal.feed_this", "It isn't ready to breed yet, and it eats %s. Feed it to get it ready", held.getHoverName()));
            } else if (animal.isFood(held)) {
                a.blocker("animal.wrong_food", T.t("animal.eats_not_ready", "It eats %s, but that only heals it or helps it grow. To get it ready to breed, feed it %s",
                        held.getHoverName(), breedFoodName(animal)));
            } else {
                a.blocker("animal.wrong_food", T.t("animal.wrong_food", "It doesn't eat %s, so that won't get it ready to breed", held.getHoverName()));
            }
        }
        return a.build();
    }

    /** Animals with a brain (goats, frogs, axolotls, camels...) use AnimalMakeLove instead of BreedGoal: they need to see each other. */
    private static boolean usesSight(Animal animal) {
        return animal.getBrain().checkMemory(MemoryModuleType.BREED_TARGET, MemoryStatus.REGISTERED);
    }

    /** BreedGoal looks within 8 blocks, NearestLivingEntitySensor within 16. */
    private static int range(Animal animal) {
        return usesSight(animal) ? 16 : 8;
    }

    /** Whether it would notice this ready partner. */
    private static boolean finds(Animal animal, Animal other) {
        return !usesSight(animal) || animal.level() instanceof ServerLevel level && Sensor.isEntityTargetable(level, animal, other);
    }

    private static List<Animal> partners(Animal animal, int range) {
        // BreedGoal: horses and donkeys look for any AbstractHorse (they make mules), others for their own kind.
        boolean crossBreeds = animal instanceof Horse || animal instanceof Donkey;
        return animal.level().getEntitiesOfClass(Animal.class, animal.getBoundingBox().inflate(range), other -> other != animal && other.isAlive()
                && (usesSight(animal) || animal.distanceTo(other) <= range)
                && (other.getClass() == animal.getClass() || (animal instanceof Llama && other instanceof Llama)
                        || (crossBreeds && (other instanceof Horse || other instanceof Donkey))));
    }

    /** Cat.canMate, unlike Wolf's, doesn't mind a sitting partner: a cat that stands walks over to it. */
    private static boolean standingCatPartner(Animal animal) {
        return animal instanceof Cat && animal.isInLove() && partners(animal, 8).stream()
                .anyMatch(other -> other instanceof Cat cat && !cat.isInSittingPose() && cat.canMate(animal));
    }

    /** PandaBreedGoal.canFindBamboo: bamboo up to 7 blocks away, at its feet or up to 2 blocks higher. */
    private static boolean bambooNear(Animal panda) {
        BlockPos at = panda.blockPosition();
        for (BlockPos pos : BlockPos.betweenClosed(at.offset(-7, 0, -7), at.offset(7, 2, 7))) {
            if (panda.level().getBlockState(pos).is(Blocks.BAMBOO)) return true;
        }
        return false;
    }

    /** Wolves and cats that are tame and hurt eat to heal first. */
    static boolean healsFirst(Animal animal, ItemStack held) {
        return animal instanceof TamableAnimal tamable && tamable.isTame()
                && (animal instanceof Wolf || animal instanceof Cat)
                && animal.isFood(held) && animal.getHealth() > 0 && animal.getHealth() < animal.getMaxHealth();
    }

    /**
     * Whether feeding this item gets an adult ready to breed. Horses, donkeys and mules eat many things but only
     * golden carrots and golden apples do it (AbstractHorse.handleEating); llamas need hay bales (Llama.handleEating).
     */
    static boolean readiesWith(Animal animal, ItemStack held) {
        if (animal instanceof Llama) return held.is(net.minecraft.world.item.Items.HAY_BLOCK);
        if (animal instanceof AbstractHorse && !(animal instanceof Camel)) {
            return held.is(net.minecraft.world.item.Items.GOLDEN_CARROT) || held.is(net.minecraft.world.item.Items.GOLDEN_APPLE)
                    || held.is(net.minecraft.world.item.Items.ENCHANTED_GOLDEN_APPLE);
        }
        return animal.isFood(held);
    }

    private static net.minecraft.network.chat.Component breedFoodName(Animal animal) {
        if (animal instanceof Llama) return T.t("animal.food_hay", "hay bales");
        return T.t("animal.food_golden", "golden carrots or golden apples");
    }

    static boolean isAnimal(Entity entity) {
        return entity instanceof Animal;
    }
}
