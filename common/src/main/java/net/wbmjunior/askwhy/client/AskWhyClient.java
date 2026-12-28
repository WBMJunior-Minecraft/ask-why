package net.wbmjunior.askwhy.client;

import com.mojang.blaze3d.platform.InputConstants;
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
    /** Y, which vanilla leaves free. The game's own constant, because 26.1 and 26.2 use GLFW key codes and 26.3 on uses SDL scancodes. */
    public static final int DEFAULT_KEY = InputConstants.KEY_Y;
    /** Made by the loader once the key category is registered its way. */
    public static @Nullable KeyMapping ask;

    public static KeyMapping createKey(KeyMapping.Category category) {
        ask = new KeyMapping("key.askwhy.ask", DEFAULT_KEY, category);
        return ask;
    }

    private static final int MAX_WIDTH = 240;
    private static final int PAD = 5;
    /** Room for the mark in front of each reason. */
    private static final int MARK_WIDTH = 11;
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
        SharedKey.leftWorld();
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
        SharedKey.tick(mc);
        if (ClientTest.enabled()) ClientTest.tick(mc);
        if (!holding()) pressUsed = false;
        while (ask != null && ask.consumeClick()) {
            if (mc.player == null) continue;
            // Holding the key makes the keyboard send repeat presses. Only a fresh press asks again,
            // so looking around while holding keeps the first answer up.
            if (pressUsed) continue;
            pressUsed = true;
            Answer shown = answer;
            if (shown != null && net.wbmjunior.askwhy.answer.PressRule.opensDetails(ticksLeft > FADE, expanded,
                    shownLines(shown, false).size() < shown.lines().size(), lookedAway(mc))) {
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

    /** True while the panel is on screen (used by the optional Jade hookup to step out of its way). */
    public static boolean panelShowing() {
        return answer != null && ticksLeft > 0;
    }

    public static void render(GuiGraphicsExtractor g) {
        Answer shown = answer;
        if (shown == null || ticksLeft <= 0) return;
        int alpha = ticksLeft < FADE ? Math.max(8, ticksLeft * 255 / FADE) : 255;
        drawPanel(g, shown, shownLines(shown, expanded), alpha);
        rendered = true;
    }

    /** Colour of the panel's accent and status line. */
    static int statusColor(Answer shown) {
        if (shown.blocked()) return 0xFF5555;
        if (shown.slowed()) return 0xFFAA00;
        if (shown.fine()) return 0x55FF55;
        return 0xAAAAAA;
    }

    static @Nullable Component statusText(Answer shown) {
        if (shown.blocked()) return T.t("panel.status.blocked", "Not working");
        if (shown.slowed()) return T.t("panel.status.slowed", "Working, but slowed");
        if (shown.fine()) return T.t("panel.status.fine", "Working");
        return null;
    }

    private record Row(FormattedCharSequence text, @Nullable FormattedCharSequence mark, int color) {}

    /**
     * Draws the answer panel: a picture and name on top with a coloured status under the name,
     * a thin rule, the reasons with their marks in a column of their own, then the hint for more.
     */
    static void drawPanel(GuiGraphicsExtractor g, Answer shown, List<Line> lines, int alpha) {
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        float scale = Math.max(0.5f, Math.min(2f, ClientConfig.scalePercent / 100f));
        int screenW = Math.round(g.guiWidth() / scale);
        int maxW = Math.max(80, Math.min(MAX_WIDTH, screenW - 8));

        boolean icon = ClientConfig.showIcon && !shown.icon().isEmpty();
        int textX = icon ? PAD + 20 : PAD;
        Component status = statusText(shown);
        int accent = statusColor(shown);

        int hidden = shown.lines().size() - lines.size();
        int markW = MARK_WIDTH;
        int wrapW = maxW - PAD * 2 - markW;
        List<Row> rows = new ArrayList<>();
        int contentW = Math.max(font.width(shown.title()) + textX - PAD, status == null ? 0 : font.width(status) + textX - PAD);
        for (Line line : lines) {
            Component mark = Component.literal(AskWhy.symbol(line.kind())).withStyle(AskWhy.color(line.kind()));
            int color = line.kind() == Line.Kind.INFO ? 0xAAAAAA : 0xFFFFFF;
            boolean first = true;
            for (FormattedCharSequence part : font.split(line.text(), wrapW)) {
                rows.add(new Row(part, first ? mark.getVisualOrderText() : null, color));
                contentW = Math.max(contentW, markW + font.width(part));
                first = false;
            }
        }
        List<FormattedCharSequence> footer = new ArrayList<>();
        if (hidden > 0) {
            String key = ask == null ? "Y" : ask.getTranslatedKeyMessage().getString();
            for (FormattedCharSequence part : font.split(T.t("more", "Press %s again for %s more", key, hidden), maxW - PAD * 2)) {
                footer.add(part);
                contentW = Math.max(contentW, font.width(part));
            }
        }

        int lineH = font.lineHeight + 1;
        int headerH = icon ? 18 : (status == null ? font.lineHeight : font.lineHeight * 2 + 1);
        int w = Math.min(maxW, contentW + PAD * 2);
        int h = PAD + headerH + PAD;
        if (!rows.isEmpty()) h += 3 + rows.size() * lineH;
        if (!footer.isEmpty()) h += 2 + footer.size() * lineH;
        h += PAD - 1;

        int x = switch (ClientConfig.position) {
            case TOP_LEFT -> 4;
            case TOP_RIGHT -> screenW - w - 4;
            default -> (screenW - w) / 2;
        };
        int y = 4;

        g.pose().pushMatrix();
        g.pose().scale(scale, scale);

        // Background, rounded by leaving the corner pixels out.
        int bgAlpha = Math.round(ClientConfig.backgroundPercent * 2.55f * alpha / 255f);
        int bg = (bgAlpha << 24) | 0x0C0C14;
        g.fill(x + 1, y, x + w - 1, y + h, bg);
        g.fill(x, y + 1, x + 1, y + h - 1, bg);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, bg);
        // Border: a quiet frame with the status colour along the top.
        int frame = (Math.min(alpha, 0x60) << 24) | 0x8080A0;
        g.fill(x + 1, y + h - 1, x + w - 1, y + h, frame);
        g.fill(x, y + 2, x + 1, y + h - 1, frame);
        g.fill(x + w - 1, y + 2, x + w, y + h - 1, frame);
        int top = (alpha << 24) | accent;
        g.fill(x + 1, y, x + w - 1, y + 1, top);
        g.fill(x, y + 1, x + w, y + 2, (Math.min(alpha, 0x70) << 24) | accent);

        int cy = y + PAD + 1;
        if (icon && alpha >= 128) g.item(shown.icon(), x + PAD, cy);
        int titleY = icon ? (status == null ? cy + 4 : cy) : cy;
        g.text(font, shown.title(), x + textX, titleY, (alpha << 24) | 0xFFFFFF, true);
        if (status != null) {
            int statusY = icon ? cy + 9 : cy + font.lineHeight + 1;
            g.text(font, status, x + textX, statusY, (alpha << 24) | accent, true);
        }
        cy += headerH + PAD - 1;

        if (!rows.isEmpty()) {
            g.fill(x + PAD, cy, x + w - PAD, cy + 1, (Math.min(alpha, 0x40) << 24) | 0xFFFFFF);
            cy += 3;
            for (Row row : rows) {
                if (row.mark() != null) g.text(font, row.mark(), x + PAD, cy, alpha << 24 | 0xFFFFFF, true);
                g.text(font, row.text(), x + PAD + markW, cy, (alpha << 24) | row.color(), true);
                cy += lineH;
            }
        }
        if (!footer.isEmpty()) {
            cy += 2;
            for (FormattedCharSequence part : footer) {
                g.text(font, part, x + PAD, cy, (alpha << 24) | 0x808080, false);
                cy += lineH;
            }
        }
        g.pose().popMatrix();
    }
}
