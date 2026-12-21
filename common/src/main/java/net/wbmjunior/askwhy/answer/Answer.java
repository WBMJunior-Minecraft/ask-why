package net.wbmjunior.askwhy.answer;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * What the server says about the thing a player asked about.
 *
 * @param title the thing, for example "Wheat" or "Red Bed"
 * @param lines the reasons, blockers first
 * @param entities entity ids to make glow for the asking player
 * @param blocks block positions to point at with particles
 * @param icon a picture of the thing for the panel's title row; empty for none
 */
public record Answer(Component title, List<Line> lines, List<Integer> entities, List<BlockPos> blocks, ItemStack icon) {
    public Answer(Component title, List<Line> lines, List<Integer> entities, List<BlockPos> blocks) {
        this(title, lines, entities, blocks, ItemStack.EMPTY);
    }

    /** The same answer with a picture of what was asked about. */
    public Answer withIcon(ItemStack stack) {
        return new Answer(title, lines, entities, blocks, stack == null ? ItemStack.EMPTY : stack.copyWithCount(1));
    }

    /** Has a blocker. */
    public boolean blocked() {
        for (Line line : lines) if (line.kind() == Line.Kind.BLOCKER) return true;
        return false;
    }

    /** Has a line that slows it down. */
    public boolean slowed() {
        for (Line line : lines) if (line.kind() == Line.Kind.SLOWS) return true;
        return false;
    }

    /** Has a line saying a rule passes. */
    public boolean fine() {
        for (Line line : lines) if (line.kind() == Line.Kind.FINE) return true;
        return false;
    }

    public boolean has(String code) {
        for (Line line : lines) if (line.code().equals(code)) return true;
        return false;
    }

    /** Collects lines in any order and sorts them blockers first when built. */
    public static final class Builder {
        private final Component title;
        private final List<Line> lines = new ArrayList<>();
        private final List<Integer> entities = new ArrayList<>();
        private final List<BlockPos> blocks = new ArrayList<>();

        public Builder(Component title) {
            this.title = title;
        }

        public Builder blocker(String code, Component text) {
            lines.add(new Line(Line.Kind.BLOCKER, text, code));
            return this;
        }

        public Builder slows(String code, Component text) {
            lines.add(new Line(Line.Kind.SLOWS, text, code));
            return this;
        }

        public Builder fine(String code, Component text) {
            lines.add(new Line(Line.Kind.FINE, text, code));
            return this;
        }

        public Builder info(String code, Component text) {
            lines.add(new Line(Line.Kind.INFO, text, code));
            return this;
        }

        public Builder glow(int entityId) {
            if (entities.size() < 64 && !entities.contains(entityId)) entities.add(entityId);
            return this;
        }

        public Builder point(BlockPos pos) {
            if (blocks.size() < 64 && !blocks.contains(pos)) blocks.add(pos.immutable());
            return this;
        }

        public boolean blocked() {
            for (Line line : lines) if (line.kind() == Line.Kind.BLOCKER) return true;
            return false;
        }

        public Answer build() {
            List<Line> sorted = new ArrayList<>(lines);
            sorted.sort((a, b) -> Integer.compare(a.kind().ordinal(), b.kind().ordinal()));
            return new Answer(title, List.copyOf(sorted), List.copyOf(entities), List.copyOf(blocks));
        }
    }
}
