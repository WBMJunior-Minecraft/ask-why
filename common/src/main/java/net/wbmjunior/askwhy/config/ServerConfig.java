package net.wbmjunior.askwhy.config;

import net.wbmjunior.askwhy.AskWhy;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;

/** config/askwhy-server.properties. Read once when the server starts; missing keys are written back with defaults. */
public final class ServerConfig {
    public static final String[] SUBJECTS = {"bed", "plants", "farmland", "spawning", "animals", "villagers", "redstone"};

    public static double range = 24;
    public static boolean allowCommand = true;
    public static boolean showOtherPlayersNames = false;
    public static boolean showSlimeChunks = true;
    private static final Map<String, Boolean> ENABLED = new LinkedHashMap<>();

    private ServerConfig() {}

    public static boolean enabled(String subject) {
        return ENABLED.getOrDefault(subject, true);
    }

    public static void load(Path configDir) {
        Path file = configDir.resolve("askwhy-server.properties");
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
        range = clamp(parseDouble(props.getProperty("range"), 24), 4, 64);
        allowCommand = parseBool(props.getProperty("allowCommand"), true);
        showOtherPlayersNames = parseBool(props.getProperty("showOtherPlayersNames"), false);
        showSlimeChunks = parseBool(props.getProperty("showSlimeChunks"), true);
        ENABLED.clear();
        for (String subject : SUBJECTS) ENABLED.put(subject, parseBool(props.getProperty("enabled." + subject), true));

        Properties out = new Properties();
        out.setProperty("range", Double.toString(range));
        out.setProperty("allowCommand", Boolean.toString(allowCommand));
        out.setProperty("showOtherPlayersNames", Boolean.toString(showOtherPlayersNames));
        out.setProperty("showSlimeChunks", Boolean.toString(showSlimeChunks));
        ENABLED.forEach((k, v) -> out.setProperty("enabled." + k, Boolean.toString(v)));
        try {
            Files.createDirectories(configDir);
            try (Writer writer = Files.newBufferedWriter(file)) {
                out.store(writer, "Ask Why server settings. range: how far players can ask (4 to 64 blocks). "
                        + "showOtherPlayersNames: name other players as owners of tamed animals.");
            }
        } catch (IOException e) {
            AskWhy.LOG.warn("Could not write {}", file, e);
        }
    }

    private static double parseDouble(String s, double def) {
        try {
            double v = s == null ? def : Double.parseDouble(s.trim());
            return Double.isFinite(v) ? v : def;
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

    private static double clamp(double v, double min, double max) {
        return Math.max(min, Math.min(max, v));
    }
}
