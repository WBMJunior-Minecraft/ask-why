package net.wbmjunior.askwhy.check;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.AttachedStemBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CactusBlock;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.block.MangrovePropaguleBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.SugarCaneBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.wbmjunior.askwhy.answer.Answer;
import net.wbmjunior.askwhy.answer.T;
import net.wbmjunior.askwhy.mixin.StemBlockAccessor;
import org.jspecify.annotations.Nullable;

/** Why a crop or plant isn't growing. Each rule names the vanilla method it mirrors. */
public final class PlantCheck implements Check {
    /** CropBlock, StemBlock, SaplingBlock, SweetBerryBushBlock: growth needs light 9 or more. */
    static final int GROW_LIGHT = 9;
    /** CropBlock.hasSufficientLight: below 8 a crop pops off when its neighbours change. */
    static final int SURVIVE_LIGHT = 8;
    /** Blocks in a 16x16x16 section, each random tick picks one of them. */
    static final double SECTION = 4096.0;

    @Override
    public String subject() {
        return "plants";
    }

    @Override
    public @Nullable Answer explain(ServerPlayer player, Target target) {
        if (!target.isBlock()) return null;
        ServerLevel level = player.level();
        BlockPos pos = target.pos();
        BlockState state = level.getBlockState(pos);
        Block block = state.getBlock();
        if (!(block instanceof CropBlock || block instanceof StemBlock || block instanceof AttachedStemBlock
                || block instanceof SaplingBlock || block instanceof SugarCaneBlock || block instanceof CactusBlock
                || block instanceof NetherWartBlock || block instanceof SweetBerryBushBlock || block instanceof CocoaBlock)) {
            return null;
        }
        Answer.Builder a = new Answer.Builder(block.getName());
        int tickSpeed = level.getGameRules().get(GameRules.RANDOM_TICK_SPEED);

        if (block instanceof AttachedStemBlock) {
            a.fine("plant.attached", T.t("plant.attached", "This stem already grew its fruit. It starts again once the fruit is harvested"));
            return a.build();
        }

        // Plants with nothing more to do.
        if (block instanceof CropBlock crop && crop.isMaxAge(state)) return grown(a);
        if (block instanceof NetherWartBlock && state.getValue(NetherWartBlock.AGE) >= 3) return grown(a);
        if (block instanceof SweetBerryBushBlock && state.getValue(SweetBerryBushBlock.AGE) >= 3) {
            a.fine("plant.grown", T.t("plant.berries", "Fully grown: use it to pick the berries"));
            return a.build();
        }
        if (block instanceof CocoaBlock && state.getValue(CocoaBlock.AGE) >= 2) return grown(a);
        if (hanging(state) && state.getValue(MangrovePropaguleBlock.AGE) >= MangrovePropaguleBlock.MAX_AGE) {
            a.fine("plant.grown", T.t("plant.propagule_ripe", "Fully grown. Break it and plant it to grow a mangrove"));
            return a.build();
        }

        if (tickSpeed <= 0) {
            a.blocker("plant.no_ticks", T.t("plant.no_ticks", "Nothing grows: the random tick speed game rule is 0"));
        }

        if (block instanceof CropBlock crop) {
            cropLight(level, pos, a, true);
            farmlandUnder(level, pos, a);
            growthChance(level, pos, block, a, tickSpeed, crop.getMaxAge() - crop.getAge(state));
        } else if (block instanceof StemBlock stem) {
            cropLight(level, pos, a, false);
            farmlandUnder(level, pos, a);
            int age = state.getValue(StemBlock.AGE);
            if (age < StemBlock.MAX_AGE) {
                growthChance(level, pos, block, a, tickSpeed, StemBlock.MAX_AGE - age);
            } else {
                fruitSpots(level, pos, ((StemBlockAccessor) stem).askwhy$fruitSupportBlocks(), a);
            }
        } else if (hanging(state)) {
            // MangrovePropaguleBlock.randomTick: a hanging one grows every time the game picks it.
            a.info("plant.propagule_light", T.t("plant.propagule_light", "Mangrove propagules ignore light"));
            if (tickSpeed > 0) averageTime(a, tickSpeed, 1.0, MangrovePropaguleBlock.MAX_AGE - state.getValue(MangrovePropaguleBlock.AGE));
        } else if (block instanceof SaplingBlock) {
            // SaplingBlock.randomTick: getMaxLocalRawBrightness(pos.above()) >= 9, then a 1 in 7 roll.
            // MangrovePropaguleBlock.randomTick skips the light.
            int light = level.getMaxLocalRawBrightness(pos.above());
            if (block instanceof MangrovePropaguleBlock) {
                a.info("plant.propagule_light", T.t("plant.propagule_light", "Mangrove propagules ignore light"));
            } else if (light < GROW_LIGHT) {
                a.blocker("plant.dark", T.t("plant.sapling_dark", "Too dark: light above it is %s right now, saplings need 9 (they also stop at night)", light));
            } else {
                a.fine("plant.light", T.t("plant.light_ok", "Light %s, enough to grow", light));
            }
            a.info("plant.sapling_stage", state.getValue(SaplingBlock.STAGE) == 0
                    ? T.t("plant.sapling_stage0", "Stage 1 of 2: its next growth step only readies it, the step after that tries to grow the tree")
                    : T.t("plant.sapling_stage1", "Stage 2 of 2: its next growth step tries to grow the tree"));
            a.info("plant.sapling_room", T.t("plant.sapling_room",
                    "The tree also needs room: blocks in the way (or too low a ceiling) make it fail without a sign. Big spruce, jungle and dark oak trees need 4 saplings in a square"));
            if (tickSpeed > 0) averageTime(a, tickSpeed, 1.0 / 7.0, 1);
        } else if (block instanceof SugarCaneBlock) {
            caneOrCactus(level, pos, block, a, true);
        } else if (block instanceof CactusBlock) {
            caneOrCactus(level, pos, block, a, false);
        } else if (block instanceof NetherWartBlock) {
            a.info("plant.wart", T.t("plant.wart", "Nether wart ignores light; it only needs soul sand"));
            if (tickSpeed > 0) averageTime(a, tickSpeed, 0.1, 3 - state.getValue(NetherWartBlock.AGE));
        } else if (block instanceof SweetBerryBushBlock) {
            int light = level.getRawBrightness(pos.above(), 0);
            if (light < GROW_LIGHT) {
                a.blocker("plant.dark", T.t("plant.berry_dark", "Too dark: light above it is %s, berry bushes need 9", light));
            } else {
                a.fine("plant.light", T.t("plant.light_ok", "Light %s, enough to grow", light));
            }
            if (tickSpeed > 0) averageTime(a, tickSpeed, 0.2, 3 - state.getValue(SweetBerryBushBlock.AGE));
        } else if (block instanceof CocoaBlock) {
            a.info("plant.cocoa", T.t("plant.cocoa", "Cocoa ignores light; it only needs its jungle log"));
            if (tickSpeed > 0) averageTime(a, tickSpeed, 0.2, 2 - state.getValue(CocoaBlock.AGE));
        }
        if (!BuiltInRegistries.BLOCK.getKey(block).getNamespace().equals("minecraft")) {
            a.info("plant.modded", T.t("plant.modded", "It's from another mod, which can add rules of its own. These are the game's usual ones"));
        }
        return a.build();
    }

