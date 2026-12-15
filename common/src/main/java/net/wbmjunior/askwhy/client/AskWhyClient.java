package net.wbmjunior.askwhy.client;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.wbmjunior.askwhy.AskWhy;
import net.wbmjunior.askwhy.answer.Answer;
import net.wbmjunior.askwhy.answer.Line;
import net.wbmjunior.askwhy.answer.T;
import net.wbmjunior.askwhy.config.ClientConfig;
import net.minecraft.world.phys.Vec3;
import net.wbmjunior.askwhy.network.AnswerPayload;
import net.wbmjunior.askwhy.network.ClientNetwork;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The client half: the key, the panel at the top of the screen, and the glow on entities the answer points at. */
public final class AskWhyClient {
    public static final Identifier HUD_ID = Identifier.fromNamespaceAndPath(AskWhy.MOD_ID, "panel");
    public static final Identifier CATEGORY_ID = Identifier.fromNamespaceAndPath(AskWhy.MOD_ID, "main");
    /** SDL scancode for Y, which vanilla leaves free. */
    public static final int DEFAULT_KEY = 28;
    /** Made by the loader once the key category is registered its way. */
    public static @Nullable KeyMapping ask;

    public static KeyMapping createKey(KeyMapping.Category category) {
        ask = new KeyMapping("key.askwhy.ask", DEFAULT_KEY, category);
        return ask;
    }

    private static final int MAX_WIDTH = 220;
    private static final int PAD = 4;
    /** Ticks the panel takes to fade out. */
    private static final int FADE = 8;
    /** Looking more than this far away (in degrees) from where you asked closes the panel. */
    private static final double LOOK_AWAY_DEGREES = 25;
    private static final double WALK_AWAY_BLOCKS = 3;

    private static @Nullable Answer answer;
    private static int ticksLeft;
    /** The glow runs on its own clock, so looking over at a glowing mob doesn't switch it off. */
    private static int glowTicksLeft;
    private static boolean expanded;
    /** Set when a press is used; while the key stays down, the keyboard's repeat presses are ignored. */
    private static boolean pressUsed;
    private static @Nullable Vec3 askedFrom;
    private static @Nullable Vec3 askedLook;
    private static final Set<Integer> GLOWING = new HashSet<>();

    private AskWhyClient() {}

    public static void onAnswer(AnswerPayload payload) {
        answer = payload.answer();
        ticksLeft = showTicks();
        glowTicksLeft = glowTicks();
        expanded = ClientConfig.showDetails;
        rememberWhereAsked(Minecraft.getInstance());
        GLOWING.clear();
        GLOWING.addAll(answer.entities());
    }

    public static void clear() {
        answer = null;
        ticksLeft = 0;
        glowTicksLeft = 0;
        expanded = false;
        askedFrom = null;
        askedLook = null;
        GLOWING.clear();
    }

    static int showTicks() {
        return ClientConfig.panelSeconds * 20;
    }

    static int glowTicks() {
        return ClientConfig.glowSeconds * 20;
    }

    /** True while the Ask Why key is held down. */
    static boolean holding() {
        return ask != null && ask.isDown();
    }

    private static void rememberWhereAsked(Minecraft mc) {
        if (mc.player == null) return;
        askedFrom = mc.player.position();
        askedLook = mc.player.getViewVector(1f);
    }

    /** True once the player looks or walks away from what they asked about. */
    static boolean lookedAway(Minecraft mc) {
        if (mc.player == null || askedFrom == null || askedLook == null) return false;
        Vec3 look = mc.player.getViewVector(1f);
        double cos = Math.max(-1, Math.min(1, look.dot(askedLook)));
        if (Math.toDegrees(Math.acos(cos)) > LOOK_AWAY_DEGREES) return true;
        return mc.player.position().distanceToSqr(askedFrom) > WALK_AWAY_BLOCKS * WALK_AWAY_BLOCKS;
    }

    /** Lines shown in the short panel: the problems, or the first good line when nothing is wrong. */
    static List<Line> shownLines(Answer shown, boolean all) {
        if (all) return shown.lines();
        List<Line> out = new ArrayList<>();
        for (Line line : shown.lines()) {
            if (line.kind() == Line.Kind.BLOCKER || line.kind() == Line.Kind.SLOWS) out.add(line);
        }
        if (!out.isEmpty()) return out;
        for (Line line : shown.lines()) {
            if (line.kind() == Line.Kind.FINE) return List.of(line);
        }
        return shown.lines().isEmpty() ? out : List.of(shown.lines().get(0));
    }

    static boolean expanded() {
        return expanded;
    }

    private static boolean rendered;

    public static @Nullable Answer current() {
        return answer;
    }

