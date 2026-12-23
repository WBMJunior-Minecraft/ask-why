package net.wbmjunior.askwhy.check;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.DiodeBlock;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.PoweredRailBlock;
import net.minecraft.world.level.block.RepeaterBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.piston.PistonStructureResolver;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.wbmjunior.askwhy.answer.Answer;
import net.wbmjunior.askwhy.answer.T;
import net.wbmjunior.askwhy.compat.Mc;
import net.wbmjunior.askwhy.mixin.DiodeBlockInvoker;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Where a redstone signal comes from, and why a piston, lamp, door or other part isn't on. Uses the same
 * signal reads the game uses (SignalGetter), so it shows what the block itself sees.
 */
public final class RedstoneCheck implements Check {
    /** How far back a dust line is followed before giving up. */
    static final int MAX_TRACE = 64;

    @Override
    public String subject() {
        return "redstone";
    }

    @Override
    public @Nullable Answer explain(ServerPlayer player, Target target) {
        if (!target.isBlock()) return null;
        ServerLevel level = player.serverLevel();
        BlockPos pos = target.pos();
        BlockState state = level.getBlockState(pos);
        if (Mc.isRedstoneWire(state)) return dust(level, pos, state);
        if (state.getBlock() instanceof DiodeBlock) return diode(level, pos, state);
        if (state.getBlock() instanceof PistonBaseBlock) return piston(level, pos, state);
        if (state.getBlock() instanceof HopperBlock) return hopper(level, pos, state);
        if (isConsumer(state)) return consumer(level, pos, state);
        return null;
    }

    /** Blocks that turn on with power and show it in their state: lamps, doors, trapdoors, gates, rails, dispensers, note blocks. */
    static boolean isConsumer(BlockState state) {
        if (state.isSignalSource() || state.getBlock() instanceof net.minecraft.world.level.block.TripWireBlock) return false;
        return state.hasProperty(BlockStateProperties.POWERED) || state.hasProperty(BlockStateProperties.TRIGGERED)
                || state.getBlock() instanceof net.minecraft.world.level.block.RedstoneLampBlock;
    }

    private static Answer dust(ServerLevel level, BlockPos pos, BlockState state) {
        int power = state.getValue(BlockStateProperties.POWER);
        Answer.Builder a = new Answer.Builder(T.t("redstone.dust_title", "Redstone dust, power %s", power));
        if (power == 0) {
            a.blocker("redstone.dust_off", T.t("redstone.dust_off", "No power reaches this dust. Nothing next to it is on, and no powered dust connects to it"));
            return a.build();
        }
        trace(level, pos, power, a);
        return a.build();
    }

    /** Follows the dust back toward the thing that powers it, one step stronger each time. */
    private static void trace(ServerLevel level, BlockPos start, int power, Answer.Builder a) {
        BlockPos current = start;
        int currentPower = power;
        List<BlockPos> path = new ArrayList<>();
        for (int step = 0; step < MAX_TRACE; step++) {
            // A non-dust neighbor that gives this dust its power is the source.
            for (Direction d : Direction.values()) {
                BlockPos n = current.relative(d);
                BlockState ns = level.getBlockState(n);
                if (Mc.isRedstoneWire(ns)) continue;
                BlockPos[] origin = {n};
                int s = signalNotFromDust(level, n, d, origin);
                if (s > 0 && s >= currentPower) {
                    a.point(n);
                    if (!origin[0].equals(n)) {
                        a.point(origin[0]);
                        ns = level.getBlockState(origin[0]);
                        n = origin[0];
                    }
                    for (BlockPos p : path) a.point(p);
                    a.fine("redstone.source", path.isEmpty()
                            ? T.t("redstone.source_near", "Powered by %s right next to it (marked)", ns.getBlock().getName())
                            : T.t("redstone.source", "Powered by %s at %s, %s dust away (marked)", ns.getBlock().getName(), T.pos(n), path.size()));
                    if (power < 15 && path.size() > 0) {
                        a.info("redstone.loss", T.t("redstone.loss", "Dust loses 1 power per block. A repeater brings it back to 15"));
                    }
                    return;
                }
            }
            BlockPos next = strongerDust(level, current, currentPower);
            if (next == null) break;
            path.add(next);
            current = next;
            currentPower = level.getBlockState(next).getValue(BlockStateProperties.POWER);
        }
        for (BlockPos p : path) a.point(p);
        a.info("redstone.source_far", T.t("redstone.source_far", "Its power comes along the marked dust; the source is farther than Ask Why follows"));
    }

