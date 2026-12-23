package net.wbmjunior.askwhy.check;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.camel.CamelHusk;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.animal.parrot.Parrot;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.item.ItemStack;
import net.wbmjunior.askwhy.answer.Answer;
import net.wbmjunior.askwhy.answer.T;
import org.jspecify.annotations.Nullable;

import java.util.List;

/** Why an animal won't breed or grow up. Follows Animal, AgeableMob, BreedGoal and the per-animal canMate rules. */
public final class AnimalCheck implements Check {
    /** BreedGoal looks for a partner within 8 blocks. */
    static final double PARTNER_RANGE = 8.0;

    @Override
    public String subject() {
        return "animals";
    }

    @Override
    public @Nullable Answer explain(ServerPlayer player, Target target) {
        if (!(target.entity() instanceof Animal animal)) return null;
        Answer.Builder a = new Answer.Builder(animal.getDisplayName());

        // These never breed: their canMate is always false, or nothing gets them ready (PolarBear.isFood is false).
        if (animal instanceof Parrot || animal instanceof CamelHusk || animal instanceof net.minecraft.world.entity.animal.equine.SkeletonHorse
                || animal instanceof net.minecraft.world.entity.animal.equine.ZombieHorse || animal instanceof net.minecraft.world.entity.animal.equine.Mule
                || animal instanceof net.minecraft.world.entity.animal.polarbear.PolarBear) {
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
        if (animal instanceof TamableAnimal tamable && (animal instanceof Wolf || tamable instanceof net.minecraft.world.entity.animal.feline.Cat)) {
            if (!tamable.isTame()) {
                a.blocker("animal.untamed", T.t("animal.untamed", "It has to be tamed before it can breed"));
                tameOk = false;
            } else if (tamable.isInSittingPose()) {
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
            // BreedGoal: horses and donkeys look for any AbstractHorse (they make mules), others for their own
            // class. A trader llama is a Llama too, so a llama walks to one and they breed.
            boolean crossBreeds = animal instanceof net.minecraft.world.entity.animal.equine.Horse
                    || animal instanceof net.minecraft.world.entity.animal.equine.Donkey;
            List<? extends Animal> nearby = animal.level().getEntitiesOfClass(Animal.class,
                    animal.getBoundingBox().inflate(PARTNER_RANGE), other -> other != animal && other.isAlive()
                            && (other.getClass() == animal.getClass()
                                || (animal instanceof net.minecraft.world.entity.animal.equine.Llama
                                    && other instanceof net.minecraft.world.entity.animal.equine.Llama)
                                || (crossBreeds
                                    && (other instanceof net.minecraft.world.entity.animal.equine.Horse
                                        || other instanceof net.minecraft.world.entity.animal.equine.Donkey))));
            // It walks to one it can mate with; if only a mismatched one is ready, say that one can't.
            Animal partner = null;
            for (Animal other : nearby) {
                if (other.isInLove() && animal.canMate(other)) {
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
                    a.blocker("animal.no_partner_none", T.t("animal.no_partner_none", "No other animal of its kind is within 8 blocks"));
                } else {
                    a.blocker("animal.no_partner", T.t("animal.no_partner", "None of the %s like it within 8 blocks is ready too. Feed one of them", nearby.size()));
                }
                for (Animal other : nearby) a.glow(other.getId());
            } else if (!animal.canMate(partner)) {
                a.glow(partner.getId());
                a.blocker("animal.partner_cant", T.t("animal.partner_cant", "The partner that's ready can't breed with it. Check the glowing one with Ask Why too"));
            } else {
                a.glow(partner.getId());
                a.fine("animal.partner", T.t("animal.partner", "A partner is ready nearby. If they don't meet, something is in the way"));
            }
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

    /** Wolves and cats that are tame and hurt eat to heal first. */
    static boolean healsFirst(Animal animal, ItemStack held) {
        return animal instanceof TamableAnimal tamable && tamable.isTame()
                && (animal instanceof Wolf || animal instanceof net.minecraft.world.entity.animal.feline.Cat)
                && animal.isFood(held) && animal.getHealth() > 0 && animal.getHealth() < animal.getMaxHealth();
    }

    /**
     * Whether feeding this item gets an adult ready to breed. Horses, donkeys and mules eat many things but only
     * golden carrots and golden apples do it (AbstractHorse.handleEating); llamas need hay bales (Llama.handleEating).
     */
    static boolean readiesWith(Animal animal, ItemStack held) {
        if (animal instanceof net.minecraft.world.entity.animal.equine.Llama) return held.is(net.minecraft.world.item.Items.HAY_BLOCK);
        if (animal instanceof AbstractHorse && !(animal instanceof net.minecraft.world.entity.animal.camel.Camel)) {
            return held.is(net.minecraft.world.item.Items.GOLDEN_CARROT) || held.is(net.minecraft.world.item.Items.GOLDEN_APPLE)
                    || held.is(net.minecraft.world.item.Items.ENCHANTED_GOLDEN_APPLE);
        }
        return animal.isFood(held);
    }

    private static net.minecraft.network.chat.Component breedFoodName(Animal animal) {
        if (animal instanceof net.minecraft.world.entity.animal.equine.Llama) return T.t("animal.food_hay", "hay bales");
        return T.t("animal.food_golden", "golden carrots or golden apples");
    }

    static boolean isAnimal(Entity entity) {
        return entity instanceof Animal;
    }
}
