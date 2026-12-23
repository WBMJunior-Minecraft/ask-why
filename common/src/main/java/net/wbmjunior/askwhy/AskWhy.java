package net.wbmjunior.askwhy;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.Entity;
import net.wbmjunior.askwhy.answer.Answer;
import net.wbmjunior.askwhy.answer.Line;
import net.wbmjunior.askwhy.answer.T;
import net.wbmjunior.askwhy.check.AnimalCheck;
import net.wbmjunior.askwhy.check.BedCheck;
import net.wbmjunior.askwhy.check.Check;
import net.wbmjunior.askwhy.check.FarmlandCheck;
import net.wbmjunior.askwhy.check.PlantCheck;
import net.wbmjunior.askwhy.check.RedstoneCheck;
import net.wbmjunior.askwhy.check.SpawnCheck;
import net.wbmjunior.askwhy.check.Target;
import net.wbmjunior.askwhy.check.VillagerCheck;
import net.wbmjunior.askwhy.config.ServerConfig;
import net.wbmjunior.askwhy.network.AnswerPayload;
import net.wbmjunior.askwhy.network.Network;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Loader-independent entry points. The Fabric and NeoForge modules only forward their events here. */
public final class AskWhy {
    public static final String MOD_ID = "askwhy";
    public static final Logger LOG = LoggerFactory.getLogger("Ask Why");

    /** Checked in this order; the first that knows the target answers. Spawning goes last: it answers for any block top. */
    public static final List<Check> CHECKS = List.of(
            new VillagerCheck(), new AnimalCheck(),
            new BedCheck(), new RedstoneCheck(), new PlantCheck(), new FarmlandCheck(), new SpawnCheck());

    /** One question per half second per player is plenty, and keeps a held key or a macro cheap. */
    private static final int MIN_TICKS_BETWEEN = 10;
    private static final Map<UUID, Integer> LAST_ASK = new HashMap<>();

    private AskWhy() {}

    public static void onServerStarting(MinecraftServer server, Path configDir) {
        ServerConfig.load(configDir);
        LAST_ASK.clear();
    }

    public static void onServerStarted(MinecraftServer server) {
        if (SelfTest.enabled()) SelfTest.runNextTick();
    }

    public static void onServerTick(MinecraftServer server) {
        if (SelfTest.enabled()) SelfTest.tick(server);
    }

    /** For the self-test: set once the loader has handed us the command dispatcher. */
    static boolean commandRegistered;

