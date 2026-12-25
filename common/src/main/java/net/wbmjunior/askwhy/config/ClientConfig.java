package net.wbmjunior.askwhy.config;

import net.wbmjunior.askwhy.AskWhy;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Properties;

/**
 * config/askwhy-client.properties: how the answer panel looks and behaves. Read at startup, written back
 * with any missing keys, and saved again by the settings screen.
 */
public final class ClientConfig {
    /** Where the panel sits on screen. */
    public enum Position {
        TOP, TOP_LEFT, TOP_RIGHT;

        static Position parse(String s) {
            if (s == null) return TOP;
            try {
                return valueOf(s.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                return TOP;
            }
        }
    }

    /** Seconds the panel stays up after you let go of the key. */
    public static int panelSeconds = 6;
    /** Seconds marked mobs keep glowing after you let go of the key. */
    public static int glowSeconds = 5;
    /** Close the panel early once you look away or walk off. */
    public static boolean closeWhenLookingAway = true;
    /** Show every line straight away, not only the problems. */
    public static boolean showDetails = false;
    /** Where the panel sits. */
    public static Position position = Position.TOP;
    /** Panel size in percent of normal. */
    public static int scalePercent = 100;
    /** How solid the panel's background is, in percent. */
    public static int backgroundPercent = 85;
    /** Show a picture of the thing in the panel's title row. */
    public static boolean showIcon = true;
    /** Not a setting: the player has been told that Xaero's Minimap uses the same key, and isn't told again. */
    public static boolean sharedKeyNoticeShown = false;

    private static Path file;

    private ClientConfig() {}

    public static void load(Path configDir) {
        file = configDir.resolve("askwhy-client.properties");
        Properties props = new Properties();
        if (Files.exists(file)) {
            try (Reader reader = Files.newBufferedReader(file)) {
                props.load(reader);
            } catch (IOException | IllegalArgumentException e) {
                // IllegalArgumentException: a broken unicode escape (backslash u) in a hand-edited file.
                props.clear();
                AskWhy.LOG.warn("Could not read {}, using defaults", file, e);
            }
        }
        panelSeconds = clamp(parseInt(props.getProperty("panelSeconds"), 6), 1, 60);
        // 0.1.2 wrote glowSeconds=15; WBMJunior found that too long, so that old default moves to 5.
        boolean oldFile = props.getProperty("configVersion") == null;
        int glow = parseInt(props.getProperty("glowSeconds"), 5);
        if (oldFile && glow == 15) glow = 5;
        glowSeconds = clamp(glow, 1, 60);
        closeWhenLookingAway = parseBool(props.getProperty("closeWhenLookingAway"), true);
        showDetails = parseBool(props.getProperty("showDetails"), false);
        position = Position.parse(props.getProperty("position"));
        scalePercent = clamp(parseInt(props.getProperty("scalePercent"), 100), 50, 200);
        backgroundPercent = clamp(parseInt(props.getProperty("backgroundPercent"), 85), 0, 100);
        showIcon = parseBool(props.getProperty("showIcon"), true);
        sharedKeyNoticeShown = parseBool(props.getProperty("sharedKeyNoticeShown"), false);
        save();
    }

    /** Writes the current settings. */
    public static void save() {
        if (file == null) return;
        Properties out = new Properties();
        out.setProperty("configVersion", "3");
        out.setProperty("panelSeconds", Integer.toString(panelSeconds));
        out.setProperty("glowSeconds", Integer.toString(glowSeconds));
        out.setProperty("closeWhenLookingAway", Boolean.toString(closeWhenLookingAway));
        out.setProperty("showDetails", Boolean.toString(showDetails));
        out.setProperty("position", position.name().toLowerCase(Locale.ROOT));
        out.setProperty("scalePercent", Integer.toString(scalePercent));
        out.setProperty("backgroundPercent", Integer.toString(backgroundPercent));
        out.setProperty("showIcon", Boolean.toString(showIcon));
        out.setProperty("sharedKeyNoticeShown", Boolean.toString(sharedKeyNoticeShown));
        try {
            Files.createDirectories(file.getParent());
            try (Writer writer = Files.newBufferedWriter(file)) {
                out.store(writer, "Ask Why panel. You can also change these in game: Mod Menu (Fabric) or the Mods list (NeoForge). "
                        + "Hold the key to keep the panel open. panelSeconds: how long it stays up after you let go (1 to 60). "
                        + "glowSeconds: how long marked mobs keep glowing after you let go (1 to 60). "
                        + "closeWhenLookingAway: close the panel once you look away or walk off (the glow stays). "
                        + "showDetails: show every line at once instead of only the problems. "
                        + "position: top, top_left or top_right. scalePercent: 50 to 200. "
                        + "backgroundPercent: 0 (see-through) to 100 (solid). showIcon: picture of the thing in the title row. "
                        + "sharedKeyNoticeShown: whether you've been told that Xaero's Minimap uses the same key.");
            }
        } catch (IOException e) {
            AskWhy.LOG.warn("Could not write {}", file, e);
        }
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    private static int parseInt(String s, int def) {
        try {
            return s == null ? def : Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static boolean parseBool(String s, boolean def) {
        if (s == null) return def;
        String v = s.trim();
        if (v.equalsIgnoreCase("true")) return true;
        if (v.equalsIgnoreCase("false")) return false;
        return def;
    }
}