    private static boolean hanging(BlockState state) {
        return state.getBlock() instanceof MangrovePropaguleBlock && state.getValue(MangrovePropaguleBlock.HANGING);
    }

    private static Answer grown(Answer.Builder a) {
        a.fine("plant.grown", T.t("plant.grown", "Fully grown: it won't grow any more"));
        return a.build();
    }

    /** CropBlock/StemBlock.randomTick: getRawBrightness(pos, 0) >= 9. Sky light counts at full strength, day or night. */
    private static void cropLight(ServerLevel level, BlockPos pos, Answer.Builder a, boolean canPopOff) {
        int light = level.getRawBrightness(pos, 0);
        int sky = level.getBrightness(LightLayer.SKY, pos);
        int lamp = level.getBrightness(LightLayer.BLOCK, pos);
        if (light < GROW_LIGHT) {
            a.blocker("plant.dark", T.t("plant.dark", "Too dark: light here is %s (sky %s, torches and lamps %s), it needs 9. A torch or open sky fixes it",
                    light, sky, lamp));
            if (canPopOff && light < SURVIVE_LIGHT) {
                a.info("plant.pops", T.t("plant.pops", "Below light 8 the crop also breaks off when a block next to it changes"));
            }
        } else {
            a.fine("plant.light", sky >= GROW_LIGHT
                    ? T.t("plant.light_sky", "Light %s from the sky, enough to grow day and night", light)
                    : T.t("plant.light_ok", "Light %s, enough to grow", light));
        }
    }

    private static void farmlandUnder(ServerLevel level, BlockPos pos, Answer.Builder a) {
        BlockState below = level.getBlockState(pos.below());
        if (below.getBlock() instanceof FarmlandBlock && below.hasProperty(FarmlandBlock.MOISTURE)) {
            if (below.getValue(FarmlandBlock.MOISTURE) > 0) {
                a.fine("plant.wet", T.t("plant.wet", "The farmland under it is wet"));
            } else {
                BlockState crop = level.getBlockState(pos);
                double slower = chancePerTick(crop, level, pos, true) / chancePerTick(crop, level, pos, false);
                a.slows("plant.dry", T.t("plant.dry", "The farmland under it is dry, so it grows about %s times slower than it would on wet farmland. Water within 4 blocks keeps it wet",
                        Math.round(slower * 10) / 10.0));
            }
        }
    }

