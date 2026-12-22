package net.wbmjunior.askwhy.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.attribute.BedRule;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.attribute.EnvironmentAttributes;

import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.ai.village.poi.PoiTypeIds;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractBedBlock;
import net.minecraft.world.level.block.RedstoneWireBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.item.DyeColor;

/**
 * The few game names that moved between 26.x versions. Each Minecraft version builds with one copy of this
 * class, from src/compat/mc26_1 to mc26_4.
 */
public final class Mc {
    private Mc() {}

    public static final ResourceKey<PoiType> HOME_POI = PoiTypeIds.HOME;

    public static boolean isBed(BlockState state) {
        return state.getBlock() instanceof AbstractBedBlock;
    }

    public static boolean isRedstoneWire(BlockState state) {
        return state.getBlock() instanceof RedstoneWireBlock;
    }

    /** Whether and when beds work here, for the bed at pos. */
    public static BedRule bedRule(BlockState bed, Level level, BlockPos pos) {
        return ((AbstractBedBlock) bed.getBlock()).getBedRule(level, pos);
    }

    /** Beds blow up when used here (the Nether and the End). */
    public static boolean bedExplodes(BedRule rule) {
        return rule.destroyOnUse();
    }

    /** A piston breaks this block instead of moving it. */
    public static boolean popsWhenPushed(BlockState state) {
        return state.getPistonPushReaction() == PushReaction.POPPED;
    }

    /** The biome at this spot has no monsters in its natural spawn list. */
    public static boolean noMonsterSpawns(ServerLevel level, BlockPos spot) {
        return level.environmentAttributes().getValue(EnvironmentAttributes.NATURAL_MOB_SPAWNS, spot).getMobsToSpawn(MobCategory.MONSTER).isEmpty();
    }

    /** A vanilla entity type by its id, such as "zombie". The class that lists them moved in 26.2. */
    public static EntityType<?> entityType(String id) {
        return BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace(id));
    }

    /** A red bed block, foot half, facing north. */
    public static BlockState redBed() {
        return Blocks.BED.pick(DyeColor.RED).defaultBlockState();
    }

    /** A straw bed's foot half, or null where there are no straw beds (they came in 26.3). */
    public static @org.jspecify.annotations.Nullable BlockState strawBed() {
        return Blocks.STRAW_BED.defaultBlockState();
    }

    /** The bed breaks when you get up from it (straw beds, from 26.3). */
    public static boolean bedBreaksOnLeave(BedRule rule) {
        return rule.destroyOnLeave();
    }
}
