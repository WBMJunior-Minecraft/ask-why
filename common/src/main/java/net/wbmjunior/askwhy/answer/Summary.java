package net.wbmjunior.askwhy.answer;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import org.jspecify.annotations.Nullable;

/**
 * The one-line version of an answer, for tooltip mods such as Jade.
 *
 * @param kind BLOCKER or SLOWS, whichever is worst
 * @param text the first reason of that kind, in full; the client shortens it
 * @param code that reason's code; the client shows "askwhy.short.&lt;code&gt;" when its language has one
 * @param more how many other reasons of that kind or worse there are
 */
public record Summary(Line.Kind kind, Component text, String code, int more) {
    public static final StreamCodec<RegistryFriendlyByteBuf, Summary> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, s -> s.kind().ordinal(),
            ComponentSerialization.STREAM_CODEC, Summary::text,
            ByteBufCodecs.stringUtf8(128), Summary::code,
            ByteBufCodecs.VAR_INT, Summary::more,
            (kind, text, code, more) -> new Summary(Line.Kind.byId(kind), text, code, Math.max(0, Math.min(more, 99))));

    /** The worst problem in an answer, or null when nothing is wrong. */
    public static @Nullable Summary of(@Nullable Answer answer) {
        if (answer == null) return null;
        Line.Kind kind = answer.blocked() ? Line.Kind.BLOCKER : answer.slowed() ? Line.Kind.SLOWS : null;
        if (kind == null) return null;
        Line first = null;
        int count = 0;
        for (Line line : answer.lines()) {
            boolean counts = line.kind() == Line.Kind.BLOCKER || (kind == Line.Kind.SLOWS && line.kind() == Line.Kind.SLOWS);
            if (!counts) continue;
            if (first == null && line.kind() == kind) first = line;
            count++;
        }
        if (first == null) return null;
        return new Summary(kind, first.text(), first.code(), count - 1);
    }

    /**
     * The first part of a reason, short enough for one tooltip line: the text up to the first
     * ". ", ": " or "; ", then cut at a word if it is still longer than {@code max} characters.
     */
    public static String shorten(String text, int max) {
        String s = text.strip();
        int cut = s.length();
        for (String stop : new String[] {". ", ": ", "; "}) {
            int i = s.indexOf(stop);
            if (i > 0 && i < cut) cut = i;
        }
        s = s.substring(0, cut);
        if (s.endsWith(".")) s = s.substring(0, s.length() - 1);
        if (s.length() <= max) return s;
        int space = s.lastIndexOf(' ', max - 1);
        return (space > max / 2 ? s.substring(0, space) : s.substring(0, max - 1)).stripTrailing() + "…";
    }
}
