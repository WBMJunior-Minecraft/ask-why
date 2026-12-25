package net.wbmjunior.askwhy;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.wbmjunior.askwhy.answer.Answer;
import net.wbmjunior.askwhy.answer.Line;
import net.wbmjunior.askwhy.check.PlantCheck;
import net.wbmjunior.askwhy.check.SpawnCheck;
import net.wbmjunior.askwhy.check.Target;
import net.wbmjunior.askwhy.compat.Mc;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Part of the self-test: builds many random scenes and checks Ask Why's answer against what the game
 * itself does there (its own random ticks, spawn rules, redstone updates, piston pushes and bed use).
 * The seed is fixed, so a failure shows up the same way every run.
 */
final class DiffTest {
    private DiffTest() {}

    /** Cells per batch, in an 8 x 8 grid, 9 blocks apart. */
    private static final int GRID = 8;
    private static final int STEP = 9;
    /** Random ticks or spawn tries per scene. */
    private static final int TRIES = 1500;
    /** Wait at least this long after building a batch, and until the light engine is idle. */
    private static final int SETTLE = 12;
    private static final int GIVE_UP = 400;

    private record Batch(String name, Consumer<BlockPos> build, Consumer<BlockPos> check, String time, int runs) {
        Batch(String name, Consumer<BlockPos> build, Consumer<BlockPos> check, String time) {
            this(name, build, check, time, 0);
        }
    }

    private static ServerLevel level;
    private static ServerPlayer player;
    private static BlockPos region;
    private static List<String> failures;
    private static RandomSource rng;
    private static final List<Batch> BATCHES = new ArrayList<>();
    private static int batch;
    private static int builtAt;
    private static int tick;
    private static int mismatches;
    private static int scenes;

    /** Keeps the test area loaded from the start, so it is ready when the comparisons begin. */
    static void preload(ServerLevel lvl, BlockPos origin) {
        for (int cx = origin.getX() >> 4; cx <= (origin.getX() + GRID * STEP + 8) >> 4; cx++)
            for (int cz = origin.getZ() >> 4; cz <= (origin.getZ() + GRID * STEP + 8) >> 4; cz++)
                lvl.setChunkForced(cx, cz, true);
    }

