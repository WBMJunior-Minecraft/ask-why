package net.wbmjunior.askwhy.config;

import net.wbmjunior.askwhy.AskWhy;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** config/askwhy-client.properties: how the answer panel behaves. Read once at startup; missing keys are written back. */
public final class ClientConfig {
    /** Seconds the panel stays up when you keep looking at the same thing. */
    public static int panelSeconds = 6;
    /** Seconds marked mobs keep glowing after you let go of the key. */
    public static int glowSeconds = 5;
    /** Close the panel early once you look away or walk off. */
    public static boolean closeWhenLookingAway = true;
    /** Show every line straight away, not only the problems. */
    public static boolean showDetails = false;

    private ClientConfig() {}

    public static void load(Path configDir) {
        Path file = configDir.resolve("askwhy-client.properties");
        Properties props = new Properties();
        if (Files.exists(file)) {
            try (Reader reader = Files.newBufferedReader(file)) {
                props.load(reader);
            } catch (IOException e) {
                AskWhy.LOG.warn("Could not read {}, using defaults", file, e);
            }
        }
        panelSeconds = Math.max(1, Math.min(60, parseInt(props.getProperty("panelSeconds"), 6)));
        // 0.1.2 wrote glowSeconds=15; WBMJunior found that too long, so that old default moves to 5.
        boolean oldFile = props.getProperty("configVersion") == null;
        int glow = parseInt(props.getProperty("glowSeconds"), 5);
        if (oldFile && glow == 15) glow = 5;
        glowSeconds = Math.max(1, Math.min(120, glow));
        closeWhenLookingAway = parseBool(props.getProperty("closeWhenLookingAway"), true);
        showDetails = parseBool(props.getProperty("showDetails"), false);

        Properties out = new Properties();
        out.setProperty("configVersion", "2");
        out.setProperty("panelSeconds", Integer.toString(panelSeconds));
        out.setProperty("glowSeconds", Integer.toString(glowSeconds));
        out.setProperty("closeWhenLookingAway", Boolean.toString(closeWhenLookingAway));
        out.setProperty("showDetails", Boolean.toString(showDetails));
        try {
            Files.createDirectories(configDir);
            try (Writer writer = Files.newBufferedWriter(file)) {
                out.store(writer, "Ask Why panel. Hold the key to keep it open. panelSeconds: how long it stays up after you let go (1 to 60). "
                        + "glowSeconds: how long marked mobs keep glowing after you let go (1 to 120). "
                        + "closeWhenLookingAway: close the panel once you look away or walk off (the glow stays). "
                        + "showDetails: show every line at once instead of only the problems (press the key again to see the rest).");
            }
        } catch (IOException e) {
            AskWhy.LOG.warn("Could not write {}", file, e);
        }
    }

    private static int parseInt(String s, int def) {
        try {
            return s == null ? def : Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static boolean parseBool(String s, boolean def) {
        return s == null ? def : Boolean.parseBoolean(s.trim());
    }
}
