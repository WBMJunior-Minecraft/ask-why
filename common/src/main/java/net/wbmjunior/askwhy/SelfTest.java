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
import net.minecraft.world.entity.EntitySpawnReason;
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

    static void run(MinecraftServer server) {
        failures = new ArrayList<>();
        try {
            level = server.overworld();
            server.setDifficulty(Difficulty.NORMAL, true);
            BlockPos spawn = level.getRespawnData().pos();
            o = new BlockPos(spawn.getX(), 200, spawn.getZ());
            // Keep the scene's chunks loaded from the start: mobs aren't saved away when the fake
            // player's chunks load slowly (a fresh world on NeoForge did this in CI), and an earlier
            // run's mobs are loaded in time to be cleared before building.
            for (int cx = (o.getX() - 16) >> 4; cx <= (o.getX() + 16) >> 4; cx++)
                for (int cz = (o.getZ() - 16) >> 4; cz <= (o.getZ() + 16) >> 4; cz++)
                    level.setChunkForced(cx, cz, true);
            player = join(server);
            player.setGameMode(GameType.SURVIVAL);
            player.snapTo(o.getX() + 0.5, o.getY() + 1, o.getZ() + 0.5, 0, 0);
            ticks = 0;
        } catch (Throwable t) {
            AskWhy.LOG.error("Self-test error", t);
            failures.add("setup: " + t);
            finish(server);
        }
    }

    static void tick(MinecraftServer server) {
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
        } else if (builtAt >= 0 && ticks >= builtAt + ASK_AFTER && (settled() || ticks >= GIVE_UP)) {
            AskWhy.LOG.info("Self-test asking at tick {} (built at {})", ticks, builtAt);
            try {
                ask();
            } catch (Throwable t) {
                AskWhy.LOG.error("Self-test error", t);
                failures.add("asking: " + t);
            }
            finish(server);
        }
    }

    private static boolean chunksLoaded() {
        for (int cx = (o.getX() - 16) >> 4; cx <= (o.getX() + 16) >> 4; cx++)
            for (int cz = (o.getZ() - 16) >> 4; cz <= (o.getZ() + 16) >> 4; cz++)
                if (!level.areEntitiesLoaded(net.minecraft.world.level.ChunkPos.pack(cx, cz))) return false;
        return true;
    }

    /** The mobs are in the world and the torch's light has spread. */
    private static boolean settled() {
        for (Entity e : spawned) if (level.getEntity(e.getId()) == null) return false;
        return !level.getChunkSource().getLightEngine().hasLightWork()
                && level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, torchSpot()) > 0;
    }

    // Scene positions, all relative to o (the platform's centre at y 200).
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
        player.snapTo(bedFoot().getX() + 0.5, bedFoot().getY() + 2, bedFoot().getZ() + 0.5, 0, 90);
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
        Entity e = type.create(level, EntitySpawnReason.COMMAND);
        if (e == null) throw new IllegalStateException("could not create " + type);
        e.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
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
        server.getPlayerList().placeNewPlayer(connection, joined, cookie);
        return joined;
    }

    private static void finish(MinecraftServer server) {
        ticks = -1;
        builtAt = -1;
        if (failures.isEmpty()) {
            AskWhy.LOG.info("ASKWHY SELFTEST PASSED");
        } else {
            AskWhy.LOG.error("ASKWHY SELFTEST FAILED: {}", failures);
        }
        server.halt(false);
    }
}
