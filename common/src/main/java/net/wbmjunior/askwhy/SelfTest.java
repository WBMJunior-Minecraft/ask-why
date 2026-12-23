package net.wbmjunior.askwhy;

import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.Connection;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.wbmjunior.askwhy.answer.Answer;
import net.wbmjunior.askwhy.compat.Mc;
import net.wbmjunior.askwhy.check.Target;
import net.wbmjunior.askwhy.network.AnswerPayload;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Used only by the build server: when ASKWHY_SELFTEST is set, the server builds small test scenes in
 * the sky, asks Ask Why about each one as a test player, checks the answers, logs the result and shuts
 * down. Normal servers never run it.
 */
final class SelfTest {
    private SelfTest() {}

    static boolean enabled() {
        return System.getenv("ASKWHY_SELFTEST") != null;
    }

    /**
     * Build no sooner than this, and only once the scene's chunks have their entities loaded, so the
     * mobs join the world (on a slow machine a mob added earlier is kept off the level).
     */
    private static final int BUILD_AT = 40;
    /** Ask no sooner than this many ticks after building, and only once the light engine has caught up. */
    private static final int ASK_AFTER = 60;
    /** After this many ticks, ask anyway, so a scene that never settles reports what it got. */
    private static final int GIVE_UP = 20 * 60;

    private static List<String> failures;
    private static int ticks = -1;
    private static int builtAt = -1;
    private static ServerPlayer player;
    private static ServerLevel level;
    private static BlockPos o;
    private static final List<Entity> spawned = new ArrayList<>();

    private static boolean starting;

    /** Every mod has finished its own start-up by the first tick; Jade isn't ready for a player before that. */
    static void runNextTick() {
        starting = true;
    }

    private static void run(MinecraftServer server) {
        failures = new ArrayList<>();
        try {
            level = server.overworld();
            server.setDifficulty(Difficulty.NORMAL, true);
            BlockPos spawn = level.getSharedSpawnPos();
            // Above the highest mountains, so the scenes never end up inside one.
            o = new BlockPos(spawn.getX(), 280, spawn.getZ());
            // Keep the scene's chunks loaded from the start: mobs aren't saved away when the fake
            // player's chunks load slowly (a fresh world on NeoForge did this in CI), and an earlier
            // run's mobs are loaded in time to be cleared before building.
            for (int cx = (o.getX() - 16) >> 4; cx <= (o.getX() + 16) >> 4; cx++)
                for (int cz = (o.getZ() - 16) >> 4; cz <= (o.getZ() + 16) >> 4; cz++)
                    level.setChunkForced(cx, cz, true);
            DiffTest.preload(level, diffArea());
            player = join(server);
            player.setGameMode(GameType.SURVIVAL);
            player.moveTo(o.getX() + 0.5, o.getY() + 1, o.getZ() + 0.5, 0, 0);
            ticks = 0;
        } catch (Throwable t) {
            AskWhy.LOG.error("Self-test error", t);
            failures.add("setup: " + t);
            finish(server);
        }
    }

    static void tick(MinecraftServer server) {
        if (starting) {
            starting = false;
            run(server);
            return;
        }
        if (ticks < 0) return;
        ticks++;
        if (builtAt < 0 && ticks >= BUILD_AT && (chunksLoaded() || ticks >= GIVE_UP / 2)) {
            builtAt = ticks;
            try {
                build();
            } catch (Throwable t) {
                AskWhy.LOG.error("Self-test error", t);
                failures.add("building: " + t);
                finish(server);
            }
        } else if (comparing) {
            boolean done;
            try {
                done = DiffTest.tick();
            } catch (Throwable t) {
                AskWhy.LOG.error("Self-test error", t);
                failures.add("comparing: " + t);
                done = true;
            }
            if (done) finish(server);
        } else if (builtAt >= 0 && ticks >= builtAt + ASK_AFTER && (settled() || ticks >= GIVE_UP)) {
            AskWhy.LOG.info("Self-test asking at tick {} (built at {})", ticks, builtAt);
            try {
                ask();
            } catch (Throwable t) {
                AskWhy.LOG.error("Self-test error", t);
                failures.add("asking: " + t);
            }
            // Then compare answers with the game's own behaviour over many random scenes.
            player.moveTo(o.getX() + 0.5, o.getY() + 1, o.getZ() + 0.5, 0, 0);
            DiffTest.start(level, player, diffArea(), failures);
            comparing = true;
        }
    }