    public static void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher) {
        commandRegistered = true;
        dispatcher.register(Commands.literal("askwhy").executes(ctx -> {
            ServerPlayer player = ctx.getSource().getPlayerOrException();
            if (!ServerConfig.allowCommand) {
                ctx.getSource().sendFailure(T.t("command.off", "The /askwhy command is turned off on this server"));
                return 0;
            }
            ask(player, true);
            return 1;
        }));
    }

    /** A player asked, by key (mod on the client) or by command. */
    public static void ask(ServerPlayer player, boolean byCommand) {
        int now = player.serverLevel().getServer().getTickCount();
        Integer last = LAST_ASK.get(player.getUUID());
        if (last != null && now - last < MIN_TICKS_BETWEEN && now >= last) return;
        LAST_ASK.put(player.getUUID(), now);
        Target target = Target.find(player, ServerConfig.range);
        Answer answer = explain(player, target);
        if (answer.icon().isEmpty()) answer = answer.withIcon(iconFor(player, target));
        deliver(player, answer, byCommand);
    }

    /** A picture of what the player asked about, the way pick-block would give it. Empty if there is none. */
    public static ItemStack iconFor(ServerPlayer player, Target target) {
        try {
            if (target.entity() != null) {
                ItemStack pick = target.entity().getPickResult();
                return pick == null ? ItemStack.EMPTY : pick;
            }
            if (target.pos() != null) {
                return cloneItem(player.serverLevel(), target.pos());
            }
        } catch (RuntimeException e) {
            // A modded block or entity can throw here; a missing picture is fine.
        }
        return ItemStack.EMPTY;
    }

    private static ItemStack cloneItem(ServerLevel level, BlockPos pos) {
        net.minecraft.world.level.block.state.BlockState state = level.getBlockState(pos);
        return state.getBlock().getCloneItemStack(level, pos, state);
    }

    /**
     * The quick look a tooltip mod shows while the player just looks at something: every check except
     * where monsters spawn (that one answers for any block top), and nothing when no check applies or one fails.
     */
    public static @org.jspecify.annotations.Nullable Answer explainQuietly(ServerPlayer player, Target target) {
        for (Check check : CHECKS) {
            if (check instanceof SpawnCheck || !ServerConfig.enabled(check.subject())) continue;
            try {
                Answer answer = check.explain(player, target);
                if (answer != null) return idleRedstone(answer) ? null : answer;
            } catch (RuntimeException e) {
                return null;
            }
        }
        return null;
    }

    /** Lines that only say a redstone part is switched off, with nothing near it that looks meant to power it. */
    private static final java.util.Set<String> IDLE = java.util.Set.of("redstone.unpowered", "redstone.dust_off", "redstone.no_input");

    /**
     * Every door, lamp and rail in a world is unpowered most of the time, so the quick look keeps quiet
     * about that and only speaks up when something else is wrong. Asking with the key still explains it.
     */
    private static boolean idleRedstone(Answer answer) {
        boolean idle = false;
        for (net.wbmjunior.askwhy.answer.Line line : answer.lines()) {
            if (line.kind() != net.wbmjunior.askwhy.answer.Line.Kind.BLOCKER) continue;
            if (!IDLE.contains(line.code())) return false;
            idle = true;
        }
        return idle;
    }

    /** Runs the checks on a target. Never null: when nothing applies, says what Ask Why can explain. */
    public static Answer explain(ServerPlayer player, Target target) {
        for (Check check : CHECKS) {
            if (!ServerConfig.enabled(check.subject())) continue;
            try {
                Answer answer = check.explain(player, target);
                if (answer != null) return answer;
            } catch (RuntimeException e) {
                // A modded block can break an assumption. Say so instead of throwing in the player's face.
                LOG.warn("Ask Why's {} check failed", check.subject(), e);
                return new Answer.Builder(T.t("title", "Ask Why"))
                        .info("error", T.t("error", "Something here confused Ask Why, so it can't explain it. The server log has details"))
                        .build();
            }
        }
        Answer.Builder a = new Answer.Builder(T.t("title", "Ask Why"));
        if (target.isEntity() || target.isBlock()) {
            a.info("nothing", T.t("nothing", "Ask Why doesn't know about this yet. It explains beds, crops, saplings, farmland, animals, villagers, redstone, and where monsters spawn (look at the top of a block)"));
        } else {
            a.info("nothing_looked", T.t("nothing_looked", "Look at a bed, crop, animal, villager, redstone part, or the top of a block, then ask"));
        }
        return a.build();
    }

    public static void deliver(ServerPlayer player, Answer answer, boolean byCommand) {
        boolean modded = Network.Holder.instance.canReceive(player);
        if (modded) Network.Holder.instance.send(player, new AnswerPayload(answer));
        if (!modded || byCommand) {
            player.sendSystemMessage(toChat(answer));
            // Vanilla clients can't make entities glow just for one player, so point at them instead.
            if (!modded) {
                for (int id : answer.entities()) {
                    Entity e = player.serverLevel().getEntity(id);
                    if (e != null) particle(player, e.getX(), e.getY() + e.getBbHeight() + 0.3, e.getZ());
                }
            }
        }
        for (BlockPos pos : answer.blocks()) particle(player, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5);
    }

    private static void particle(ServerPlayer player, double x, double y, double z) {
        ServerLevel level = player.serverLevel();
        level.sendParticles(player, ParticleTypes.HAPPY_VILLAGER, true, x, y, z, 6, 0.2, 0.2, 0.2, 0.0);
    }

    public static Component toChat(Answer answer) {
        MutableComponent out = Component.empty().append(answer.title().copy().withStyle(ChatFormatting.BOLD));
        for (Line line : answer.lines()) {
            out.append("\n").append(Component.literal(symbol(line.kind()) + " ").withStyle(color(line.kind())))
                    .append(line.text().copy().withStyle(line.kind() == Line.Kind.INFO ? ChatFormatting.GRAY : ChatFormatting.WHITE));
        }
        return out;
    }

    public static String symbol(Line.Kind kind) {
        return switch (kind) {
            case BLOCKER -> "✖";
            case SLOWS -> "▲";
            case FINE -> "✔";
            case INFO -> "•";
        };
    }

    public static ChatFormatting color(Line.Kind kind) {
        return switch (kind) {
            case BLOCKER -> ChatFormatting.RED;
            case SLOWS -> ChatFormatting.GOLD;
            case FINE -> ChatFormatting.GREEN;
            case INFO -> ChatFormatting.GRAY;
        };
    }
}
