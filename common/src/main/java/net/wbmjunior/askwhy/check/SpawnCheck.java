package net.wbmjunior.askwhy.check;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.phys.Vec3;
import net.wbmjunior.askwhy.answer.Answer;
import net.wbmjunior.askwhy.compat.Mc;
import net.wbmjunior.askwhy.answer.T;
import net.wbmjunior.askwhy.config.ServerConfig;
import org.jspecify.annotations.Nullable;

/**
 * Whether most monsters can spawn on the spot the player looks at. Uses a zombie as the stand-in,
 * because zombies, skeletons, creepers and most others share the same placement and light rules
 * (SpawnPlacementTypes.ON_GROUND and Monster.checkMonsterSpawnRules).
 */
public final class SpawnCheck implements Check {
    static final EntityType<?> STAND_IN = Mc.entityType("zombie");
    /** NaturalSpawner.isRightDistanceToPlayerAndSpawnPoint: 24 blocks (576 = 24 squared). */
    static final double NO_SPAWN_RADIUS = 24.0;
    /** The most the sky can darken at night (Level.skyDarken reaches 11). */
    static final int NIGHT_DARKEN = 11;

    @Override
    public String subject() {
        return "spawning";
    }

    @Override
    public @Nullable Answer explain(ServerPlayer player, Target target) {
        if (!target.isBlock()) return null;
        ServerLevel level = player.serverLevel();
        BlockPos looked = target.pos();
        BlockState lookedState = level.getBlockState(looked);
        if (lookedState.isAir()) return null;
        // Looking at something thin on the floor (carpet, snow layer, grass): ask about its own space.
        boolean thin = lookedState.getCollisionShape(level, looked).isEmpty()
                || lookedState.getCollisionShape(level, looked).max(Direction.Axis.Y) < 0.5;
        if (!thin && target.face() != Direction.UP) return null;
        BlockPos spot = thin ? looked : looked.above();
        BlockPos floor = spot.below();
        return explainSpot(level, player, spot, floor);
    }

    public static Answer explainSpot(ServerLevel level, ServerPlayer player, BlockPos spot, BlockPos floor) {
        BlockState floorState = level.getBlockState(floor);
        Answer.Builder a = new Answer.Builder(T.t("spawn.title", "Monster spawning on %s", floorState.getBlock().getName()));

        if (level.getDifficulty() == Difficulty.PEACEFUL) {
            a.blocker("spawn.peaceful", T.t("spawn.peaceful", "The game is on Peaceful, so no monsters spawn anywhere"));
        }
        if (!Mc.spawnRuleOn(level)) {
            a.blocker("spawn.rule_off", T.t("spawn.rule_off", "Monster spawning is turned off by a game rule"));
        } else if (!Mc.serverSpawnsMonsters(level)) {
            a.blocker("spawn.rule_off", T.t("spawn.server_off", "Monster spawning is turned off in this server's settings (spawn-monsters)"));
        }
        if (Mc.noMonsterSpawns(level, spot)) {
            a.blocker("spawn.biome", T.t("spawn.biome", "This biome has no monster spawns"));
        }

        // SpawnPlacementTypes.ON_GROUND.isSpawnPositionOk, part by part.
        if (!level.getWorldBorder().isWithinBounds(spot)) {
            a.blocker("spawn.border", T.t("spawn.border", "This spot is outside the world border"));
        }
        if (!floorState.isValidSpawn(level, floor, STAND_IN)) {
            a.blocker("spawn.floor", T.t("spawn.floor", "Monsters can't spawn on %s. Glass, leaves, slabs on the bottom half, ice and the like stop spawns",
                    floorState.getBlock().getName()));
        } else {
            a.fine("spawn.floor_ok", T.t("spawn.floor_ok", "Monsters can stand on %s", floorState.getBlock().getName()));
        }
        BlockPos blocked = !emptyEnough(level, spot) ? spot : !emptyEnough(level, spot.above()) ? spot.above() : null;
        if (blocked != null) {
            BlockState in = level.getBlockState(blocked);
            a.blocker("spawn.room", in.isAir() || !level.getFluidState(blocked).isEmpty()
                    ? T.t("spawn.room_fluid", "Not enough room: there's liquid in the 2 blocks of space a monster needs")
                    : T.t("spawn.room", "Not enough room: %s is in the 2 blocks of space a monster needs. Buttons, rails, carpets on rails, and full blocks all stop spawns",
                            in.getBlock().getName()));
            a.point(blocked);
        } else {
            a.fine("spawn.room_ok", T.t("spawn.room_ok", "There's room: 2 clear blocks above the floor"));
        }

        light(level, spot, a);

        // NaturalSpawner.isRightDistanceToPlayerAndSpawnPoint
        Vec3 center = new Vec3(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5);
        if (player.position().distanceTo(center) <= NO_SPAWN_RADIUS) {
            a.info("spawn.near_you", T.t("spawn.near_you", "You're within 24 blocks. Monsters never spawn that close to a player, so this spot only works while you're farther away"));
        }
        // On 1.21.1 the game checks the world spawn point's coordinates in every dimension, not only its own.
        if (level.getSharedSpawnPos().closerToCenterThan(center, NO_SPAWN_RADIUS)) {
            a.blocker("spawn.near_spawn", level.dimension() == Level.OVERWORLD
                    ? T.t("spawn.near_spawn", "This is within 24 blocks of the world spawn point, where monsters never spawn naturally")
                    : T.t("spawn.near_spawn_other", "This is within 24 blocks of the world spawn point's coordinates. Monsters never spawn naturally there, in any dimension"));
        }

        if (ServerConfig.showSlimeChunks) {
            ChunkPos chunk = new ChunkPos(spot);
            boolean slimeChunk = WorldgenRandom.seedSlimeChunk(chunk.x, chunk.z, level.getSeed(), 987234911L).nextInt(10) == 0;
            if (slimeChunk && spot.getY() < 40) {
                a.info("spawn.slime_chunk", T.t("spawn.slime_chunk", "This is a slime chunk: below height 40, slimes can spawn here in any light"));
            }
        }
        a.info("spawn.stand_in", T.t("spawn.stand_in", "These are the rules for zombies, skeletons, creepers and most other monsters"));
        return a.build();
    }