    /**
     * CropBlock.getGrowthSpeed itself. Each loader fills this in, because the two have it with different
     * parameters: NeoForge's asks each block whether it works as wet farmland, so other mods' soil counts.
     */
    public interface GrowthSpeed {
        float of(BlockState crop, ServerLevel level, BlockPos pos);
    }

    public static GrowthSpeed game = (crop, level, pos) -> copiedSpeed(crop.getBlock(), level, pos, false);

    /**
     * How fast a crop grows here: each random tick it grows with chance 1 / (floor(25 / speed) + 1).
     * With {@code allWet}, as if all the farmland under and around it were wet, as water nearby would make it.
     */
    static float growthSpeed(BlockState crop, ServerLevel level, BlockPos pos, boolean allWet) {
        float now = game.of(crop, level, pos);
        if (!allWet) return now;
        return now * copiedSpeed(crop.getBlock(), level, pos, true) / copiedSpeed(crop.getBlock(), level, pos, false);
    }

    /** CropBlock.getGrowthSpeed written out, to work out how much wet farmland would help. */
    private static float copiedSpeed(Block type, ServerLevel level, BlockPos pos, boolean allWet) {
        float speed = 1.0F;
        BlockPos below = pos.below();
        for (int xx = -1; xx <= 1; xx++) {
            for (int zz = -1; zz <= 1; zz++) {
                float blockSpeed = 0.0F;
                BlockState blockState = level.getBlockState(below.offset(xx, 0, zz));
                if (blockState.is(BlockTags.GROWS_CROPS)) {
                    blockSpeed = 1.0F;
                    if (blockState.getValueOrElse(FarmlandBlock.MOISTURE, 0) > 0 || (allWet && blockState.getBlock() instanceof FarmlandBlock)) blockSpeed = 3.0F;
                }
                if (xx != 0 || zz != 0) blockSpeed /= 4.0F;
                speed += blockSpeed;
            }
        }
        boolean horizontal = level.getBlockState(pos.west()).is(type) || level.getBlockState(pos.east()).is(type);
        boolean vertical = level.getBlockState(pos.north()).is(type) || level.getBlockState(pos.south()).is(type);
        if (horizontal && vertical) {
            speed /= 2.0F;
        } else if (level.getBlockState(pos.west().north()).is(type) || level.getBlockState(pos.east().north()).is(type)
                || level.getBlockState(pos.east().south()).is(type) || level.getBlockState(pos.west().south()).is(type)) {
            speed /= 2.0F;
        }
        return speed;
    }

    static boolean crowded(Block type, ServerLevel level, BlockPos pos) {
        boolean horizontal = level.getBlockState(pos.west()).is(type) || level.getBlockState(pos.east()).is(type);
        boolean vertical = level.getBlockState(pos.north()).is(type) || level.getBlockState(pos.south()).is(type);
        if (horizontal && vertical) return true;
        return level.getBlockState(pos.west().north()).is(type) || level.getBlockState(pos.east().north()).is(type)
                || level.getBlockState(pos.east().south()).is(type) || level.getBlockState(pos.west().south()).is(type);
    }

    /**
     * The chance per random tick that the answer's growth times are based on, for plants that grow in steps,
     * or NaN for others (cane, cactus). The self-test compares it with the game's own randomTick.
     */
    public static double growChance(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        Block block = state.getBlock();
        if (hanging(state)) return 1.0;
        if (block instanceof SaplingBlock) return 1.0 / 7.0;
        if (block instanceof CropBlock || block instanceof StemBlock) return chancePerTick(level, pos);
        if (block instanceof NetherWartBlock) return 0.1;
        if (block instanceof SweetBerryBushBlock || block instanceof CocoaBlock) return 0.2;
        return Double.NaN;
    }

    /** The chance that one random tick grows the crop or stem at {@code pos} one step. */
    public static double chancePerTick(ServerLevel level, BlockPos pos) {
        return chancePerTick(level.getBlockState(pos), level, pos, false);
    }

    private static double chancePerTick(BlockState crop, ServerLevel level, BlockPos pos, boolean allWet) {
        Block block = crop.getBlock();
        double chance = 1.0 / ((int) (25.0F / growthSpeed(crop, level, pos, allWet)) + 1);
        // BeetrootBlock and TorchflowerCropBlock pass on only 2 of every 3 random ticks.
        if (block instanceof net.minecraft.world.level.block.BeetrootBlock
                || block instanceof net.minecraft.world.level.block.TorchflowerCropBlock) chance *= 2.0 / 3.0;
        return chance;
    }