    private static boolean comparing;

    /** Where the random comparison scenes go: beside the main platform, over 24 blocks from the world spawn. */
    private static BlockPos diffArea() {
        return o.offset(30, 0, -36);
    }

    private static boolean chunksLoaded() {
        for (int cx = (o.getX() - 16) >> 4; cx <= (o.getX() + 16) >> 4; cx++)
            for (int cz = (o.getZ() - 16) >> 4; cz <= (o.getZ() + 16) >> 4; cz++)
                if (!level.areEntitiesLoaded(net.minecraft.world.level.ChunkPos.asLong(cx, cz))) return false;
        return true;
    }

    /** The mobs are in the world and the torch's light has spread. */
    private static boolean settled() {
        for (Entity e : spawned) if (level.getEntity(e.getId()) == null) return false;
        return !level.getChunkSource().getLightEngine().hasLightWork()
                && level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, torchSpot()) > 0;
    }

    // Scene positions, all relative to o (the platform's centre at y 280).
    private static BlockPos bedFoot() { return o.offset(2, 1, 0); }
    private static BlockPos wheat() { return o.offset(-4, 2, -4); }
    private static BlockPos glassSpot() { return o.offset(6, 1, 0); }
    private static BlockPos torchSpot() { return o.offset(6, 1, 3); }
    private static BlockPos darkSpot() { return o.offset(-8, 2, 6); }
    private static BlockPos repeater() { return o.offset(0, 1, 6); }
    private static BlockPos piston() { return o.offset(3, 1, -6); }
    private static BlockPos dustEnd() { return o.offset(-3, 1, -9); }

    private static void build() {
        // Clear what an earlier run left behind, so a reused world starts clean.
        level.getEntitiesOfClass(Entity.class, new net.minecraft.world.phys.AABB(o).inflate(16, 8, 16),
                e -> !(e instanceof net.minecraft.world.entity.player.Player)).forEach(Entity::discard);
        for (int x = -12; x <= 12; x++) for (int y = 1; y <= 5; y++) for (int z = -12; z <= 12; z++)
            set(o.offset(x, y, z), Blocks.AIR.defaultBlockState());
        // Stone platform 25 x 25.
        for (int x = -12; x <= 12; x++) for (int z = -12; z <= 12; z++) set(o.offset(x, 0, z), Blocks.STONE.defaultBlockState());

        // A bed, and a creeper beside it (creepers don't burn in daylight).
        BlockState bed = Mc.redBed().setValue(HorizontalDirectionalBlock.FACING, Direction.EAST);
        set(bedFoot(), bed.setValue(BlockStateProperties.BED_PART, BedPart.FOOT));
        set(bedFoot().east(), bed.setValue(BlockStateProperties.BED_PART, BedPart.HEAD));
        spawned.add(spawn(Mc.entityType("creeper"), bedFoot().east().south(2), false));

        // Wheat on dry farmland, sealed in a stone box so no light reaches it.
        box(wheat(), 1, Blocks.STONE.defaultBlockState());
        set(wheat().below(), Blocks.FARMLAND.defaultBlockState());
        set(wheat(), Blocks.WHEAT.defaultBlockState());

        // Monster spawn spots: on glass, next to a torch, and in a sealed dark room.
        set(glassSpot().below(), Blocks.GLASS.defaultBlockState());
        set(torchSpot().east(), Blocks.TORCH.defaultBlockState());
        room(darkSpot());

        // A repeater with nothing behind it.
        set(repeater(), Blocks.REPEATER.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH));

        // A piston facing east with obsidian in front, powered by a lever on its west side.
        set(piston(), Blocks.PISTON.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.EAST));
        set(piston().east(), Blocks.OBSIDIAN.defaultBlockState());
        set(piston().west(), Blocks.LEVER.defaultBlockState()
                .setValue(LeverBlock.FACE, AttachFace.FLOOR)
                .setValue(HorizontalDirectionalBlock.FACING, Direction.WEST)
                .setValue(LeverBlock.POWERED, true));

        // A redstone block and three dust in a line going north.
        set(dustEnd().south(3), Blocks.REDSTONE_BLOCK.defaultBlockState());
        for (int i = 0; i < 3; i++) set(dustEnd().south(i), Blocks.REDSTONE_WIRE.defaultBlockState());
        for (int i = 0; i < 3; i++) {
            BlockPos p = dustEnd().south(i);
            set(p, net.minecraft.world.level.block.Block.updateFromNeighbourShapes(level.getBlockState(p), level, p));
        }

        // Animals and a villager.
        spawned.add(spawn(Mc.entityType("cow"), o.offset(-6, 1, 0), false));
        spawned.add(spawn(Mc.entityType("cow"), o.offset(-6, 1, -2), true));
        spawned.add(spawn(Mc.entityType("pig"), o.offset(-9, 1, -3), false));
        spawned.add(spawn(Mc.entityType("villager"), o.offset(0, 1, -3), false));
        buildBugScenes();
    }

    // Scenes for the bugs found before 1.0.0's release. Each is checked in askBugScenes().
    private static BlockPos doorLow() { return o.offset(-10, 1, 10); }
    private static BlockPos railFar() { return o.offset(-6, 1, 12); }
    private static BlockPos dispenser() { return o.offset(2, 1, 10); }
    private static BlockPos slimePiston() { return o.offset(6, 1, 10); }
    private static BlockPos plainDoor() { return o.offset(10, 1, 10); }
    private static BlockPos openWheat() { return o.offset(8, 1, 6); }
    private static BlockPos openBeetroot() { return o.offset(11, 1, 6); }
    private static final List<Entity> bugMobs = new ArrayList<>();

    private static void buildBugScenes() {
        bugMobs.clear();
        // A door powered only at its top half: the game opens it, since either half counts.
        BlockState door = Blocks.OAK_DOOR.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH);
        set(doorLow(), door.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER));
        set(doorLow().above(), door.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
        set(doorLow().above().west(), Blocks.REDSTONE_BLOCK.defaultBlockState());

        // Two powered rails in a row, the far one powered through the near one.
        BlockState rail = Blocks.POWERED_RAIL.defaultBlockState()
                .setValue(BlockStateProperties.RAIL_SHAPE_STRAIGHT, net.minecraft.world.level.block.state.properties.RailShape.EAST_WEST);
        set(railFar(), rail);
        set(railFar().west(), rail);
        set(railFar().west(2), Blocks.REDSTONE_BLOCK.defaultBlockState());

        // A dispenser with power only next to the space above it (quasi-connectivity, as for pistons).
        set(dispenser(), Blocks.DISPENSER.defaultBlockState());
        set(dispenser().above().east(), Blocks.REDSTONE_BLOCK.defaultBlockState());

        // A powered piston whose slime block drags a stone along, and obsidian stands in that stone's way.
        set(slimePiston(), Blocks.PISTON.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.EAST));
        set(slimePiston().east(), Blocks.SLIME_BLOCK.defaultBlockState());
        set(slimePiston().east().north(), Blocks.STONE.defaultBlockState());
        set(slimePiston().east().north().east(), Blocks.OBSIDIAN.defaultBlockState());
        set(slimePiston().west(), Blocks.LEVER.defaultBlockState()
                .setValue(LeverBlock.FACE, AttachFace.FLOOR)
                .setValue(HorizontalDirectionalBlock.FACING, Direction.WEST)
                .setValue(LeverBlock.POWERED, true));

        // An ordinary door with no redstone anywhere near.
        set(plainDoor(), door.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER));
        set(plainDoor().above(), door.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));


        // Wheat and beetroot side by side in the open on wet farmland, to compare their growth times.
        for (BlockPos crop : new BlockPos[] {openWheat(), openBeetroot()}) {
            set(crop.below(), Blocks.FARMLAND.defaultBlockState().setValue(BlockStateProperties.MOISTURE, 7));
        }
        set(openWheat(), Blocks.WHEAT.defaultBlockState());
        set(openBeetroot(), Blocks.BEETROOTS.defaultBlockState());

        // A tamed horse and a tamed donkey, both ready to breed (they make a mule).
        bugMobs.add(spawn(Mc.entityType("horse"), o.offset(9, 1, -10), false));
        bugMobs.add(spawn(Mc.entityType("donkey"), o.offset(11, 1, -10), false));
        // A farmer whose trades haven't been rolled yet.
        Entity farmer = spawn(Mc.entityType("villager"), o.offset(9, 1, 0), false);
        net.minecraft.world.entity.npc.Villager v = (net.minecraft.world.entity.npc.Villager) farmer;
        v.setVillagerData(v.getVillagerData().setProfession(
                net.minecraft.world.entity.npc.VillagerProfession.FARMER));
        bugMobs.add(farmer);
        bugMobs.add(spawn(Mc.entityType("llama"), o.offset(-3, 1, 8), false));
        bugMobs.add(spawn(Mc.entityType("trader_llama"), o.offset(-3, 1, 10), false));
        spawned.addAll(bugMobs);
    }

    private static void askBugScenes() {
        // Doors open when either half is powered.
        Answer door = expect("door powered at the top", Target.block(doorLow(), Direction.NORTH));
        if (door.has("redstone.unpowered")) failures.add("door powered at the top: says no power reaches it, got " + codes(door));

        // Powered rails pass power along up to 8 rails.
        Answer rail = expect("rail powered through a rail", Target.block(railFar(), Direction.UP));
        if (rail.has("redstone.unpowered")) failures.add("rail powered through a rail: says no power reaches it, got " + codes(rail));

        // Dispensers, like pistons, count power next to the space above them.
        Answer disp = expect("dispenser powered from above", Target.block(dispenser(), Direction.UP));
        if (disp.has("redstone.unpowered") || !disp.has("redstone.quasi")) failures.add("dispenser powered from above: got " + codes(disp));

        // A piston that can't push because of what the slime block drags along still gets a reason.
        Answer slime = expect("piston with slime and obsidian", Target.block(slimePiston(), Direction.UP));
        if (!slime.blocked() || !slime.blocks().contains(slimePiston().east().north().east())) {
            failures.add("piston with slime and obsidian: no reason given, got " + codes(slime));
        }

        // The quick look (Jade's line) doesn't call an ordinary door broken.
        Answer quietDoor = AskWhy.explainQuietly(player, Target.block(plainDoor(), Direction.NORTH));
        if (quietDoor != null && net.wbmjunior.askwhy.answer.Summary.of(quietDoor) != null) {
            failures.add("quick look: plain door shows a problem " + codes(quietDoor));
        }


        // Beetroot skips a third of its random ticks, so it grows 2/3 as fast as wheat on the same soil.
        double wheatChance = net.wbmjunior.askwhy.check.PlantCheck.chancePerTick(level, openWheat());
        double beetChance = net.wbmjunior.askwhy.check.PlantCheck.chancePerTick(level, openBeetroot());
        if (Math.abs(beetChance - wheatChance * 2.0 / 3.0) > 1e-9) {
            failures.add("beetroot growth chance " + beetChance + ", expected 2/3 of wheat's " + wheatChance);
        }

        // Dry farmland: the slowdown named is the real one. The dark wheat sits on dry farmland ringed by stone,
        // so wet farmland would make it 13/7 = about 1.9 times faster, not 3.
        Answer dry = AskWhy.explain(player, Target.block(wheat(), Direction.UP));
        String dryText = lineText(dry, "plant.dry");
        if (dryText == null || !dryText.contains("1.9")) failures.add("dry farmland slowdown: " + dryText);
        String farmText = lineText(AskWhy.explain(player, Target.block(wheat().below(), Direction.UP)), "farmland.no_water");
        if (farmText == null || farmText.contains("3 times")) failures.add("dry farmland: " + farmText);

        // A horse can breed with a donkey.
        net.minecraft.world.entity.animal.horse.AbstractHorse horse = (net.minecraft.world.entity.animal.horse.AbstractHorse) bugMobs.get(0);
        net.minecraft.world.entity.animal.horse.AbstractHorse donkey = (net.minecraft.world.entity.animal.horse.AbstractHorse) bugMobs.get(1);
        horse.setTamed(true);
        donkey.setTamed(true);
        horse.setInLove(null);
        donkey.setInLove(null);
        Answer mule = expect("horse beside a donkey", Target.of(horse));
        if (mule.has("animal.no_partner_none") || mule.has("animal.no_partner")) failures.add("horse beside a donkey: " + codes(mule));

        // Llamas and trader llamas breed with each other: a llama looks for any kind of llama.
        net.minecraft.world.entity.animal.horse.AbstractHorse llama = (net.minecraft.world.entity.animal.horse.AbstractHorse) bugMobs.get(3);
        net.minecraft.world.entity.animal.horse.AbstractHorse trader = (net.minecraft.world.entity.animal.horse.AbstractHorse) bugMobs.get(4);
        for (var l : List.of(llama, trader)) {
            l.setTamed(true);
            l.setInLove(null);
        }
        if (!llama.canMate(trader)) failures.add("the game doesn't let a llama mate with a trader llama");
        expect("llama beside a trader llama", Target.of(llama), "animal.partner");
        // Monsters don't spawn near the world spawn point's coordinates in the Nether either.
        ServerLevel nether = level.getServer().getLevel(net.minecraft.world.level.Level.NETHER);
        BlockPos netherSpot = level.getSharedSpawnPos();
        if (!net.wbmjunior.askwhy.check.SpawnCheck.explainSpot(nether, player, netherSpot, netherSpot.below()).has("spawn.near_spawn")) {
            failures.add("Nether spot at the world spawn's coordinates: no warning");
        }
        if (net.wbmjunior.askwhy.check.SpawnCheck.explainSpot(nether, player, netherSpot.offset(60, 0, 0), netherSpot.offset(60, -1, 0)).has("spawn.near_spawn")) {
            failures.add("Nether spot 60 blocks from the world spawn's coordinates: warned");
        }
        // The game rule and the server setting that switch monsters off.
        level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DOMOBSPAWNING).set(false, level.getServer());
        expect("monster rule off", Target.block(darkSpot().below(), Direction.UP), "spawn.rule_off");
        level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DOMOBSPAWNING).set(true, level.getServer());
        // Asking about a villager doesn't roll its trades.
        Entity farmer = bugMobs.get(2);
        AskWhy.explain(player, Target.of(farmer));
        if (((net.wbmjunior.askwhy.mixin.AbstractVillagerAccessor) farmer).askwhy$offers() != null) {
            failures.add("asking about a farmer rolled its trades");
        }

        // Phantoms: no warning when the game rule keeps them away.
        net.minecraft.stats.Stat<?> sinceRest = net.minecraft.stats.Stats.CUSTOM.get(net.minecraft.stats.Stats.TIME_SINCE_REST);
        player.getStats().setValue(player, sinceRest, 80000);
        level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DOINSOMNIA).set(false, level.getServer());
        Answer noPhantoms = AskWhy.explain(player, Target.block(bedFoot(), Direction.UP));
        if (noPhantoms.has("bed.phantoms")) failures.add("phantom warning with doInsomnia off");
        level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DOINSOMNIA).set(true, level.getServer());
        player.getStats().setValue(player, sinceRest, 0);

        // Spawn point: too far from the bed, using it doesn't set your spawn.
        player.moveTo(o.getX() - 8.5, o.getY() + 1, o.getZ() + 0.5, 0, 0);
        Answer far = AskWhy.explain(player, Target.block(bedFoot(), Direction.UP));
        if (!far.has("bed.too_far") || far.has("bed.spawn")) failures.add("bed from too far: " + codes(far));
        player.moveTo(o.getX() + 0.5, o.getY() + 1, o.getZ() + 0.5, 0, 0);

        // Restocks: after two, a villager can restock again half a day after the last one, not only "tomorrow".
        Answer.Builder twice = new Answer.Builder(net.minecraft.network.chat.Component.literal("restock"));
        net.wbmjunior.askwhy.check.VillagerCheck.restock(twice, 100000, 2, 100000 - 100);
        Answer twiceA = twice.build();
        String twiceText = lineText(twiceA, "villager.restocked_twice");
        if (twiceText == null || twiceText.contains("tomorrow")) failures.add("restocked twice: " + twiceText);
        Answer.Builder later = new Answer.Builder(net.minecraft.network.chat.Component.literal("restock"));
        net.wbmjunior.askwhy.check.VillagerCheck.restock(later, 100000, 2, 100000 - 13000);
        if (later.build().has("villager.restocked_twice")) failures.add("restocked twice half a day ago still blocks");

        // A second press opens the details only while you still look at the same thing (with closing on look-away off, the panel stays up).
        if (net.wbmjunior.askwhy.answer.PressRule.opensDetails(true, false, true, true)) failures.add("second press looking elsewhere opened the old answer");
        if (!net.wbmjunior.askwhy.answer.PressRule.opensDetails(true, false, true, false)) failures.add("second press on the same thing didn't open the details");

        // A broken settings file doesn't stop the server, and a range of NaN falls back to the default.
        try {
            java.nio.file.Path dir = java.nio.file.Files.createTempDirectory("askwhy-config");
            java.nio.file.Files.writeString(dir.resolve("askwhy-server.properties"), "range=NaN\nbad\\uZZZZ=1\n");
            net.wbmjunior.askwhy.config.ServerConfig.load(dir);
            if (!Double.isFinite(net.wbmjunior.askwhy.config.ServerConfig.range)) failures.add("config: range is " + net.wbmjunior.askwhy.config.ServerConfig.range);
            java.nio.file.Files.writeString(dir.resolve("askwhy-client.properties"), "panelSeconds=\\u12\n");
            net.wbmjunior.askwhy.config.ClientConfig.load(dir);
        } catch (Throwable t) {
            failures.add("config: a broken file threw " + t);
        } finally {
            net.wbmjunior.askwhy.config.ServerConfig.range = 24;
        }
    }

    private static @org.jspecify.annotations.Nullable String lineText(Answer answer, String code) {
        for (net.wbmjunior.askwhy.answer.Line line : answer.lines()) if (line.code().equals(code)) return line.text().getString();
        return null;
    }

    private static void ask() {
        Entity zombie = spawned.get(0); // the creeper
        AskWhy.LOG.info("Self-test creeper: alive={} removed={} reason={} at {} in level={}", zombie.isAlive(), zombie.isRemoved(),
                zombie.getRemovalReason(), zombie.blockPosition(), level.getEntity(zombie.getId()) != null);
        Answer bed = expect("bed", Target.block(bedFoot(), Direction.UP), "bed.monsters");
        if (bed != null && !bed.entities().contains(zombie.getId())) failures.add("bed: creeper not marked");
        if (bed != null && !(bed.has("bed.daytime") || bed.has("bed.dark"))) failures.add("bed: no time of day line");

        expect("wheat in the dark", Target.block(wheat(), Direction.UP), "plant.dark", "plant.dry");
        expect("dry farmland", Target.block(wheat().below(), Direction.UP), "farmland.no_water");

        expect("glass floor", Target.block(glassSpot().below(), Direction.UP), "spawn.floor");
        expect("torch-lit spot", Target.block(torchSpot().below(), Direction.UP), "spawn.block_light");
        Answer dark = expect("dark room", Target.block(darkSpot().below(), Direction.UP), "spawn.near_you");
        if (dark != null && !(dark.has("spawn.dark") || dark.has("spawn.biome"))) failures.add("dark room: " + codes(dark));

        expect("repeater", Target.block(repeater(), Direction.UP), "redstone.no_input");
        Answer piston = expect("piston", Target.block(piston(), Direction.UP), "redstone.immovable");
        if (piston != null && !piston.blocks().contains(piston().east())) failures.add("piston: obsidian not marked");
        Answer dust = expect("dust", Target.block(dustEnd(), Direction.UP), "redstone.source");
        if (dust != null && !dust.blocks().contains(dustEnd().south(3))) failures.add("dust: redstone block not marked");

        expect("adult cow", Target.of(spawned.get(1)), "animal.feed");
        expect("baby cow", Target.of(spawned.get(2)), "animal.baby");
        Animal pig = (Animal) spawned.get(3);
        pig.setInLove(null);
        expect("lonely pig", Target.of(pig), "animal.no_partner_none");
        expect("villager", Target.of(spawned.get(4)), "villager.hungry");

        // The ray-cast: stand over the bed and look straight down.
        player.moveTo(bedFoot().getX() + 0.5, bedFoot().getY() + 2, bedFoot().getZ() + 0.5, 0, 90);
        Target looked = Target.find(player, 24);
        if (!bedFoot().equals(looked.pos())) failures.add("ray-cast found " + looked);

        // The answer survives the trip to the client.
        Answer sample = AskWhy.explain(player, Target.block(piston(), Direction.UP));
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess());
        AnswerPayload.STREAM_CODEC.encode(buf, new AnswerPayload(sample));
        Answer back = AnswerPayload.STREAM_CODEC.decode(buf).answer();
        if (!back.lines().equals(sample.lines()) || !back.blocks().equals(sample.blocks())) failures.add("payload round trip changed the answer");

        // The short line for tooltip mods (Jade): the quick look skips spawning and sums up the worst problem.
        net.wbmjunior.askwhy.answer.Summary wheatLine = net.wbmjunior.askwhy.answer.Summary.of(
                AskWhy.explainQuietly(player, Target.block(wheat(), Direction.UP)));
        if (wheatLine == null || wheatLine.kind() != net.wbmjunior.askwhy.answer.Line.Kind.BLOCKER) failures.add("summary: wheat has no blocker line");
        else AskWhy.LOG.info("Self-test summary wheat: {} (+{})", net.wbmjunior.askwhy.answer.Summary.shorten(wheatLine.text().getString(), 32), wheatLine.more());
        if (AskWhy.explainQuietly(player, Target.block(glassSpot().below(), Direction.UP)) != null) failures.add("summary: quick look answered for a block top");
        if (wheatLine != null) {
            RegistryFriendlyByteBuf sbuf = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess());
            net.wbmjunior.askwhy.answer.Summary.STREAM_CODEC.encode(sbuf, wheatLine);
            if (!net.wbmjunior.askwhy.answer.Summary.STREAM_CODEC.decode(sbuf).equals(wheatLine)) failures.add("summary round trip changed it");
        }
        String cut = net.wbmjunior.askwhy.answer.Summary.shorten("Too dark: light here is 3 (sky 0, torches and lamps 3), it needs 9", 32);
        if (!cut.equals("Too dark")) failures.add("summary shorten gave '" + cut + "'");
        cut = net.wbmjunior.askwhy.answer.Summary.shorten("You can only sleep at night or during a thunderstorm", 32);
        if (cut.length() > 32 || !cut.endsWith("…")) failures.add("summary long cut gave '" + cut + "'");

        askBugScenes();

        if (AskWhy.toChat(sample).getString().isEmpty()) failures.add("chat text empty");
        if (!AskWhy.commandRegistered) failures.add("no /askwhy command");
        AskWhy.ask(player, true);
    }

    private static Answer expect(String name, Target target, String... codes) {
        Answer answer = AskWhy.explain(player, target);
        AskWhy.LOG.info("Self-test {}: {}", name, AskWhy.toChat(answer).getString().replace('\n', '|'));
        for (String code : codes) {
            if (!answer.has(code)) {
                failures.add(name + ": expected " + code + ", got " + codes(answer));
                return null;
            }
        }
        return answer;
    }

    private static String codes(Answer answer) {
        List<String> out = new ArrayList<>();
        answer.lines().forEach(l -> out.add(l.code()));
        return out.toString();
    }

    private static void set(BlockPos pos, BlockState state) {
        level.setBlock(pos, state, 3);
    }

    /** A hollow 3x3x3 stone shell around {@code center}, with the inside cleared. */
    private static void box(BlockPos center, int r, BlockState wall) {
        for (int x = -r; x <= r; x++) for (int y = -r; y <= r; y++) for (int z = -r; z <= r; z++) {
            BlockPos p = center.offset(x, y, z);
            set(p, Math.abs(x) == r || Math.abs(y) == r || Math.abs(z) == r ? wall : Blocks.AIR.defaultBlockState());
        }
        // Put the inside floor back so things can stand there.
        set(center.below(), wall);
    }

    /** A sealed stone room, 1 x 2 inside, with {@code floorSpot} as its lower inside block. */
    private static void room(BlockPos floorSpot) {
        for (int x = -1; x <= 1; x++) for (int y = -1; y <= 2; y++) for (int z = -1; z <= 1; z++) {
            boolean wall = Math.abs(x) == 1 || Math.abs(z) == 1 || y == -1 || y == 2;
            set(floorSpot.offset(x, y, z), wall ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState());
        }
    }

    private static Entity spawn(EntityType<?> type, BlockPos pos, boolean baby) {
        Entity e = type.create(level);
        if (e == null) throw new IllegalStateException("could not create " + type);
        e.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
        if (e instanceof net.minecraft.world.entity.Mob mob) {
            mob.setNoAi(true);
            mob.setPersistenceRequired();
        }
        if (e instanceof net.minecraft.world.entity.AgeableMob ageable) ageable.setAge(baby ? -24000 : 0);
        if (!level.addFreshEntity(e)) throw new IllegalStateException("could not add " + type);
        return e;
    }

    private static ServerPlayer join(MinecraftServer server) {
        GameProfile profile = new GameProfile(new UUID(0xA5C11L, System.nanoTime()), "askwhy-test");
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(profile, false);
        ServerPlayer joined = new ServerPlayer(server, server.overworld(), cookie.gameProfile(), cookie.clientInformation());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        net.wbmjunior.askwhy.network.Network.Holder.instance.prepareTestConnection(connection);
        server.getPlayerList().placeNewPlayer(connection, joined, cookie);
        return joined;
    }

    private static void finish(MinecraftServer server) {
        ticks = -1;
        comparing = false;
        builtAt = -1;
        if (failures.isEmpty()) {
            AskWhy.LOG.info("ASKWHY SELFTEST PASSED");
        } else {
            AskWhy.LOG.error("ASKWHY SELFTEST FAILED: {}", failures);
        }
        server.halt(false);
    }
}
