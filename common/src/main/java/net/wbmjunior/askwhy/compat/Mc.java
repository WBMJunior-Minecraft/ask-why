package net.wbmjunior.askwhy.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;

/**
 * The game rules and names that 1.21.1 keeps in another place than 26.x, so the checks read nearly the
 * same as on the main branch.
 */
public final class Mc {
    private Mc() {}

    public static final ResourceKey<PoiType> HOME_POI = PoiTypes.HOME;

    public static boolean isBed(BlockState state) {
        return state.getBlock() instanceof BedBlock;
    }

    public static boolean isRedstoneWire(BlockState state) {
        return state.getBlock() instanceof RedStoneWireBlock;
    }

    /**
     * Whether and when beds work here. 1.21.1 keeps this in the dimension type: BedBlock.useWithoutItem
     * blows the bed up unless {@code bedWorks}, and ServerPlayer.startSleepInBed refuses, before it sets the
     * spawn point, unless the dimension is {@code natural}.
     */
    public static BedRule bedRule(BlockState bed, Level level, BlockPos pos) {
        return new BedRule(!level.dimensionType().bedWorks(), level.dimensionType().natural());
    }

    public record BedRule(boolean explodes, boolean natural) {
        public boolean canSetSpawn(Level level) {
            return natural;
        }

        /** The dimension allows sleep at all, whatever the time is. */
        public boolean canEverSleep() {
            return natural;
        }

        /** ServerPlayer.startSleepInBed asks Level.isDay, which counts storms as dark. */
        public boolean canSleep(Level level) {
            return natural && !level.isDay();
        }
    }

    /** Beds blow up when used here (the Nether and the End). */
    public static boolean bedExplodes(BedRule rule) {
        return rule.explodes();
    }

    /** A piston breaks this block instead of moving it. */
    public static boolean popsWhenPushed(BlockState state) {
        return state.getPistonPushReaction() == PushReaction.DESTROY;
    }

    /** The biome at this spot has no monsters in its natural spawn list. */
    public static boolean noMonsterSpawns(ServerLevel level, BlockPos spot) {
        return level.getBiome(spot).value().getMobSettings().getMobs(MobCategory.MONSTER).isEmpty();
    }

    /** The doMobSpawning game rule, which 1.21.1 uses for every natural spawn. */
    public static boolean spawnRuleOn(ServerLevel level) {
        return level.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING);
    }

    /** False when a dedicated server has spawn-monsters=false in server.properties. Peaceful doesn't count here. */
    public static boolean serverSpawnsMonsters(ServerLevel level) {
        return level.getDifficulty() == Difficulty.PEACEFUL || level.getServer().isSpawningMonsters();
    }

    /** PhantomSpawner runs only while monsters spawn, with the doInsomnia rule on. */
    public static boolean phantomsSpawn(ServerLevel level) {
        return level.getDifficulty() != Difficulty.PEACEFUL && spawnRuleOn(level) && serverSpawnsMonsters(level)
                && level.getGameRules().getBoolean(GameRules.RULE_DOINSOMNIA);
    }

    public static int randomTickSpeed(ServerLevel level) {
        return level.getGameRules().getInt(GameRules.RULE_RANDOMTICKING);
    }

    public static int sleepingPercentage(ServerLevel level) {
        return level.getGameRules().getInt(GameRules.RULE_PLAYERS_SLEEPING_PERCENTAGE);
    }

    /** StemBlock.randomTick: a melon or pumpkin grows onto farmland, or anything in the dirt tag. */
    public static boolean holdsFruit(BlockState state) {
        return state.is(Blocks.FARMLAND) || state.is(BlockTags.DIRT);
    }

    /** A vanilla entity type by its id, such as "zombie", or null where this version doesn't have it. */
    public static @org.jspecify.annotations.Nullable EntityType<?> entityType(String id) {
        return BuiltInRegistries.ENTITY_TYPE.getOptional(ResourceLocation.withDefaultNamespace(id)).orElse(null);
    }

    /** A red bed block, foot half, facing north. */
    public static BlockState redBed() {
        return Blocks.RED_BED.defaultBlockState();
    }
}