    /**
     * The signal a non-dust block gives to the dust beside it, leaving out power that comes from dust
     * itself (dust powers the block under it, which would otherwise look like its own source). For a
     * solid block, {@code origin[0]} is set to whatever is powering that block.
     */
    private static int signalNotFromDust(ServerLevel level, BlockPos n, Direction d, BlockPos[] origin) {
        BlockState ns = level.getBlockState(n);
        if (!ns.isRedstoneConductor(level, n)) return level.getSignal(n, d);
        int best = 0;
        for (Direction dd : Direction.values()) {
            BlockPos src = n.relative(dd);
            if (Mc.isRedstoneWire(level.getBlockState(src))) continue;
            int s = level.getDirectSignal(src, dd);
            if (s > best) {
                best = s;
                origin[0] = src;
            }
        }
        return best;
    }

    private static @Nullable BlockPos strongerDust(ServerLevel level, BlockPos pos, int power) {
        BlockPos best = null;
        int bestPower = power;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            for (int dy = -1; dy <= 1; dy++) {
                BlockPos n = pos.relative(d).above(dy);
                BlockState ns = level.getBlockState(n);
                if (Mc.isRedstoneWire(ns) && ns.getValue(BlockStateProperties.POWER) > bestPower) {
                    best = n;
                    bestPower = ns.getValue(BlockStateProperties.POWER);
                }
            }
        }
        return best;
    }

    private static Answer diode(ServerLevel level, BlockPos pos, BlockState state) {
        DiodeBlockInvoker diode = (DiodeBlockInvoker) state.getBlock();
        Answer.Builder a = new Answer.Builder(state.getBlock().getName());
        Direction facing = state.getValue(HorizontalDirectionalBlock.FACING);
        BlockPos back = pos.relative(facing);
        int input = diode.askwhy$inputSignal(level, pos, state);
        int side = diode.askwhy$sideSignal(level, pos, state);
        if (input == 0) {
            a.point(back);
            a.blocker("redstone.no_input", T.t("redstone.no_input", "No signal at its input. It only takes power from the back (marked), not the sides"));
        } else {
            a.fine("redstone.input", T.t("redstone.input", "Signal %s at its input", input));
        }
        if (state.getBlock() instanceof RepeaterBlock) {
            if (state.getValue(RepeaterBlock.LOCKED)) {
                pointSides(level, pos, facing, a);
                a.blocker("redstone.locked", T.t("redstone.locked", "It's locked: a repeater or comparator is powering its side (marked). A locked repeater keeps its output as it was"));
            }
            a.info("redstone.delay", T.t("redstone.delay", "Delay %s (%s seconds)", state.getValue(RepeaterBlock.DELAY),
                    String.format(java.util.Locale.ROOT, "%.1f", state.getValue(RepeaterBlock.DELAY) * 0.1)));
        } else if (state.getBlock() instanceof ComparatorBlock) {
            boolean subtract = state.getValue(ComparatorBlock.MODE) == net.minecraft.world.level.block.state.properties.ComparatorMode.SUBTRACT;
            if (side > 0) pointSides(level, pos, facing, a);
            if (subtract) {
                int out = Math.max(input - side, 0);
                if (out == 0 && input > 0) {
                    a.blocker("redstone.subtract", T.t("redstone.subtract", "Subtract mode (front torch on): side signal %s cancels input %s, so the output is 0", side, input));
                } else {
                    a.info("redstone.subtract_out", T.t("redstone.subtract_out", "Subtract mode: input %s minus side %s gives %s", input, side, out));
                }
            } else if (side > input) {
                a.blocker("redstone.compare", T.t("redstone.compare", "Compare mode: the side signal %s is stronger than the input %s, so the output is off", side, input));
            } else if (input > 0) {
                a.fine("redstone.compare_ok", T.t("redstone.compare_ok", "Compare mode: input %s passes through (side %s)", input, side));
            }
        }
        return a.build();
    }

    private static void pointSides(ServerLevel level, BlockPos pos, Direction facing, Answer.Builder a) {
        for (Direction d : new Direction[]{facing.getClockWise(), facing.getCounterClockWise()}) {
            if (level.getSignal(pos.relative(d), d) > 0) a.point(pos.relative(d));
        }
    }

    private static Answer piston(ServerLevel level, BlockPos pos, BlockState state) {
        Answer.Builder a = new Answer.Builder(state.getBlock().getName());
        Direction facing = state.getValue(BlockStateProperties.FACING);
        boolean extended = state.getValue(PistonBaseBlock.EXTENDED);
        boolean direct = sources(level, pos, facing, a);
        boolean fromAbove = false;
        if (!direct) {
            BlockPos above = pos.above();
            for (Direction d : Direction.values()) {
                if (d != Direction.DOWN && level.hasSignal(above.relative(d), d)) {
                    fromAbove = true;
                    a.point(above.relative(d));
                }
            }
        }
        boolean powered = direct || fromAbove;
        if (!powered) {
            nearMisses(level, pos, a);
            a.blocker("redstone.unpowered", T.t("redstone.unpowered", "No redstone power reaches it"));
            if (extended) a.info("redstone.stuck_out", T.t("redstone.stuck_out", "It's still pushed out. It pulls back on the next block update"));
            return a.build();
        }
        if (fromAbove) {
            a.info("redstone.quasi", T.t("redstone.quasi", "It's only powered through the space above it (marked). Pistons count that, but only notice when a block next to them changes"));
        }
        if (!extended) {
            PistonStructureResolver resolver = new PistonStructureResolver(level, pos, facing, true);
            if (!resolver.resolve()) {
                explainPush(level, pos, facing, a);
            } else {
                a.info("redstone.will_push", T.t("redstone.will_push", "It's powered and can push. It moves on the next block update"));
            }
        } else {
            a.fine("redstone.extended", T.t("redstone.extended", "It's powered and pushed out"));
        }
        return a.build();
    }

    /**
     * Finds why PistonStructureResolver refused, by walking the same blocks it does: the line in front,
     * then everything slime or honey drags along, each with its own line in front of it.
     */
    private static void explainPush(ServerLevel level, BlockPos pos, Direction facing, Answer.Builder a) {
        java.util.LinkedHashSet<BlockPos> moving = new java.util.LinkedHashSet<>();
        java.util.ArrayDeque<BlockPos> sticky = new java.util.ArrayDeque<>();
        if (pushLine(level, pos, facing, pos.relative(facing), true, moving, sticky, a)) {
            while (!sticky.isEmpty()) {
                BlockPos s = sticky.poll();
                BlockState glue = level.getBlockState(s);
                for (Direction d : Direction.values()) {
                    if (d == facing) continue;
                    BlockPos n = s.relative(d);
                    if (moving.contains(n) || !sticks(glue, level.getBlockState(n))) continue;
                    if (!pushLine(level, pos, facing, n, false, moving, sticky, a)) return;
                }
            }
            a.blocker("redstone.push_other", T.t("redstone.push_other", "Something attached by slime or honey can't be moved, or it would push more than 12 blocks"));
        }
    }

    /** One line of blocks to push, from {@code start} forward. Returns false once it has named the blocker. */
    private static boolean pushLine(ServerLevel level, BlockPos piston, Direction facing, BlockPos start, boolean head,
                                    java.util.Set<BlockPos> moving, java.util.Deque<BlockPos> sticky, Answer.Builder a) {
        for (BlockPos p = start; ; p = p.relative(facing)) {
            BlockState s = level.getBlockState(p);
            if (s.isAir() || moving.contains(p)) return true;
            boolean attached = !head && p.equals(start);
            if (attached && !PistonBaseBlock.isPushable(s, level, p, facing, false, facing)) return true; // stays behind
            if (!attached && Mc.popsWhenPushed(s)) return true;
            if (p.equals(piston) || !PistonBaseBlock.isPushable(s, level, p, facing, true, facing)) {
                a.point(p);
                a.blocker("redstone.immovable", T.t("redstone.immovable", "It can't move %s (marked). Obsidian, bedrock, chests with items and some other blocks never move", s.getBlock().getName()));
                return false;
            }
            moving.add(p);
            if (isSticky(s)) sticky.add(p);
            if (moving.size() > PistonStructureResolver.MAX_PUSH_DEPTH) {
                a.point(p);
                a.blocker("redstone.too_many", T.t("redstone.too_many", "It would push more than 12 blocks. A piston pushes 12 at most"));
                return false;
            }
        }
    }

    private static boolean isSticky(BlockState s) {
        return s.is(net.minecraft.world.level.block.Blocks.SLIME_BLOCK) || s.is(net.minecraft.world.level.block.Blocks.HONEY_BLOCK);
    }

    /** Slime and honey hold on to every block next to them except each other. */
    private static boolean sticks(BlockState a, BlockState b) {
        if (a.is(net.minecraft.world.level.block.Blocks.HONEY_BLOCK) && b.is(net.minecraft.world.level.block.Blocks.SLIME_BLOCK)) return false;
        if (a.is(net.minecraft.world.level.block.Blocks.SLIME_BLOCK) && b.is(net.minecraft.world.level.block.Blocks.HONEY_BLOCK)) return false;
        return isSticky(a) || isSticky(b);
    }

    private static Answer hopper(ServerLevel level, BlockPos pos, BlockState state) {
        Answer.Builder a = new Answer.Builder(state.getBlock().getName());
        if (!state.getValue(HopperBlock.ENABLED)) {
            sources(level, pos, null, a);
            a.blocker("redstone.hopper_locked", T.t("redstone.hopper_locked", "Redstone power is locking it (source marked). A powered hopper doesn't move items"));
        } else {
            a.fine("redstone.hopper_open", T.t("redstone.hopper_open", "No redstone is locking it"));
        }
        return a.build();
    }

    private static Answer consumer(ServerLevel level, BlockPos pos, BlockState state) {
        Answer.Builder a = new Answer.Builder(state.getBlock().getName());
        boolean powered = sources(level, pos, null, a);
        if (!powered && state.getBlock() instanceof DoorBlock) {
            // DoorBlock.neighborChanged: power at either half opens the whole door.
            boolean lower = state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER;
            BlockPos other = lower ? pos.above() : pos.below();
            if (level.getBlockState(other).is(state.getBlock()) && sources(level, other, null, a)) {
                powered = true;
                a.info("redstone.door_half", lower
                        ? T.t("redstone.door_top", "That power reaches the door's top half. A door opens when either half is powered")
                        : T.t("redstone.door_bottom", "That power reaches the door's bottom half. A door opens when either half is powered"));
            }
        }
        if (!powered && state.getBlock() instanceof DispenserBlock) {
            // DispenserBlock.neighborChanged: power next to the space above counts too, as for pistons.
            boolean fromAbove = false;
            BlockPos above = pos.above();
            for (Direction d : Direction.values()) {
                if (d != Direction.DOWN && level.hasSignal(above.relative(d), d)) {
                    fromAbove = true;
                    a.point(above.relative(d));
                }
            }
            if (fromAbove) {
                powered = true;
                a.info("redstone.quasi", T.t("redstone.quasi_dispenser", "It's only powered through the space above it (marked). Dispensers and droppers count that, but only notice when a block next to them changes"));
            }
        }
        if (!powered && state.getBlock() instanceof PoweredRailBlock && state.getValue(PoweredRailBlock.POWERED)) {
            // PoweredRailBlock.findPoweredRailSignal: power passes along up to 8 connected rails.
            powered = true;
            a.fine("redstone.rail_chain", T.t("redstone.rail_chain", "Powered through the rails it connects to. Powered and activator rails pass power along up to 8 rails"));
        }
        if (!powered) {
            nearMisses(level, pos, a);
            a.blocker("redstone.unpowered", T.t("redstone.unpowered", "No redstone power reaches it"));
            if (state.getBlock() instanceof PoweredRailBlock) {
                a.info("redstone.rail_reach", T.t("redstone.rail_reach", "A rail can also be powered through up to 8 connected rails of the same kind"));
            }
        }
        return a.build();
    }

    /** Lists every side that sends power in. Returns true if any does. */
    private static boolean sources(ServerLevel level, BlockPos pos, @Nullable Direction skip, Answer.Builder a) {
        boolean any = false;
        for (Direction d : Direction.values()) {
            if (d == skip) continue;
            BlockPos n = pos.relative(d);
            int s = level.getSignal(n, d);
            if (s > 0) {
                any = true;
                a.point(n);
                a.fine("redstone.side_" + d.getName(), T.t("redstone.powered_from", "Power %s from %s on the %s side (marked)",
                        s, level.getBlockState(n).getBlock().getName(), side(d)));
            }
        }
        return any;
    }

    /** Powered dust or a repeater right next to it that points elsewhere: the usual reason a build doesn't fire. */
    private static void nearMisses(ServerLevel level, BlockPos pos, Answer.Builder a) {
        for (Direction d : Direction.values()) {
            BlockPos n = pos.relative(d);
            BlockState ns = level.getBlockState(n);
            if (Mc.isRedstoneWire(ns) && ns.getValue(BlockStateProperties.POWER) > 0) {
                a.point(n);
                a.blocker("redstone.dust_misses", T.t("redstone.dust_misses", "The powered dust next to it (marked) doesn't point into it. Dust only powers the blocks it runs into"));
                return;
            }
            if (ns.getBlock() instanceof DiodeBlock && ns.getValue(DiodeBlock.POWERED)
                    && ns.getValue(HorizontalDirectionalBlock.FACING) != d) {
                a.point(n);
                a.blocker("redstone.diode_misses", T.t("redstone.diode_misses", "The %s next to it (marked) is on but faces another way", ns.getBlock().getName()));
                return;
            }
        }
    }

    private static Component side(Direction d) {
        return switch (d) {
            case UP -> T.t("side.top", "top");
            case DOWN -> T.t("side.bottom", "bottom");
            case NORTH -> T.t("side.north", "north");
            case SOUTH -> T.t("side.south", "south");
            case EAST -> T.t("side.east", "east");
            case WEST -> T.t("side.west", "west");
        };
    }
}