    /** For the client test: true once the panel has drawn at least once. */
    static boolean rendered() {
        return rendered;
    }

    public static boolean glows(int entityId) {
        return glowTicksLeft > 0 && GLOWING.contains(entityId);
    }

    public static void onClientTick(Minecraft mc) {
        if (answer != null && holding()) {
            // Held down: the panel and the glow stay until the key is let go, then the timer starts.
            ticksLeft = Math.max(ticksLeft, showTicks());
            glowTicksLeft = Math.max(glowTicksLeft, glowTicks());
            rememberWhereAsked(mc);
        } else if (ticksLeft > FADE && ClientConfig.closeWhenLookingAway && lookedAway(mc)) {
            ticksLeft = FADE;
        }
        if (glowTicksLeft > 0) glowTicksLeft--;
        if (ticksLeft > 0 && --ticksLeft == 0) {
            answer = null;
            expanded = false;
        }
        if (answer == null && glowTicksLeft == 0 && !GLOWING.isEmpty()) GLOWING.clear();
        if (ClientTest.enabled()) ClientTest.tick(mc);
        if (!holding()) pressUsed = false;
        while (ask != null && ask.consumeClick()) {
            if (mc.player == null) continue;
            // Holding the key makes the keyboard send repeat presses. Only a fresh press asks again,
            // so looking around while holding keeps the first answer up.
            if (pressUsed) continue;
            pressUsed = true;
            Answer shown = answer;
            if (shown != null && ticksLeft > FADE && !expanded && shownLines(shown, false).size() < shown.lines().size()) {
                // A second press on the same thing opens the details instead of asking again.
                expanded = true;
                ticksLeft = showTicks();
                rememberWhereAsked(mc);
                continue;
            }
            ClientNetwork net = ClientNetwork.Holder.instance;
            if (net != null && net.serverHasMod()) {
                net.ask();
            } else {
                answer = new Answer.Builder(T.t("title", "Ask Why"))
                        .info("no_server", T.t("no_server", "This server doesn't have Ask Why, so it can't answer"))
                        .build();
                ticksLeft = 60;
                expanded = true;
                rememberWhereAsked(mc);
                GLOWING.clear();
            }
        }
    }

    public static void render(GuiGraphicsExtractor g) {
        Answer shown = answer;
        Minecraft mc = Minecraft.getInstance();
        if (shown == null || ticksLeft <= 0) return;
        Font font = mc.font;
        int width = Math.min(MAX_WIDTH, g.guiWidth() - 20);
        List<FormattedCharSequence> rows = new ArrayList<>();
        List<Integer> colors = new ArrayList<>();
        int textWidth = font.width(shown.title());
        List<Line> lines = shownLines(shown, expanded);
        int hidden = shown.lines().size() - lines.size();
        for (Line line : lines) {
            Component text = Component.literal(AskWhy.symbol(line.kind()) + " ").withStyle(AskWhy.color(line.kind())).append(line.text());
            for (FormattedCharSequence row : font.split(text, width - PAD * 2)) {
                rows.add(row);
                colors.add(line.kind() == Line.Kind.INFO ? 0xFFAAAAAA : 0xFFFFFFFF);
                textWidth = Math.max(textWidth, font.width(row));
            }
        }
        if (hidden > 0) {
            String key = ask == null ? "Y" : ask.getTranslatedKeyMessage().getString();
            Component more = T.t("more", "Press %s again for %s more", key, hidden);
            for (FormattedCharSequence row : font.split(more, width - PAD * 2)) {
                rows.add(row);
                colors.add(0xFF888888);
                textWidth = Math.max(textWidth, font.width(row));
            }
        }
        int boxW = Math.min(width, textWidth + PAD * 2);
        int boxH = PAD * 2 + font.lineHeight + 2 + rows.size() * (font.lineHeight + 1);
        int x = (g.guiWidth() - boxW) / 2;
        int y = 4;
        int alpha = ticksLeft < FADE ? Math.max(8, ticksLeft * 255 / FADE) : 255;
        int bg = (Math.min(alpha, 0xD0) << 24) | 0x100010;
        int border = shown.blocked() ? 0xFF5555 : 0x55FF55;
        g.fill(x, y, x + boxW, y + boxH, bg);
        g.outline(x, y, boxW, boxH, (alpha << 24) | border);
        int ty = y + PAD;
        g.text(font, shown.title(), x + PAD, ty, (alpha << 24) | 0xFFFF55, true);
        ty += font.lineHeight + 2;
        for (int i = 0; i < rows.size(); i++) {
            g.text(font, rows.get(i), x + PAD, ty, (alpha << 24) | (colors.get(i) & 0xFFFFFF), true);
            ty += font.lineHeight + 1;
        }
        rendered = true;
    }
}
