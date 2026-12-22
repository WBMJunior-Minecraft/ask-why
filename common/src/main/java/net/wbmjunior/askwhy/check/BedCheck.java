package net.wbmjunior.askwhy.check;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.util.Mth;
import net.minecraft.world.attribute.BedRule;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.wbmjunior.askwhy.answer.Answer;
import net.wbmjunior.askwhy.answer.T;
import net.wbmjunior.askwhy.compat.Mc;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * Why the player can't sleep. Follows AbstractBedBlock.useWithoutItem and ServerPlayer.startSleepInBed
 * in the same order, but lists every reason instead of stopping at the first.
 */
public final class BedCheck implements Check {
    /** ServerPlayer.startSleepInBed: monsters within 8 blocks across and 5 up or down of the bed's head. */
    static final double MONSTER_H = 8.0;
    static final double MONSTER_V = 5.0;
    /** PhantomSpawner: phantoms can appear once TIME_SINCE_REST reaches 72000 ticks (3 days). */
    static final int PHANTOM_TICKS = 72000;

    @Override
    public String subject() {
        return "bed";
    }

    @Override
    public @Nullable Answer explain(ServerPlayer player, Target target) {
        if (!target.isBlock()) return null;
        ServerLevel level = player.level();
        BlockPos pos = target.pos();
        BlockState state = level.getBlockState(pos);
        if (!Mc.isBed(state)) return null;
        Block bed = state.getBlock();

        Answer.Builder a = new Answer.Builder(state.getBlock().getName());
        BedPart part = state.getValue(BlockStateProperties.BED_PART);
        Direction facing = state.getValue(HorizontalDirectionalBlock.FACING);
        Direction toOther = part == BedPart.FOOT ? facing : facing.getOpposite();
        BlockState other = level.getBlockState(pos.relative(toOther));
        if (!other.is(bed) || other.getValue(BlockStateProperties.BED_PART) == part) {
            a.blocker("bed.half", T.t("bed.half", "This is only half a bed; the other half is missing"));
            return a.build();
        }
        BlockPos head = part == BedPart.HEAD ? pos : pos.relative(facing);
        BlockState headState = level.getBlockState(head);
        BedRule rule = Mc.bedRule(state, level, head);

        if (Mc.bedExplodes(rule)) {
            a.blocker("bed.explodes", T.t("bed.explodes", "Beds explode in this dimension. Don't sleep here!"));
            return a.build();
        }

        // AbstractBedBlock.useWithoutItem stops at a bed someone else is in, and ServerPlayer.startSleepInBed
        // stops at the range and space checks, all before it sets the spawn point.
        boolean canUse = true;
        if (headState.getValue(BlockStateProperties.OCCUPIED)) {
            List<Villager> sleepers = level.getEntitiesOfClass(Villager.class, new AABB(head), LivingEntity::isSleeping);
            if (!sleepers.isEmpty()) {
                a.slows("bed.villager", T.t("bed.villager", "A villager is sleeping here; using the bed wakes it up"));
                a.glow(sleepers.get(0).getId());
            } else {
                a.blocker("bed.occupied", T.t("bed.occupied", "Someone is already sleeping in this bed"));
                canUse = false;
            }
        }

        // ServerPlayer.isReachableBedBlock, checked for both halves.
        Vec3 headCenter = Vec3.atBottomCenterOf(head);
        Vec3 footCenter = Vec3.atBottomCenterOf(head.relative(facing.getOpposite()));
        if (!reachable(player, headCenter) && !reachable(player, footCenter)) {
            a.blocker("bed.too_far", T.t("bed.too_far",
                    "You're too far away: stand within 3 blocks of the bed, and no more than 2 above or below it"));
            canUse = false;
        } else {
            a.fine("bed.close", T.t("bed.close", "You're close enough"));
        }

        // ServerPlayer.bedBlocked: the spaces above both halves must not suffocate the player.
        BlockPos aboveHead = head.above();
        BlockPos aboveFoot = aboveHead.relative(facing.getOpposite());
        BlockPos blocking = suffocates(level, aboveHead) ? aboveHead : suffocates(level, aboveFoot) ? aboveFoot : null;
        if (blocking != null) {
            a.blocker("bed.obstructed", T.t("bed.obstructed", "%s on top of the bed is in the way; the space above it must be clear",
                    level.getBlockState(blocking).getBlock().getName()));
            a.point(blocking);
            canUse = false;
        }

        if (rule.canSetSpawn(level) && canUse) {
            a.info("bed.spawn", T.t("bed.spawn", "Using this bed sets your spawn point here, even when you can't sleep"));
        } else if (rule.canSetSpawn(level)) {
            a.info("bed.spawn_later", T.t("bed.spawn_later", "Once you can use this bed, it sets your spawn point here, even when you can't sleep"));
        } else {
            a.info("bed.no_spawn", T.t("bed.no_spawn", "This bed can't set your spawn point here"));
        }

        if (Mc.bedBreaksOnLeave(rule)) {
            a.info("bed.breaks_on_leave", T.t("bed.breaks_on_leave", "This bed breaks when you get up from it"));
        }

        if (!rule.canSleep(level)) {
            if (rule.canSleep() == BedRule.Rule.WHEN_DARK) {
                a.blocker("bed.daytime", T.t("bed.daytime", "You can only sleep at night or during a thunderstorm"));
            } else {
                a.blocker("bed.never", T.t("bed.never", "You can't sleep in this dimension"));
            }
        } else {
            a.fine("bed.dark", T.t("bed.dark", "It's dark enough to sleep"));
        }

        if (player.isCreative()) {
            a.info("bed.creative", T.t("bed.creative", "In creative mode, monsters don't stop you sleeping"));
        } else {
            AABB box = new AABB(headCenter.x - MONSTER_H, headCenter.y - MONSTER_V, headCenter.z - MONSTER_H,
                    headCenter.x + MONSTER_H, headCenter.y + MONSTER_V, headCenter.z + MONSTER_H);
            List<Monster> monsters = level.getEntitiesOfClass(Monster.class, box, m -> m.isPreventingPlayerRest(level, player));
            if (!monsters.isEmpty()) {
                a.blocker("bed.monsters", monsters.size() == 1
                        ? T.t("bed.monster", "A monster is nearby: %s (it's glowing). Monsters within 8 blocks across and 5 up or down keep you awake, even behind walls",
                                monsters.get(0).getName())
                        : T.t("bed.monsters", "%s monsters are nearby (they're glowing). Monsters within 8 blocks across and 5 up or down keep you awake, even behind walls",
                                monsters.size()));
                monsters.stream().limit(32).forEach(m -> a.glow(m.getId()));
            } else {
                a.fine("bed.safe", T.t("bed.safe", "No monsters nearby"));
            }
        }

        // ServerLevel/SleepStatus: how many players must sleep to skip the night.
        List<ServerPlayer> players = level.players();
        int active = (int) players.stream().filter(p -> !p.isSpectator()).count();
        if (active > 1) {
            int percent = level.getGameRules().get(GameRules.PLAYERS_SLEEPING_PERCENTAGE);
            int needed = Math.max(1, Mth.ceil(active * percent / 100.0F));
            int sleeping = (int) players.stream().filter(p -> !p.isSpectator() && p.isSleeping()).count();
            a.info("bed.players", T.t("bed.players", "To skip the night, %s of the %s players here must sleep (%s are asleep now)",
                    needed, active, sleeping));
        }

        int sinceRest = player.getStats().getValue(Stats.CUSTOM.get(Stats.TIME_SINCE_REST));
        // PhantomSpawner only runs while monsters spawn, with the spawn_phantoms rule on, and not on Peaceful.
        boolean phantomsOn = level.isSpawningMonsters() && level.getGameRules().get(GameRules.SPAWN_PHANTOMS)
                && level.getDifficulty() != net.minecraft.world.Difficulty.PEACEFUL;
        if (sinceRest >= PHANTOM_TICKS && phantomsOn) {
            a.info("bed.phantoms", T.t("bed.phantoms", "You haven't slept in %s days, so phantoms can come for you at night",
                    sinceRest / 24000));
        }
        return a.build();
    }

    /** ServerPlayer.isReachableBedBlock. */
    static boolean reachable(ServerPlayer player, Vec3 bedBlockCenter) {
        return Math.abs(player.getX() - bedBlockCenter.x()) <= 3.0
                && Math.abs(player.getY() - bedBlockCenter.y()) <= 2.0
                && Math.abs(player.getZ() - bedBlockCenter.z()) <= 3.0;
    }

    /** Player.freeAt, inverted. */
    static boolean suffocates(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).isSuffocating(level, pos);
    }
}
