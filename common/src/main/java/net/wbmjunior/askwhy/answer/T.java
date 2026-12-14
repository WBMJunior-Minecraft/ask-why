package net.wbmjunior.askwhy.answer;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * Text helper. Every line is translatable under "askwhy.&lt;code&gt;" with the English text as the
 * fallback, so the client mod's language files can translate it and vanilla clients still read English.
 */
public final class T {
    private T() {}

    public static MutableComponent t(String key, String english, Object... args) {
        return Component.translatableWithFallback("askwhy." + key, english, args);
    }

    /** "1:05" for 65 seconds, "3 s" under a minute. */
    public static String duration(long ticks) {
        long seconds = Math.max(0, (ticks + 19) / 20);
        if (seconds < 60) return seconds + " s";
        long minutes = seconds / 60;
        if (minutes < 60) return String.format(java.util.Locale.ROOT, "%d:%02d", minutes, seconds % 60);
        return String.format(java.util.Locale.ROOT, "%d:%02d:%02d", minutes / 60, minutes % 60, seconds % 60);
    }

    /** Whole percent, never shown as 0 or 100 when it isn't exactly that. */
    public static String percent(double chance) {
        if (chance <= 0) return "0%";
        if (chance >= 1) return "100%";
        long p = Math.round(chance * 100);
        if (p == 0) return "under 1%";
        if (p == 100) return "over 99%";
        return p + "%";
    }

    public static String pos(net.minecraft.core.BlockPos pos) {
        return pos.getX() + ", " + pos.getY() + ", " + pos.getZ();
    }
}