    private static boolean emptyEnough(ServerLevel level, BlockPos pos) {
        return NaturalSpawner.isValidEmptySpawnBlock(level, pos, level.getBlockState(pos), level.getFluidState(pos), STAND_IN);
    }

    /** Monster.isDarkEnoughToSpawn, explained. It rolls twice; Ask Why works out the chance instead of rolling. */
    private static void light(ServerLevel level, BlockPos spot, Answer.Builder a) {
        DimensionType dim = level.dimensionType();
        int blockLimit = dim.monsterSpawnBlockLightLimit();
        int blockLight = level.getBrightness(LightLayer.BLOCK, spot);
        int sky = level.getBrightness(LightLayer.SKY, spot);
        if (blockLimit < 15 && blockLight > blockLimit) {
            a.blocker("spawn.block_light", T.t("spawn.block_light",
                    "Too much light from torches, lamps and the like: %s here, monsters need %s or less in this dimension", blockLight, blockLimit));
            return;
        }
        a.fine("spawn.block_light_ok", T.t("spawn.block_light_ok", "Block light %s, low enough", blockLight));

        IntProvider test = dim.monsterSpawnLightTest();
        int now = level.isThundering() ? level.getMaxLocalRawBrightness(spot, 10) : level.getMaxLocalRawBrightness(spot);
        double skyPass = skyPass(sky);
        double testPass = chanceAtMost(test, now);
        if (testPass <= 0) {
            int atNight = Math.max(blockLight, sky - NIGHT_DARKEN);
            a.blocker("spawn.too_bright", chanceAtMost(test, atNight) > 0
                    ? T.t("spawn.too_bright_day", "Too bright right now: light %s from the sky. It gets dark enough here at night", now)
                    : T.t("spawn.too_bright", "Too bright: light %s here, monsters need %s or less", now, test.getMaxValue()));
            return;
        }
        double chance = skyPass * testPass;
        a.fine("spawn.dark", T.t("spawn.dark", "Dark enough right now: about %s of spawn tries here pass the light check", T.percent(chance)));
        if (sky > 0) {
            a.slows("spawn.sky", T.t("spawn.sky", "Sky light %s reaches this spot, which cuts the chance. A roof makes it 100%%", sky));
        }
    }

    /** Monster.isDarkEnoughToSpawn's first roll: sky light must not be above nextInt(32). */
    static double skyPass(int sky) {
        return sky >= 32 ? 0 : (32.0 - sky) / 32.0;
    }

    /** The chance that a spawn try at {@code spot} passes the light check, as the answer works it out. */
    public static double lightPassChance(ServerLevel level, BlockPos spot) {
        DimensionType dim = level.dimensionType();
        int blockLimit = dim.monsterSpawnBlockLightLimit();
        if (blockLimit < 15 && level.getBrightness(LightLayer.BLOCK, spot) > blockLimit) return 0;
        int now = level.isThundering() ? level.getMaxLocalRawBrightness(spot, 10) : level.getMaxLocalRawBrightness(spot);
        return skyPass(level.getBrightness(LightLayer.SKY, spot)) * chanceAtMost(dim.monsterSpawnLightTest(), now);
    }

    /** Chance that {@code value <= provider.sample(random)}. Exact for uniform and constant values, sampled otherwise. */
    static double chanceAtMost(IntProvider provider, int value) {
        int min = provider.getMinValue();
        int max = provider.getMaxValue();
        if (value <= min) return 1.0;
        if (value > max) return 0.0;
        if (provider instanceof UniformInt) return (max - value + 1.0) / (max - min + 1.0);
        RandomSource random = RandomSource.create(42L);
        int pass = 0;
        int samples = 4096;
        for (int i = 0; i < samples; i++) if (value <= provider.sample(random)) pass++;
        return pass / (double) samples;
    }
}