    private static void growthChance(ServerLevel level, BlockPos pos, Block block, Answer.Builder a, int tickSpeed, int stagesLeft) {
        if (crowded(block, level, pos)) {
            a.slows("plant.crowded", T.t("plant.crowded",
                    "The same crop on a corner, or on both an east or west side and a north or south side, halves its speed. Single rows, or rows with a different crop or a gap between them, grow faster"));
        }
        double chance = chancePerTick(level, pos);
        if (tickSpeed > 0) averageTime(a, tickSpeed, chance, stagesLeft);
    }

    /** Average only: the game picks blocks at random, so a single plant can be much faster or slower. */
    private static void averageTime(Answer.Builder a, int tickSpeed, double chancePerTick, int stagesLeft) {
        double ticksPerRandomTick = SECTION / tickSpeed;
        double perStage = ticksPerRandomTick / chancePerTick;
        if (stagesLeft <= 0) return;
        a.info("plant.time", stagesLeft == 1
                ? T.t("plant.time1", "On average one more growth step takes about %s (%s chance each time the game picks this block)",
                        T.duration(Math.round(perStage)), T.percent(chancePerTick))
                : T.t("plant.time", "On average each growth step takes about %s, about %s for the %s steps left (%s chance each time the game picks this block)",
                        T.duration(Math.round(perStage)), T.duration(Math.round(perStage * stagesLeft)), stagesLeft, T.percent(chancePerTick)));
    }

    /** StemBlock.randomTick at full age: a random side must be air with a fruit-supporting block under it. */
    private static void fruitSpots(ServerLevel level, BlockPos pos, net.minecraft.tags.TagKey<Block> support, Answer.Builder a) {
        int free = 0;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos side = pos.relative(d);
            if (level.getBlockState(side).isAir() && level.getBlockState(side.below()).is(support)) {
                free++;
                a.point(side);
            }
        }
        if (free == 0) {
            a.blocker("plant.no_fruit_spot", T.t("plant.no_fruit_spot",
                    "Fully grown, but there's nowhere for the fruit: it needs an empty space beside the stem with dirt, grass, farmland or similar under it"));
        } else {
            a.fine("plant.fruit_spots", T.t("plant.fruit_spots", "Fully grown, with %s of 4 sides free for the fruit (marked)", free));
            a.info("plant.fruit_try", T.t("plant.fruit_try", "Each growth try picks one side at random, so fewer free sides means a slower fruit"));
        }
    }

    /** SugarCaneBlock / CactusBlock.randomTick and canSurvive. */
    private static void caneOrCactus(ServerLevel level, BlockPos pos, Block block, Answer.Builder a, boolean cane) {
        BlockPos top = pos;
        while (level.getBlockState(top.above()).is(block)) top = top.above();
        BlockPos bottom = pos;
        while (level.getBlockState(bottom.below()).is(block)) bottom = bottom.below();
        int height = top.getY() - bottom.getY() + 1;
        Component name = block.getName();
        if (height >= 3) {
            a.fine("plant.max_height", T.t("plant.max_height", "Already 3 tall, the most %s grows on its own. Break the top to let it grow again", name));
            return;
        }
        if (!level.isEmptyBlock(top.above())) {
            a.blocker("plant.no_room", T.t("plant.no_room", "%s above it is in the way", level.getBlockState(top.above()).getBlock().getName()));
            a.point(top.above());
        } else {
            a.fine("plant.room", T.t("plant.room", "Room to grow up"));
        }
        if (cane) {
            BlockPos under = bottom.below();
            boolean water = false;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                if (level.getFluidState(under.relative(d)).is(FluidTags.SUPPORTS_SUGAR_CANE_ADJACENTLY)
                        || level.getBlockState(under.relative(d)).is(BlockTags.SUPPORTS_SUGAR_CANE_ADJACENTLY)) water = true;
            }
            a.info("plant.cane_water", water
                    ? T.t("plant.cane_water", "Water next to its base keeps it alive")
                    : T.t("plant.cane_no_water", "It has no water next to its base, so it breaks the next time a block next to it changes"));
            a.info("plant.cane_light", T.t("plant.cane_light", "Sugar cane ignores light"));
        } else {
            a.info("plant.cactus", T.t("plant.cactus", "Cactus ignores light. Any solid block beside it breaks it"));
            a.info("plant.cactus_flower", T.t("plant.cactus_flower", "Now and then it grows a flower on top. That stops it until you break the flower"));
        }
        // Both grow one block after 16 random ticks on the top block.
        int tickSpeed = level.getGameRules().get(GameRules.RANDOM_TICK_SPEED);
        if (tickSpeed > 0) {
            double perBlock = SECTION / tickSpeed * 16;
            a.info("plant.time", T.t("plant.cane_time", "On average it grows a block about every %s", T.duration(Math.round(perBlock))));
        }
    }
}