    static void start(ServerLevel lvl, ServerPlayer pl, BlockPos origin, List<String> out) {
        level = lvl;
        player = pl;
        failures = out;
        region = origin;
        rng = RandomSource.create(20261222L);
        for (int cx = region.getX() >> 4; cx <= (region.getX() + GRID * STEP) >> 4; cx++)
            for (int cz = region.getZ() >> 4; cz <= (region.getZ() + GRID * STEP) >> 4; cz++)
                level.setChunkForced(cx, cz, true);
        BATCHES.clear();
        PLACED.clear();
        ANIMAL_AT.clear();
        BATCHES.add(new Batch("plants", DiffTest::buildPlant, DiffTest::checkPlant, "noon"));
        BATCHES.add(new Batch("plants at night", DiffTest::buildPlant, DiffTest::checkPlant, "midnight"));
        BATCHES.add(new Batch("soil", DiffTest::buildSoil, DiffTest::checkSoil, "noon"));
        BATCHES.add(new Batch("spawn spots", DiffTest::buildSpawn, DiffTest::checkSpawn, "midnight"));
        BATCHES.add(new Batch("spawn spots by day", DiffTest::buildSpawn, DiffTest::checkSpawn, "noon"));
        BATCHES.add(new Batch("redstone parts", DiffTest::buildConsumer, DiffTest::checkConsumer, "noon"));
        BATCHES.add(new Batch("rail lines", DiffTest::buildRails, DiffTest::checkRails, "noon"));
        BATCHES.add(new Batch("pistons", DiffTest::buildPiston, DiffTest::checkPiston, "noon"));
        BATCHES.add(new Batch("beds by night", DiffTest::buildBed, DiffTest::checkBed, "midnight"));
        BATCHES.add(new Batch("beds by day", DiffTest::buildBed, DiffTest::checkBed, "noon"));
        BATCHES.add(new Batch("feeding animals", DiffTest::buildAnimal, DiffTest::checkAnimal, "noon"));
        BATCHES.add(new Batch("saplings", DiffTest::buildSapling, DiffTest::checkSapling, "noon"));
        BATCHES.add(new Batch("saplings at night", DiffTest::buildSapling, DiffTest::checkSapling, "midnight"));
        BATCHES.add(new Batch("cane and cactus", DiffTest::buildTall, DiffTest::checkTall, "noon"));
        MODDED_CROPS.clear();
        MODDED_SOIL.clear();
        for (Block block : net.minecraft.core.registries.BuiltInRegistries.BLOCK) {
            if (net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block).getNamespace().equals("minecraft")) continue;
            if (block instanceof net.minecraft.world.level.block.FarmBlock) MODDED_SOIL.add(block);
            if (block instanceof net.minecraft.world.level.block.CropBlock && !growsItsOwnWay(block)) MODDED_CROPS.add(block);
        }
        // Only when the test server runs with mods that add some, such as Farmer's Delight.
        if (!MODDED_SOIL.isEmpty() || !MODDED_CROPS.isEmpty()) {
            AskWhy.LOG.info("Self-test: soil {} and crops {} from other mods", MODDED_SOIL, MODDED_CROPS);
            BATCHES.add(new Batch("other mods' crops", DiffTest::buildModded, DiffTest::checkPlant, "noon"));
        }
        BATCHES.add(new Batch("villagers", DiffTest::buildVillager, DiffTest::checkVillager, "noon"));
        List<Batch> once = new ArrayList<>(BATCHES);
        for (int round = 2; round <= 3; round++) for (Batch b : once) BATCHES.add(new Batch(b.name + " " + round, b.build, b.check, b.time));
        PAIRS.clear();
        pairIndex = 0;
        for (int i = 0; i * PAIRS_PER_BATCH < PAIR_SPECS.size(); i++) {
            BATCHES.add(new Batch("breeding pairs " + (i + 1), DiffTest::buildPair, DiffTest::checkPair, "noon", 340));
        }
        BATCHES.add(new Batch("every block", c -> {}, DiffTest::checkEveryBlock, "noon"));
        BATCHES.add(new Batch("every mob", c -> {}, DiffTest::checkEveryMob, "noon"));
        batch = 0;
        tick = 0;
        builtAt = -1;
        waitUntil = -1;
    }

    private static int waitUntil;

    /** Runs one tick of the test. Returns true once every batch is checked. */
    static boolean tick() {
        tick++;
        if (batch >= BATCHES.size()) return true;
        Batch b = BATCHES.get(batch);
        if (builtAt < 0) {
            command("time set " + b.time);
            clear();
            mismatches = 0;
            scenes = 0;
            SEEN.clear();
            forEachCell(b.build);
            builtAt = tick;
            lastPrint = 0;
            printAt = tick;
            return false;
        }
        boolean lightIdle = !level.getChunkSource().getLightEngine().hasLightWork();
        if (tick < builtAt + SETTLE || (!lightIdle && tick < builtAt + GIVE_UP)) return false;
        // The light engine can report idle and still relight a chunk later (CI saw it), so also wait
        // until the light over the whole area has stayed the same for 5 ticks.
        if (tick < builtAt + GIVE_UP) {
            long now = lightPrint();
            if (now != lastPrint || tick < printAt + 5) {
                if (now != lastPrint) {
                    lastPrint = now;
                    printAt = tick;
                }
                return false;
            }
        }
        // Some scenes need the game to run on for a while: ask first, then see what happened.
        if (b.runs > 0 && waitUntil < 0) {
            forEachCell(DiffTest::askPair);
            waitUntil = tick + b.runs;
        }
        if (tick < waitUntil) return false;
        waitUntil = -1;
        forEachCell(c -> {
            scenes++;
            try {
                b.check.accept(c);
            } catch (Throwable t) {
                fail(b.name, c, "threw " + t + (PLACED.containsKey(c) ? " (" + PLACED.get(c) + " " + level.getBlockState(c.above()) + " / " + level.getBlockState(c.above(2)) + ")" : ""));
            }
        });
        AskWhy.LOG.info("Self-test compare {}: {} scenes, {} differ from the game {}", b.name, scenes, mismatches, SEEN);
        batch++;
        builtAt = -1;
        return batch >= BATCHES.size();
    }

    private static long lastPrint;
    private static int printAt;

    /** A fingerprint of the light over the test area, to tell when it has stopped changing. */
    private static long lightPrint() {
        long h = 17;
        int size = GRID * STEP + 8;
        for (int x = 0; x < size; x++) for (int z = 0; z < size; z++) for (int y = 1; y <= 3; y++) {
            BlockPos p = region.offset(x, y, z);
            h = h * 31 + level.getBrightness(net.minecraft.world.level.LightLayer.SKY, p) * 16L + level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, p);
        }
        return h;
    }

    private static void command(String cmd) {
        level.getServer().getCommands().performPrefixedCommand(level.getServer().createCommandSourceStack().withSuppressedOutput(), cmd);
    }

    private static void forEachCell(Consumer<BlockPos> action) {
        for (int i = 0; i < GRID; i++) for (int j = 0; j < GRID; j++) {
            action.accept(region.offset(4 + i * STEP, 0, 4 + j * STEP));
        }
    }

    private static void clear() {
        level.getEntitiesOfClass(Entity.class, new AABB(region).expandTowards(GRID * STEP + 8, 12, GRID * STEP + 8).inflate(4),
                e -> !(e instanceof net.minecraft.world.entity.player.Player)).forEach(Entity::discard);
        int size = GRID * STEP + 8;
        for (int x = 0; x < size; x++) for (int z = 0; z < size; z++) {
            for (int y = 1; y <= 8; y++) set(region.offset(x, y, z), Blocks.AIR.defaultBlockState(), 2 | 16);
            set(region.offset(x, 0, z), Blocks.STONE.defaultBlockState(), 2 | 16);
        }
    }

    private static void set(BlockPos pos, BlockState state, int flags) {
        level.setBlock(pos, state, flags);
    }

    /** What the scenes turned out to be, so the log shows the batch tried both sides of each rule. */
    private static final java.util.TreeMap<String, Integer> SEEN = new java.util.TreeMap<>();

    private static void saw(String what) {
        SEEN.merge(what, 1, Integer::sum);
    }

    private static void fail(String what, BlockPos cell, String detail) {
        mismatches++;
        if (mismatches <= 4) failures.add("compare " + what + " at " + cell.subtract(region).toShortString() + ": " + detail);
        AskWhy.LOG.warn("Self-test compare {} at {}: {}", what, cell, detail);
    }

    private static String codes(Answer a) {
        List<String> out = new ArrayList<>();
        for (Line l : a.lines()) out.add(l.code());
        return out.toString();
    }

    private static <T> T pick(List<T> list) {
        return list.get(rng.nextInt(list.size()));
    }

    // ---- light, shared by plants and spawn spots ----

    /** A roof of stone at a random height or none, and maybe a torch, so the light varies a lot between cells. */
    private static void randomLight(BlockPos c) {
        int roof = rng.nextInt(4);
        if (roof > 0) {
            int y = 2 + roof;
            int r = 1 + rng.nextInt(3);
            boolean walls = rng.nextBoolean();
            for (int x = -r - 1; x <= r + 1; x++) for (int z = -r - 1; z <= r + 1; z++) {
                boolean edge = Math.abs(x) == r + 1 || Math.abs(z) == r + 1;
                if (!edge) set(c.offset(x, y, z), Blocks.STONE.defaultBlockState(), 2);
                // Walls, with a gap now and then, so some cells are pitch dark and some dim.
                else if (walls && rng.nextInt(12) != 0) for (int wy = 1; wy <= y; wy++) set(c.offset(x, wy, z), Blocks.STONE.defaultBlockState(), 2);
            }
        }
        if (rng.nextInt(3) == 0) {
            BlockPos torch = c.offset(rng.nextInt(9) - 4, 1, rng.nextInt(9) - 4);
            if (torch.getX() != c.getX() || torch.getZ() != c.getZ()) set(torch, Blocks.TORCH.defaultBlockState(), 2);
        }
    }

    // ---- plants: answer's chance vs the game's own randomTick ----

    private static void buildPlant(BlockPos c) {
        BlockPos pos = c.above();
        int kind = rng.nextInt(10);
        if (kind <= 6) {
            Block crop = pick(List.of(Blocks.WHEAT, Blocks.CARROTS, Blocks.POTATOES, Blocks.BEETROOTS, Blocks.TORCHFLOWER_CROP,
                    Blocks.PUMPKIN_STEM, Blocks.MELON_STEM));
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
                BlockPos soil = c.offset(x, 0, z);
                int roll = rng.nextInt(10);
                BlockState s = x == 0 && z == 0 || roll < 7
                        ? Blocks.FARMLAND.defaultBlockState().setValue(BlockStateProperties.MOISTURE, rng.nextBoolean() ? 0 : 1 + rng.nextInt(7))
                        : roll < 9 ? Blocks.DIRT.defaultBlockState() : Blocks.STONE.defaultBlockState();
                set(soil, s, 2);
                if ((x != 0 || z != 0) && rng.nextInt(4) == 0) {
                    set(soil.above(), (rng.nextBoolean() ? crop : Blocks.WHEAT).defaultBlockState(), 2);
                }
            }
            BlockState state = crop.defaultBlockState();
            if (state.hasProperty(BlockStateProperties.AGE_7)) state = state.setValue(BlockStateProperties.AGE_7, rng.nextInt(7));
            else if (state.hasProperty(BlockStateProperties.AGE_3)) state = state.setValue(BlockStateProperties.AGE_3, rng.nextInt(3));
            else if (state.hasProperty(BlockStateProperties.AGE_1)) state = state.setValue(BlockStateProperties.AGE_1, 0);
            set(pos, state, 2);
        } else if (kind == 7) {
            set(c, Blocks.SOUL_SAND.defaultBlockState(), 2);
            set(pos, Blocks.NETHER_WART.defaultBlockState().setValue(BlockStateProperties.AGE_3, rng.nextInt(3)), 2);
        } else if (kind == 8) {
            set(c, Blocks.GRASS_BLOCK.defaultBlockState(), 2);
            set(pos, Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(BlockStateProperties.AGE_3, rng.nextInt(3)), 2);
        } else {
            set(pos.south(), Blocks.JUNGLE_LOG.defaultBlockState(), 2);
            set(pos, Blocks.COCOA.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH)
                    .setValue(BlockStateProperties.AGE_2, rng.nextInt(2)), 2);
        }
        randomLight(c);
    }

    private static final List<Block> MODDED_CROPS = new ArrayList<>();
    private static final List<Block> MODDED_SOIL = new ArrayList<>();

    /** A crop with random ticks of its own, such as tomatoes on a rope, can follow any rule. The answer says so. */
    private static boolean growsItsOwnWay(Block crop) {
        for (Class<?> type = crop.getClass(); type != net.minecraft.world.level.block.CropBlock.class; type = type.getSuperclass()) {
            for (var method : type.getDeclaredMethods()) {
                if (java.util.Arrays.equals(method.getParameterTypes(), new Class<?>[] {BlockState.class, ServerLevel.class, BlockPos.class, RandomSource.class})
                        && method.getName().equals("randomTick")) return true;
            }
        }
        return false;
    }

    /** Vanilla and other mods' crops on vanilla and other mods' farmland. */
    private static void buildModded(BlockPos c) {
        List<Block> soils = new ArrayList<>(MODDED_SOIL);
        soils.add(Blocks.FARMLAND);
        List<Block> crops = new ArrayList<>(MODDED_CROPS);
        crops.add(Blocks.WHEAT);
        crops.add(Blocks.BEETROOTS);
        set(c.below(), Blocks.STONE.defaultBlockState(), 2 | 16);
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
            BlockState soil = pick(soils).defaultBlockState();
            if (soil.hasProperty(BlockStateProperties.MOISTURE)) soil = soil.setValue(BlockStateProperties.MOISTURE, rng.nextBoolean() ? 0 : 7);
            set(c.offset(x, 0, z), soil, 2 | 16);
        }
        net.minecraft.world.level.block.CropBlock crop = (net.minecraft.world.level.block.CropBlock) pick(crops);
        set(c.above(), crop.getStateForAge(rng.nextInt(Math.max(1, crop.getMaxAge()))), 2 | 16);
    }

    private static void checkPlant(BlockPos c) {
        BlockPos pos = c.above();
        BlockState state = level.getBlockState(pos);
        Answer answer = AskWhy.explain(player, Target.block(pos, Direction.UP));
        // Dry farmland can turn back to dirt on its own while the batch settles, and the plant on it breaks.
        if (state.isAir()) {
            saw("broke");
            return;
        }
        // A stem that grew to full age while the batch settled makes fruit next, which the answer explains differently.
        if (state.getBlock() instanceof net.minecraft.world.level.block.StemBlock && state.getValue(BlockStateProperties.AGE_7) == 7) {
            saw("grown stem");
            return;
        }
        double chance = PlantCheck.growChance(level, pos);
        if (Double.isNaN(chance)) {
            fail("plants", c, "no chance for " + state);
            return;
        }
        double predicted = answer.blocked() || answer.has("plant.grown") ? 0 : chance;
        String lightBefore = lightAt(pos);
        int grew = 0;
        for (int i = 0; i < TRIES; i++) {
            set(pos, state, 2 | 16);
            state.randomTick(level, pos, rng);
            if (level.getBlockState(pos) != state) grew++;
        }
        set(pos, state, 2 | 16);
        if (!lightAt(pos).equals(lightBefore)) {
            saw("light moved");
            return;
        }
        saw(predicted > 0 ? "grows" : "stopped");
        if (!agrees(predicted, grew)) {
            fail("plants", c, state.getBlock().getName().getString() + " grew " + grew + " of " + TRIES + " random ticks, the answer expects "
                    + Math.round(predicted * TRIES) + " " + codes(answer) + " light " + lightBefore);
        }
    }

    // ---- soil: the rules 1.21.1 writes out in code where 26.x reads block tags ----

    private static void buildSoil(BlockPos c) {
        BlockPos pos = c.above();
        switch (rng.nextInt(3)) {
            case 0 -> {
                // A grown stem with different ground on each side.
                set(c, Blocks.FARMLAND.defaultBlockState().setValue(BlockStateProperties.MOISTURE, 7), 2 | 16);
                for (Direction d : Direction.Plane.HORIZONTAL) {
                    set(c.relative(d), pick(List.of(Blocks.STONE, Blocks.STONE, Blocks.SAND, Blocks.GRAVEL, Blocks.DIRT, Blocks.PODZOL, Blocks.MOSS_BLOCK,
                            Blocks.MUD, Blocks.CLAY, Blocks.DIRT_PATH, Blocks.FARMLAND, Blocks.NETHERRACK)).defaultBlockState(), 2 | 16);
                    if (rng.nextInt(4) == 0) set(pos.relative(d), pick(List.of(Blocks.STONE, Blocks.TORCH)).defaultBlockState(), 2 | 16);
                }
                set(pos, (rng.nextBoolean() ? Blocks.MELON_STEM : Blocks.PUMPKIN_STEM).defaultBlockState().setValue(BlockStateProperties.AGE_7, 7), 2 | 16);
            }
            case 1 -> {
                set(c, Blocks.DIRT.defaultBlockState(), 2 | 16);
                if (rng.nextBoolean()) {
                    set(c.relative(pick(List.of(Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST))),
                            pick(List.of(Blocks.WATER, Blocks.FROSTED_ICE, Blocks.ICE, Blocks.LAVA)).defaultBlockState(), 2 | 16);
                }
                set(pos, Blocks.SUGAR_CANE.defaultBlockState(), 2 | 16);
            }
            default -> {
                set(c, Blocks.FARMLAND.defaultBlockState(), 2 | 16);
                set(pos, pick(List.of(Blocks.STONE, Blocks.GLASS, Blocks.OAK_FENCE_GATE, Blocks.OAK_FENCE, Blocks.STONE_SLAB, Blocks.TORCH,
                        Blocks.MELON, Blocks.OAK_SIGN, Blocks.WHITE_CARPET)).defaultBlockState(), 2 | 16);
            }
        }
    }

    private static void checkSoil(BlockPos c) {
        BlockPos pos = c.above();
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof net.minecraft.world.level.block.StemBlock) {
            Answer answer = AskWhy.explain(player, Target.block(pos, Direction.UP));
            boolean fruited = false;
            for (int i = 0; i < TRIES && !fruited; i++) {
                state.randomTick(level, pos, rng);
                fruited = level.getBlockState(pos) != state;
            }
            saw(fruited ? "fruit" : "no fruit");
            if (fruited != (answer.has("plant.fruit_spots") && !answer.blocked())) {
                fail("soil", c, "the stem " + (fruited ? "made" : "never made") + " a fruit, the answer says " + codes(answer));
            }
        } else if (state.is(Blocks.SUGAR_CANE)) {
            boolean lives = state.canSurvive(level, pos);
            saw(lives ? "cane lives" : "cane breaks");
            boolean said = false;
            Answer answer = AskWhy.explain(player, Target.block(pos, Direction.UP));
            for (Line l : answer.lines()) if (l.code().equals("plant.cane_water") && l.text().getString().contains("keeps it alive")) said = true;
            if (said != lives) fail("soil", c, "sugar cane " + (lives ? "stays" : "breaks") + ", the answer says otherwise " + codes(answer));
        } else if (level.getBlockState(c).is(Blocks.FARMLAND)) {
            boolean covered = !level.getBlockState(c).canSurvive(level, c);
            saw(covered ? "covered" : "not covered");
            Answer answer = AskWhy.explain(player, Target.block(c, Direction.UP));
            if (answer.has("farmland.covered") != covered) {
                fail("soil", c, "farmland under " + state.getBlock().getName().getString() + (covered ? " turns" : " doesn't turn") + " to dirt, the answer says " + codes(answer));
            }
        } else {
            saw("changed while settling");
        }
    }

    /** True when {@code hits} out of TRIES fits a chance of {@code p} (within about 5 standard deviations). */
    private static boolean agrees(double p, int hits) {
        if (p <= 0) return hits == 0;
        double mean = p * TRIES;
        double sd = Math.sqrt(TRIES * p * (1 - p));
        return Math.abs(hits - mean) <= 5 * sd + 2;
    }

    // ---- spawn spots: answer's chance vs the game's spawn rules ----

    private static void buildSpawn(BlockPos c) {
        BlockState floor = pick(List.of(Blocks.STONE.defaultBlockState(), Blocks.STONE.defaultBlockState(), Blocks.GRASS_BLOCK.defaultBlockState(),
                Blocks.GLASS.defaultBlockState(), Blocks.STONE_SLAB.defaultBlockState(),
                Blocks.STONE_SLAB.defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE, SlabType.TOP),
                Blocks.OAK_LEAVES.defaultBlockState(), Blocks.ICE.defaultBlockState(), Blocks.SOUL_SAND.defaultBlockState(),
                Blocks.MAGMA_BLOCK.defaultBlockState()));
        set(c, floor, 2);
        int above = rng.nextInt(10);
        BlockState in = above < 6 ? Blocks.AIR.defaultBlockState()
                : pick(List.of(Blocks.MOSS_CARPET.defaultBlockState(), Blocks.RAIL.defaultBlockState(), Blocks.SNOW.defaultBlockState(),
                        Blocks.STONE_BUTTON.defaultBlockState().setValue(BlockStateProperties.ATTACH_FACE, AttachFace.FLOOR),
                        Blocks.WATER.defaultBlockState()));
        set(c.above(), in, 2);
        if (rng.nextInt(6) == 0) set(c.above(2), Blocks.STONE.defaultBlockState(), 2);
        randomLight(c);
    }

    private static void checkSpawn(BlockPos c) {
        if (level.getBlockState(c).isAir()) {
            saw("floor gone");
            return; // ice can melt beside a torch while the batch settles
        }
        Answer answer = AskWhy.explain(player, Target.block(c, Direction.UP));
        BlockPos spot = c.above();
        // The answer may ask about the thin block's own space, so use the spot it was about.
        BlockState floorState = level.getBlockState(c);
        boolean thin = floorState.getCollisionShape(level, c).isEmpty() || floorState.getCollisionShape(level, c).max(Direction.Axis.Y) < 0.5;
        if (thin) spot = c;
        boolean blocked = false;
        for (Line l : answer.lines()) {
            if (l.kind() == Line.Kind.BLOCKER && !l.code().equals("spawn.near_spawn") && !l.code().equals("spawn.biome")) blocked = true;
        }
        double predicted = blocked ? 0 : SpawnCheck.lightPassChance(level, spot);
        EntityType<?> zombie = Mc.entityType("zombie");
        String lightBefore = lightAt(spot);
        int pass = 0;
        for (int i = 0; i < TRIES; i++) {
            if (SpawnPlacements.isSpawnPositionOk(zombie, level, spot)
                    && SpawnPlacements.checkSpawnRules(zombie, level, MobSpawnType.NATURAL, spot, rng)) pass++;
        }
        // The light engine runs on its own thread; if it moved the light here meanwhile, this cell tells nothing.
        if (!lightAt(spot).equals(lightBefore)) {
            saw("light moved");
            return;
        }
        saw(predicted > 0 ? "can spawn" : "can't spawn");
        if (!agrees(predicted, pass)) {
            fail("spawn spots", c, "zombie rules pass " + pass + " of " + TRIES + " tries on " + floorState.getBlock().getName().getString()
                    + " under " + level.getBlockState(spot).getBlock().getName().getString() + ", the answer expects "
                    + Math.round(predicted * TRIES) + " " + codes(answer) + " light " + lightBefore);
        }
    }

    private static String lightAt(BlockPos spot) {
        return "sky " + level.getBrightness(net.minecraft.world.level.LightLayer.SKY, spot) + " block " + level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, spot)
                + " now " + level.getMaxLocalRawBrightness(spot) + (level.isThundering() ? " thunder" : "");
    }

    // ---- redstone parts: answer's powered/unpowered vs the game's own state after an update ----

    private static final List<Block> CONSUMERS = List.of(Blocks.REDSTONE_LAMP, Blocks.OAK_DOOR, Blocks.IRON_DOOR, Blocks.OAK_TRAPDOOR,
            Blocks.OAK_FENCE_GATE, Blocks.NOTE_BLOCK, Blocks.DISPENSER, Blocks.DROPPER, Blocks.POWERED_RAIL, Blocks.ACTIVATOR_RAIL);

    private static final java.util.Map<BlockPos, Block> PLACED = new java.util.HashMap<>();

    private static void buildConsumer(BlockPos c) {
        BlockPos pos = c.above();
        Block block = pick(CONSUMERS);
        PLACED.put(c, block);
        BlockState state = block.defaultBlockState();
        if (state.hasProperty(BlockStateProperties.FACING)) state = state.setValue(BlockStateProperties.FACING, pick(List.of(Direction.values())));
        if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) state = state.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH);
        if (state.hasProperty(BlockStateProperties.RAIL_SHAPE_STRAIGHT)) state = state.setValue(BlockStateProperties.RAIL_SHAPE_STRAIGHT, RailShape.NORTH_SOUTH);
        if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
            set(pos, state.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER), 2);
            set(pos.above(), state.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER), 2);
        } else {
            set(pos, state, 2);
        }
        int sources = rng.nextInt(4);
        for (int i = 0; i < sources; i++) {
            int r = rng.nextBoolean() ? 1 : 2;
            BlockPos at = c.offset(rng.nextInt(2 * r + 1) - r, 1 + rng.nextInt(3), rng.nextInt(2 * r + 1) - r);
            if (!level.getBlockState(at).isAir()) continue;
            int kind = rng.nextInt(4);
            if (kind == 0 || at.getY() > pos.getY()) {
                set(at, Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
            } else if (kind == 1) {
                set(at, Blocks.REDSTONE_TORCH.defaultBlockState(), 3);
            } else if (kind == 2) {
                set(at, Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR)
                        .setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH).setValue(LeverBlock.POWERED, true), 3);
            } else {
                // A redstone block with a dust beside it, so dust shapes get tried too.
                BlockPos dust = at;
                BlockPos feed = at.relative(pick(List.of(Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST)));
                if (!level.getBlockState(feed).isAir()) continue;
                set(feed, Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
                set(dust, Blocks.REDSTONE_WIRE.defaultBlockState(), 3);
                set(dust, Block.updateFromNeighbourShapes(level.getBlockState(dust), level, dust), 3);
            }
        }
    }

    private static boolean gameSaysPowered(BlockState s) {
        if (s.hasProperty(BlockStateProperties.TRIGGERED)) return s.getValue(BlockStateProperties.TRIGGERED);
        if (s.hasProperty(BlockStateProperties.POWERED)) return s.getValue(BlockStateProperties.POWERED);
        return s.getValue(BlockStateProperties.LIT);
    }

    private static void checkConsumer(BlockPos c) {
        BlockPos pos = c.above();
        // Dispensers and droppers only notice power through the space above when something next to them
        // changes; the answer says so. Give every part that nudge, then read what the game decided.
        level.neighborChanged(pos, Blocks.STONE, pos);
        if (level.getBlockState(pos).hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) level.neighborChanged(pos.above(), Blocks.STONE, pos.above());
        BlockState state = level.getBlockState(pos);
        if (state.isAir()) {
            fail("redstone parts", c, "the " + PLACED.get(c).getName().getString() + " placed here broke");
            return;
        }
        int parts = state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) ? 2 : 1;
        for (int part = 0; part < parts; part++) {
            BlockPos at = pos.above(part);
            BlockState here = level.getBlockState(at);
            boolean game = gameSaysPowered(here);
            saw(game ? "on" : "off");
            Answer answer = AskWhy.explain(player, Target.block(at, Direction.NORTH));
            boolean said = !answer.has("redstone.unpowered");
            if (said != game) {
                fail("redstone parts", c, here + " is " + (game ? "on" : "off") + " in the game, the answer says "
                        + (said ? "powered" : "unpowered") + " " + codes(answer));
                return;
            }
        }
    }

    // ---- rail lines: powered rails passing power along ----

    private static void buildRails(BlockPos c) {
        Block rail = rng.nextBoolean() ? Blocks.POWERED_RAIL : Blocks.ACTIVATOR_RAIL;
        int length = 1 + rng.nextInt(8);
        BlockState state = rail.defaultBlockState().setValue(BlockStateProperties.RAIL_SHAPE_STRAIGHT, RailShape.EAST_WEST);
        BlockPos start = c.offset(-4, 1, 0);
        for (int i = 0; i < length; i++) {
            BlockPos at = start.east(i);
            BlockState here = rng.nextInt(10) == 0 ? (rail == Blocks.POWERED_RAIL ? Blocks.ACTIVATOR_RAIL : Blocks.POWERED_RAIL).defaultBlockState()
                    .setValue(BlockStateProperties.RAIL_SHAPE_STRAIGHT, RailShape.EAST_WEST) : state;
            set(at, here, 3);
        }
        if (rng.nextInt(4) != 0) set(start.west(), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
        if (rng.nextInt(3) == 0) set(start.east(length), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
    }

    private static void checkRails(BlockPos c) {
        BlockPos start = c.offset(-4, 1, 0);
        for (int i = 0; i < 9; i++) {
            BlockPos at = start.east(i);
            BlockState s = level.getBlockState(at);
            if (!s.hasProperty(BlockStateProperties.POWERED)) break;
            boolean game = s.getValue(BlockStateProperties.POWERED);
            saw(game ? "on" : "off");
            Answer answer = AskWhy.explain(player, Target.block(at, Direction.UP));
            boolean said = !answer.has("redstone.unpowered");
            if (said != game) {
                fail("rail lines", c, "rail " + i + " is " + (game ? "on" : "off") + " in the game, the answer says " + (said ? "powered" : "unpowered") + " " + codes(answer));
                return;
            }
        }
    }

    // ---- pistons: a piston that stays in gets a named reason, one that moved gets none ----

    private static void buildPiston(BlockPos c) {
        BlockPos piston = c.offset(-3, 2, 0);
        set(piston, Blocks.PISTON.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.EAST), 2);
        List<BlockState> fill = List.of(Blocks.STONE.defaultBlockState(), Blocks.STONE.defaultBlockState(), Blocks.DIRT.defaultBlockState(),
                Blocks.SLIME_BLOCK.defaultBlockState(), Blocks.SLIME_BLOCK.defaultBlockState(), Blocks.HONEY_BLOCK.defaultBlockState(),
                Blocks.OBSIDIAN.defaultBlockState(), Blocks.GLASS.defaultBlockState(), Blocks.MOSS_CARPET.defaultBlockState());
        for (int x = 1; x <= 6; x++) for (int y = -1; y <= 1; y++) for (int z = -1; z <= 1; z++) {
            int chance = (y == 0 && z == 0) ? 7 : 3;
            if (rng.nextInt(10) < chance) set(piston.offset(x, y, z), pick(fill), 2);
        }
        set(piston.west(), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
    }

    private static void checkPiston(BlockPos c) {
        BlockPos piston = c.offset(-3, 2, 0);
        BlockState s = level.getBlockState(piston);
        if (!(s.getBlock() instanceof PistonBaseBlock)) return;
        boolean extended = s.getValue(PistonBaseBlock.EXTENDED);
        Answer answer = AskWhy.explain(player, Target.block(piston, Direction.UP));
        saw(extended ? "pushed" : answer.has("redstone.too_many") ? "too many" : "stuck");
        if (extended && answer.blocked()) {
            fail("pistons", c, "it pushed out in the game, the answer says " + codes(answer));
        } else if (!extended && !(answer.has("redstone.immovable") || answer.has("redstone.too_many"))) {
            fail("pistons", c, "it stayed in in the game, the answer gives no named reason " + codes(answer));
        }
    }

    // ---- beds: the answer's verdict vs really using the bed ----

    private static void buildBed(BlockPos c) {
        BlockPos foot = c.above();
        BlockState bed = Mc.redBed().setValue(HorizontalDirectionalBlock.FACING, Direction.EAST);
        set(foot, bed.setValue(BlockStateProperties.BED_PART, BedPart.FOOT), 3);
        set(foot.east(), bed.setValue(BlockStateProperties.BED_PART, BedPart.HEAD), 3);
        if (rng.nextInt(5) == 0) {
            BlockPos over = rng.nextBoolean() ? foot.above() : foot.east().above();
            set(over, pick(List.of(Blocks.STONE.defaultBlockState(), Blocks.STONE_SLAB.defaultBlockState(),
                    Blocks.STONE_SLAB.defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE, SlabType.TOP),
                    Blocks.MOSS_CARPET.defaultBlockState(), Blocks.GLASS.defaultBlockState())), 2);
        }
        if (rng.nextInt(4) == 0) {
            Entity creeper = Mc.entityType("creeper").create(level);
            if (creeper != null) {
                creeper.moveTo(foot.getX() + 0.5 + rng.nextInt(17) - 8, foot.getY() + rng.nextInt(3), foot.getZ() + 0.5 + rng.nextInt(17) - 8, 0, 0);
                if (creeper instanceof net.minecraft.world.entity.Mob mob) {
                    mob.setNoAi(true);
                    mob.setPersistenceRequired();
                }
                level.addFreshEntity(creeper);
            }
        }
    }

    private static void checkBed(BlockPos c) {
        BlockPos foot = c.above();
        if (!Mc.isBed(level.getBlockState(foot))) return;
        // Stand somewhere near the bed, sometimes too far.
        double px = foot.getX() + 0.5 + (rng.nextDouble() * 8 - 4);
        double pz = foot.getZ() + 0.5 + (rng.nextDouble() * 8 - 4);
        int py = foot.getY() + rng.nextInt(2);
        player.moveTo(px, py, pz, 0, 0);
        player.setRespawnPosition(net.minecraft.world.level.Level.OVERWORLD, null, 0, false, false);
        Answer answer = AskWhy.explain(player, Target.block(foot, Direction.UP));
        BlockState state = level.getBlockState(foot);
        state.useWithoutItem(level, player, new BlockHitResult(Vec3.atCenterOf(foot), Direction.UP, foot, false));
        boolean slept = player.isSleeping();
        boolean spawnSet = player.getRespawnPosition() != null;
        if (slept) player.stopSleepInBed(true, true);
        player.setRespawnPosition(net.minecraft.world.level.Level.OVERWORLD, null, 0, false, false);
        saw(slept ? "slept" : "awake");
        saw(spawnSet ? "spawn set" : "spawn not set");
        boolean saidSleeps = !answer.blocked();
        boolean saidSpawn = answer.has("bed.spawn");
        if (saidSleeps != slept || saidSpawn != spawnSet) {
            fail("beds", c, "the game " + (slept ? "let you sleep" : "didn't let you sleep") + " and " + (spawnSet ? "set" : "didn't set")
                    + " your spawn, the answer says " + codes(answer) + " standing at " + player.position().subtract(Vec3.atBottomCenterOf(foot)));
        }
    }

    // ---- animals: "feed it this to get it ready" vs really feeding it ----

    private static final List<String> ANIMALS = List.of("cow", "pig", "sheep", "chicken", "rabbit", "wolf", "cat", "horse", "donkey",
            "turtle", "armadillo", "hoglin", "sniffer", "axolotl", "polar_bear", "parrot", "llama", "camel", "goat", "fox", "bee", "panda", "hoglin", "armadillo", "turtle", "frog", "strider", "ocelot", "mooshroom", "mule", "trader_llama", "zombie_horse", "skeleton_horse", "sniffer", "axolotl", "polar_bear");
    private static final List<net.minecraft.world.item.Item> FOODS = List.of(net.minecraft.world.item.Items.WHEAT, net.minecraft.world.item.Items.WHEAT_SEEDS,
            net.minecraft.world.item.Items.CARROT, net.minecraft.world.item.Items.GOLDEN_CARROT, net.minecraft.world.item.Items.GOLDEN_APPLE,
            net.minecraft.world.item.Items.HAY_BLOCK, net.minecraft.world.item.Items.BEEF, net.minecraft.world.item.Items.COD,
            net.minecraft.world.item.Items.SUGAR, net.minecraft.world.item.Items.APPLE, net.minecraft.world.item.Items.CACTUS,
            net.minecraft.world.item.Items.BAMBOO, net.minecraft.world.item.Items.SWEET_BERRIES, net.minecraft.world.item.Items.DANDELION,
            net.minecraft.world.item.Items.CRIMSON_FUNGUS, net.minecraft.world.item.Items.SPIDER_EYE, net.minecraft.world.item.Items.SEAGRASS,
            net.minecraft.world.item.Items.SLIME_BALL, net.minecraft.world.item.Items.WARPED_FUNGUS, net.minecraft.world.item.Items.STICK,
            net.minecraft.world.item.Items.TORCHFLOWER_SEEDS, net.minecraft.world.item.Items.TROPICAL_FISH_BUCKET);
    private record AnimalSpec(String type, int age, boolean tame, boolean hurt, boolean busy) {}
    private static final java.util.Map<BlockPos, AnimalSpec> ANIMAL_AT = new java.util.HashMap<>();

    private static void buildAnimal(BlockPos c) {
        int ageRoll = rng.nextInt(6);
        ANIMAL_AT.put(c, new AnimalSpec(pick(ANIMALS), ageRoll == 0 ? -24000 : ageRoll == 1 ? 6000 : 0, rng.nextInt(3) != 0, rng.nextInt(3) == 0, rng.nextInt(3) == 0));
    }

    private static net.minecraft.world.entity.animal.@org.jspecify.annotations.Nullable Animal makeAnimal(BlockPos c, AnimalSpec spec) {
        Entity e = Mc.entityType(spec.type).create(level);
        if (!(e instanceof net.minecraft.world.entity.animal.Animal animal)) return null;
        animal.moveTo(c.getX() + 0.5, c.getY() + 1, c.getZ() + 0.5, 0, 0);
        animal.setNoAi(true);
        animal.setAge(spec.age);
        if (spec.tame && animal instanceof net.minecraft.world.entity.TamableAnimal tamable) tamable.tame(player);
        if (spec.tame && animal instanceof net.minecraft.world.entity.animal.horse.AbstractHorse horse) horse.setTamed(true);
        if (spec.hurt) animal.setHealth(animal.getMaxHealth() / 2);
        if (spec.busy) makeBusy(animal);
        level.addFreshEntity(animal);
        return animal;
    }

    /** Every food on every animal in the batch: a fresh animal each time, asked about, then really fed. */
    private static void checkAnimal(BlockPos c) {
        AnimalSpec spec = ANIMAL_AT.remove(c);
        if (spec == null) return;
        for (net.minecraft.world.item.Item item : FOODS) {
            net.minecraft.world.entity.animal.Animal animal = makeAnimal(c, spec);
            if (animal == null) return;
            try {
                net.minecraft.world.item.ItemStack food = new net.minecraft.world.item.ItemStack(item);
                player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, food.copy());
                player.moveTo(animal.getX() + 1, animal.getY(), animal.getZ(), 90, 0);
                Answer answer = AskWhy.explain(player, Target.of(animal));
                player.interactOn(animal, net.minecraft.world.InteractionHand.MAIN_HAND);
                boolean ready = animal.isInLove();
                boolean said = answer.has("animal.feed_this");
                if (answer.has("animal.never")) {
                    // Hearts or not, it must not be able to mate with a ready one of its own kind.
                    net.minecraft.world.entity.animal.Animal other = makeAnimal(c, new AnimalSpec(spec.type, 0, true, false, false));
                    if (other != null) {
                        animal.setAge(0);
                        animal.setHealth(animal.getMaxHealth());
                        animal.setInLove(null);
                        other.setInLove(null);
                        boolean eatsSomething = FOODS.stream().anyMatch(f -> animal.isFood(new net.minecraft.world.item.ItemStack(f)));
                        if (animal.canMate(other) && eatsSomething) fail("feeding animals", c, spec + ": the answer says it never breeds, but it can mate");
                        other.discard();
                    }
                    continue;
                }
                saw(ready ? "got ready" : "not ready");
                // Untamed wolves and cats still fall in love; the answer's point is that they can't breed.
                if (answer.has("animal.untamed")) continue;
                if (said != ready) {
                    fail("feeding animals", c, spec + " fed " + item + (ready ? " got ready" : " didn't get ready") + ", the answer says " + codes(answer));
                }
            } finally {
                if (animal.isVehicle()) animal.ejectPassengers();
                player.stopRiding();
                animal.discard();
                player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY);
            }
        }
    }

    /** The states in which some animals eat but don't get ready to breed (their canFallInLove). */
    private static void makeBusy(net.minecraft.world.entity.animal.Animal animal) {
        if (animal instanceof net.minecraft.world.entity.animal.Turtle) edit(animal, tag -> tag.putBoolean("HasEgg", true));
        if (animal instanceof net.minecraft.world.entity.animal.armadillo.Armadillo armadillo) {
            armadillo.switchToState(net.minecraft.world.entity.animal.armadillo.Armadillo.ArmadilloState.SCARED);
        }
        if (animal instanceof net.minecraft.world.entity.monster.hoglin.Hoglin) {
            animal.getBrain().setMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.PACIFIED, true);
        }
    }

    private static void edit(Entity entity, Consumer<net.minecraft.nbt.CompoundTag> change) {
        net.minecraft.nbt.CompoundTag tag = entity.saveWithoutId(new net.minecraft.nbt.CompoundTag());
        change.accept(tag);
        entity.load(tag);
    }

    // ---- pairs of animals: "a partner is ready nearby" vs whether they really have a child ----

    private enum Twist { NONE, FIRST_SITS, SECOND_SITS, BOTH_SIT, WALL, FAR, SECOND_NOT_READY, SECOND_HURT, SECOND_WILD, EGG, BAMBOO, DIGGING }

    private record PairSpec(String first, String second, Twist twist) {}

    private static final int PAIRS_PER_BATCH = GRID * GRID / 4;
    private static final List<PairSpec> PAIR_SPECS = pairSpecs();
    private static int pairIndex;

    private static List<PairSpec> pairSpecs() {
        List<PairSpec> out = new ArrayList<>();
        for (String type : List.of("cow", "pig", "sheep", "chicken", "rabbit", "wolf", "cat", "horse", "llama", "camel", "goat", "fox", "bee", "panda",
                "hoglin", "armadillo", "turtle", "frog", "strider", "ocelot", "mooshroom", "sniffer", "axolotl")) out.add(new PairSpec(type, type, Twist.NONE));
        out.add(new PairSpec("horse", "donkey", Twist.NONE));
        out.add(new PairSpec("llama", "trader_llama", Twist.NONE));
        out.add(new PairSpec("cow", "mooshroom", Twist.NONE));
        for (String type : List.of("wolf", "cat")) {
            for (Twist t : List.of(Twist.FIRST_SITS, Twist.SECOND_SITS, Twist.BOTH_SIT, Twist.SECOND_WILD)) out.add(new PairSpec(type, type, t));
        }
        for (String type : List.of("cow", "goat", "axolotl", "camel")) {
            out.add(new PairSpec(type, type, Twist.SECOND_NOT_READY));
            out.add(new PairSpec(type, type, Twist.WALL));
        }
        // Animals with a brain see 16 blocks. (The others may stroll within reach of each other, which tells nothing.)
        out.add(new PairSpec("goat", "goat", Twist.FAR));
        out.add(new PairSpec("axolotl", "axolotl", Twist.FAR));
        out.add(new PairSpec("horse", "horse", Twist.SECOND_HURT));
        out.add(new PairSpec("horse", "horse", Twist.SECOND_WILD));
        out.add(new PairSpec("turtle", "turtle", Twist.EGG));
        out.add(new PairSpec("panda", "panda", Twist.BAMBOO));
        out.add(new PairSpec("sniffer", "sniffer", Twist.DIGGING));
        return out;
    }

    private static final class Pair {
        PairSpec spec;
        net.minecraft.world.entity.animal.Animal first;
        net.minecraft.world.entity.animal.Animal second;
        Answer answer;
    }

    private static final java.util.Map<BlockPos, Pair> PAIRS = new java.util.HashMap<>();

    /** Every other cell in both directions, so animals only find the partner in their own pen. */
    private static boolean pairCell(BlockPos c) {
        BlockPos in = c.subtract(region).offset(-4, 0, -4);
        return in.getX() % (2 * STEP) == 0 && in.getZ() % (2 * STEP) == 0;
    }

    private static void buildPair(BlockPos c) {
        if (!pairCell(c) || pairIndex >= PAIR_SPECS.size()) return;
        // Tame animals leave their pen and appear beside their owner, unless the owner is a spectator.
        player.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
        Pair pair = new Pair();
        pair.spec = PAIR_SPECS.get(pairIndex++);
        // A pen of glass around both, long enough for a partner that is far away.
        boolean far = pair.spec.twist == Twist.FAR;
        int length = far ? 13 : 5;
        BlockPos start = c.offset(-2, 1, 0);
        for (int x = -1; x <= length; x++) for (int z = -2; z <= 2; z++) for (int y = 0; y <= 3; y++) {
            boolean edge = x == -1 || x == length || Math.abs(z) == 2 || y == 3;
            if (edge) set(start.offset(x, y, z), Blocks.GLASS.defaultBlockState(), 2 | 16);
        }
        if (pair.spec.twist == Twist.WALL) for (int z = -1; z <= 1; z++) for (int y = 0; y <= 2; y++) set(start.offset(2, y, z), Blocks.STONE.defaultBlockState(), 2 | 16);
        if (pair.spec.twist == Twist.BAMBOO) set(start.offset(2, 0, 1), Blocks.BAMBOO.defaultBlockState(), 2 | 16);
        pair.first = penned(pair.spec.first, start, pair.spec);
        pair.second = penned(pair.spec.second, start.offset(far ? length - 1 : 4, 0, 0), pair.spec);
        if (pair.spec.twist == Twist.EGG) edit(pair.first, tag -> tag.putBoolean("HasEgg", true));
        if (pair.spec.twist == Twist.SECOND_WILD) {
            edit(pair.second, tag -> tag.remove("Owner"));
            if (pair.second instanceof net.minecraft.world.entity.TamableAnimal tamable) tamable.setTame(false, true);
            if (pair.second instanceof net.minecraft.world.entity.animal.horse.AbstractHorse horse) horse.setTamed(false);
        }
        if (pair.spec.twist == Twist.SECOND_HURT) pair.second.setHealth(pair.second.getMaxHealth() / 2);
        if (pair.spec.twist == Twist.FIRST_SITS || pair.spec.twist == Twist.BOTH_SIT) sit(pair.first);
        if (pair.spec.twist == Twist.SECOND_SITS || pair.spec.twist == Twist.BOTH_SIT) sit(pair.second);
        PAIRS.put(c, pair);
    }

    private static void sit(Entity entity) {
        if (entity instanceof net.minecraft.world.entity.TamableAnimal tamable) {
            tamable.setOrderedToSit(true);
            tamable.setInSittingPose(true);
        }
    }

    private static net.minecraft.world.entity.animal.Animal penned(String type, BlockPos at, PairSpec spec) {
        net.minecraft.world.entity.animal.Animal animal = (net.minecraft.world.entity.animal.Animal) Mc.entityType(type).create(level);
        animal.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        // A llama without the strength it gets on spawning crashes the game when it breeds. Others could get a rider.
        if (animal instanceof net.minecraft.world.entity.animal.horse.Llama) {
            animal.finalizeSpawn(level, level.getCurrentDifficultyAt(at), MobSpawnType.COMMAND, null);
            animal.setAge(0);
        }
        if (animal instanceof net.minecraft.world.entity.TamableAnimal tamable) tamable.tame(player);
        if (animal instanceof net.minecraft.world.entity.animal.horse.AbstractHorse horse) horse.setTamed(true);
        if (animal instanceof net.minecraft.world.entity.monster.hoglin.Hoglin hoglin) hoglin.setImmuneToZombification(true);
        animal.setPersistenceRequired();
        animal.setInvulnerable(true);
        level.addFreshEntity(animal);
        return animal;
    }

    private static void askPair(BlockPos c) {
        Pair pair = PAIRS.get(c);
        if (pair == null) return;
        pair.first.setInLove(player);
        if (pair.spec.twist != Twist.SECOND_NOT_READY) pair.second.setInLove(player);
        // Sitting down takes a tick or two once the animal has landed in its pen.
        if (pair.spec.twist == Twist.FIRST_SITS || pair.spec.twist == Twist.BOTH_SIT) sit(pair.first);
        if (pair.spec.twist == Twist.SECOND_SITS || pair.spec.twist == Twist.BOTH_SIT) sit(pair.second);
        if (pair.spec.twist == Twist.DIGGING && pair.first instanceof net.minecraft.world.entity.animal.sniffer.Sniffer sniffer) {
            // It only lasts a few seconds, so this one is compared right now instead of by waiting for a child.
            sniffer.transitionTo(net.minecraft.world.entity.animal.sniffer.Sniffer.State.DIGGING);
            Answer now = AskWhy.explain(player, Target.of(sniffer));
            if (sniffer.canMate(pair.second) || !now.has("animal.digging")) fail("breeding pairs", c, "a digging sniffer: " + codes(now));
        }
        // Sniffers start digging on their own now and then, for a few seconds. Ask about them while they're free.
        for (Entity one : List.of(pair.first, pair.second)) {
            if (one instanceof net.minecraft.world.entity.animal.sniffer.Sniffer sniffer) sniffer.transitionTo(net.minecraft.world.entity.animal.sniffer.Sniffer.State.IDLING);
        }
        pair.answer = AskWhy.explain(player, Target.of(pair.first));
    }

    private static void checkPair(BlockPos c) {
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        Pair pair = PAIRS.remove(c);
        if (pair == null) return;
        boolean bred = pair.first.getAge() > 0 || pair.first instanceof net.minecraft.world.entity.animal.Turtle && !(pair.spec.twist == Twist.EGG)
                && (((net.minecraft.world.entity.animal.Turtle) pair.first).hasEgg() || ((net.minecraft.world.entity.animal.Turtle) pair.second).hasEgg());
        saw(bred ? "bred" : "didn't breed");
        boolean said = !pair.answer.blocked();
        if (said != bred) {
            fail("breeding pairs", c, pair.spec + (bred ? " bred" : " didn't breed") + ", the answer says " + codes(pair.answer));
        }
    }

    // ---- saplings ----

    private static void buildSapling(BlockPos c) {
        BlockPos pos = c.above();
        set(c, Blocks.DIRT.defaultBlockState(), 2);
        if (rng.nextInt(3) == 0) {
            if (rng.nextBoolean()) {
                set(pos.above(3), Blocks.MANGROVE_LEAVES.defaultBlockState().setValue(BlockStateProperties.PERSISTENT, true), 2);
                set(pos.above(2), Blocks.MANGROVE_PROPAGULE.defaultBlockState().setValue(BlockStateProperties.HANGING, true)
                        .setValue(BlockStateProperties.AGE_4, rng.nextInt(5)), 2);
            } else {
                set(pos, Blocks.MANGROVE_PROPAGULE.defaultBlockState().setValue(BlockStateProperties.AGE_4, 4), 2);
            }
        } else {
            set(pos, pick(List.of(Blocks.OAK_SAPLING, Blocks.BIRCH_SAPLING, Blocks.SPRUCE_SAPLING, Blocks.CHERRY_SAPLING)).defaultBlockState(), 2);
        }
        // Light that doesn't touch the leaves over a hanging one.
        if (rng.nextInt(2) == 0) {
            for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) for (int y = 1; y <= 5; y++) {
                if (y == 5 || Math.abs(x) == 2 || Math.abs(z) == 2) set(c.offset(x, y, z), Blocks.STONE.defaultBlockState(), 2);
            }
        }
    }

    private static void checkSapling(BlockPos c) {
        BlockPos pos = c.above();
        if (level.getBlockState(pos).isAir()) pos = c.above(3);
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof net.minecraft.world.level.block.SaplingBlock)) {
            saw("broke");
            return;
        }
        if (state.getValue(BlockStateProperties.STAGE) == 1) {
            saw("ready"); // took a step while the batch settled; now it tries for a tree, and whether that fits isn't what this compares
            return;
        }
        Answer answer = AskWhy.explain(player, Target.block(pos, Direction.UP));
        double chance = PlantCheck.growChance(level, pos);
        double predicted = answer.blocked() || answer.has("plant.grown") ? 0 : chance;
        int grew = 0;
        for (int i = 0; i < TRIES; i++) {
            set(pos, state, 2 | 16);
            state.randomTick(level, pos, rng);
            if (level.getBlockState(pos) != state) grew++;
        }
        set(pos, state, 2 | 16);
        saw(predicted > 0 ? "grows" : "stopped");
        if (Double.isNaN(predicted) || !agrees(predicted, grew)) {
            fail("saplings", c, state + " changed on " + grew + " of " + TRIES + " random ticks, the answer expects "
                    + Math.round(predicted * TRIES) + " " + codes(answer) + " light " + lightAt(pos));
        }
    }

    // ---- sugar cane and cactus ----

    private static void buildTall(BlockPos c) {
        boolean cane = rng.nextBoolean();
        set(c.below(), Blocks.STONE.defaultBlockState(), 2 | 16); // sand falls through a floor that is one block thick
        set(c, (cane ? pick(List.of(Blocks.DIRT, Blocks.SAND)) : Blocks.SAND).defaultBlockState(), 2 | 16);
        if (cane) set(c.north(), Blocks.WATER.defaultBlockState(), 2 | 16);
        int height = 1 + rng.nextInt(4);
        for (int y = 1; y <= height; y++) set(c.above(y), (cane ? Blocks.SUGAR_CANE : Blocks.CACTUS).defaultBlockState(), 2 | 16);
        if (rng.nextInt(3) == 0) set(c.above(height + 1), pick(List.of(Blocks.STONE, Blocks.GLASS, Blocks.WATER, Blocks.TORCH)).defaultBlockState(), 2 | 16);
        if (rng.nextInt(4) == 0) set(c.above(1 + rng.nextInt(height + 1)).east(), pick(List.of(Blocks.STONE, Blocks.TORCH, Blocks.GLASS)).defaultBlockState(), 2 | 16);
    }

    private static void checkTall(BlockPos c) {
        Block block = level.getBlockState(c.above()).getBlock();
        if (block != Blocks.SUGAR_CANE && block != Blocks.CACTUS) {
            saw("broke");
            return;
        }
        int height = 1;
        while (level.getBlockState(c.above(height + 1)).is(block)) height++;
        BlockPos asked = c.above(1 + rng.nextInt(height));
        Answer answer = AskWhy.explain(player, Target.block(asked, Direction.NORTH));
        boolean said = !answer.blocked() && !answer.has("plant.max_height");
        BlockPos top = c.above(height);
        for (int i = 0; i < 40 && level.getBlockState(top).is(block); i++) level.getBlockState(top).randomTick(level, top, rng);
        boolean grew = level.getBlockState(top.above()).is(block);
        saw(grew ? "grew" : "stopped");
        if (said != grew) {
            fail("cane and cactus", c, block.getName().getString() + " " + height + " tall " + (grew ? "grew" : "didn't grow") + " under "
                    + level.getBlockState(top.above()) + ", the answer says " + codes(answer));
        }
    }

    // ---- villagers: food to breed, and restocking ----

    private static final java.util.Map<BlockPos, net.minecraft.world.entity.npc.Villager> VILLAGER_AT = new java.util.HashMap<>();

    private static void buildVillager(BlockPos c) {
        net.minecraft.world.entity.npc.Villager villager = (net.minecraft.world.entity.npc.Villager) Mc.entityType("villager").create(level);
        villager.moveTo(c.getX() + 0.5, c.getY() + 1, c.getZ() + 0.5, 0, 0);
        villager.setNoAi(true);
        villager.setPersistenceRequired();
        villager.setVillagerData(villager.getVillagerData().setProfession(pick(List.of(net.minecraft.world.entity.npc.VillagerProfession.FARMER,
                net.minecraft.world.entity.npc.VillagerProfession.NONE, net.minecraft.world.entity.npc.VillagerProfession.NITWIT))));
        villager.setVillagerXp(1);
        for (int i = 0; i < rng.nextInt(4); i++) {
            villager.getInventory().addItem(new net.minecraft.world.item.ItemStack(pick(List.of(net.minecraft.world.item.Items.BREAD,
                    net.minecraft.world.item.Items.CARROT, net.minecraft.world.item.Items.POTATO, net.minecraft.world.item.Items.BEETROOT,
                    net.minecraft.world.item.Items.WHEAT)), 1 + rng.nextInt(12)));
        }
        long now = level.getGameTime();
        int restocks = rng.nextInt(3);
        long last = now - rng.nextInt(16000);
        int food = rng.nextInt(14);
        int age = rng.nextInt(4) == 0 ? 3000 : 0;
        edit(villager, tag -> {
            tag.putInt("RestocksToday", restocks);
            tag.putLong("LastRestock", last);
            tag.putByte("FoodLevel", (byte) food);
            tag.putInt("Age", age);
        });
        for (var offer : villager.getOffers()) if (rng.nextInt(3) == 0) while (!offer.isOutOfStock()) offer.increaseUses();
        level.addFreshEntity(villager);
        VILLAGER_AT.put(c, villager);
    }

    private static void checkVillager(BlockPos c) {
        net.minecraft.world.entity.npc.Villager villager = VILLAGER_AT.remove(c);
        Answer answer = AskWhy.explain(player, Target.of(villager));
        boolean breeds = villager.canBreed();
        boolean saidBreeds = answer.has("villager.fed") && !answer.has("villager.cooldown") && !answer.has("villager.sleeping");
        saw(breeds ? "can breed" : "can't breed");
        if (breeds != saidBreeds) fail("villagers", c, "villager " + (breeds ? "can" : "can't") + " breed, the answer says " + codes(answer));
        if (!answer.has("villager.sold_out")) return;
        // A villager that last restocked half a day ago gets its trades back right in this check.
        boolean restocks = villager.shouldRestock() || villager.getOffers().stream().noneMatch(offer -> offer.isOutOfStock());
        boolean saidRestocks = answer.has("villager.restock_how");
        saw(restocks ? "restocks" : "has to wait");
        if (restocks != saidRestocks) fail("villagers", c, "villager " + (restocks ? "would" : "wouldn't") + " restock, the answer says " + codes(answer));
    }

    // ---- every block state and every mob there is, other mods' included: asking must never fail ----

    private static void checkEveryBlock(BlockPos c) {
        if (!c.equals(region.offset(4, 0, 4))) return;
        BlockPos pos = c.above(2);
        int asked = 0;
        for (Block block : net.minecraft.core.registries.BuiltInRegistries.BLOCK) {
            String problem = null;
            for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                try {
                    set(pos, state, 2 | 16);
                    for (Direction side : List.of(Direction.UP, Direction.NORTH)) AskWhy.explain(player, Target.block(pos, side));
                    asked++;
                } catch (Throwable t) {
                    problem = state + " threw " + t;
                }
            }
            if (problem != null) fail("every block", c, problem);
        }
        set(pos, Blocks.AIR.defaultBlockState(), 2 | 16);
        SEEN.put("states asked about", asked);
    }

    private static void checkEveryMob(BlockPos c) {
        if (!c.equals(region.offset(4, 0, 4))) return;
        for (EntityType<?> type : net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE) {
            Entity entity = type.create(level);
            if (entity == null || entity instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon) continue;
            try {
                entity.moveTo(c.getX() + 0.5, c.getY() + 1, c.getZ() + 0.5, 0, 0);
                AskWhy.explain(player, Target.of(entity));
                saw("asked");
            } catch (Throwable t) {
                fail("every mob", c, type + " threw " + t);
            } finally {
                entity.discard();
            }
        }
    }
}
