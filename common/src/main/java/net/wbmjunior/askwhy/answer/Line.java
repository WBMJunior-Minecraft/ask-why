package net.wbmjunior.askwhy.answer;

import net.minecraft.network.chat.Component;

/**
 * One line of an answer.
 *
 * @param kind what the line means for the player (it sets the colour and the mark in front)
 * @param text what to show
 * @param code a short stable id for the reason, such as "bed.monsters"; tests and other mods read this
 */
public record Line(Kind kind, Component text, String code) {
    public enum Kind {
        /** This stops it from working. */
        BLOCKER,
        /** It works, but this makes it slower or less likely. */
        SLOWS,
        /** A rule it passes. */
        FINE,
        /** Something useful to know. */
        INFO;

        private static final Kind[] VALUES = values();

        public static Kind byId(int id) {
            return id >= 0 && id < VALUES.length ? VALUES[id] : INFO;
        }
    }
}
