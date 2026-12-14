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

    /** How long the panel stays up, in client ticks. */
    static final int SHOW_TICKS = 20 * 10;
    private static final int MAX_WIDTH = 300;
    private static final int PAD = 5;

    private static @Nullable Answer answer;
    private static int ticksLeft;
    private static final Set<Integer> GLOWING = new HashSet<>();

    private AskWhyClient() {}

    public static void onAnswer(AnswerPayload payload) {
        answer = payload.answer();
        ticksLeft = SHOW_TICKS;
        GLOWING.clear();
        GLOWING.addAll(answer.entities());
    }

    public static void clear() {
        answer = null;
        ticksLeft = 0;
        GLOWING.clear();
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
        return ticksLeft > 0 && GLOWING.contains(entityId);
    }

    public static void onClientTick(Minecraft mc) {
        if (ticksLeft > 0 && --ticksLeft == 0) clear();
        if (ClientTest.enabled()) ClientTest.tick(mc);
        while (ask != null && ask.consumeClick()) {
            if (mc.player == null) continue;
            ClientNetwork net = ClientNetwork.Holder.instance;
            if (net != null && net.serverHasMod()) {
                net.ask();
            } else {
                answer = new Answer.Builder(T.t("title", "Ask Why"))
                        .info("no_server", T.t("no_server", "This server doesn't have Ask Why, so it can't answer"))
                        .build();
                ticksLeft = 60;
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
        for (Line line : shown.lines()) {
            Component text = Component.literal(AskWhy.symbol(line.kind()) + " ").withStyle(AskWhy.color(line.kind())).append(line.text());
            for (FormattedCharSequence row : font.split(text, width - PAD * 2)) {
                rows.add(row);
                colors.add(line.kind() == Line.Kind.INFO ? 0xFFAAAAAA : 0xFFFFFFFF);
                textWidth = Math.max(textWidth, font.width(row));
            }
        }
        int boxW = Math.min(width, textWidth + PAD * 2);
        int boxH = PAD * 2 + font.lineHeight + 3 + rows.size() * (font.lineHeight + 1);
        int x = (g.guiWidth() - boxW) / 2;
        int y = 4;
        int alpha = ticksLeft < 20 ? ticksLeft * 255 / 20 : 255;
        int bg = (Math.min(alpha, 0xD0) << 24) | 0x100010;
        int border = shown.blocked() ? 0xFF5555 : 0x55FF55;
        g.fill(x, y, x + boxW, y + boxH, bg);
        g.outline(x, y, boxW, boxH, (alpha << 24) | border);
        int ty = y + PAD;
        g.text(font, shown.title(), x + PAD, ty, (alpha << 24) | 0xFFFF55, true);
        ty += font.lineHeight + 3;
        for (int i = 0; i < rows.size(); i++) {
            g.text(font, rows.get(i), x + PAD, ty, (alpha << 24) | (colors.get(i) & 0xFFFFFF), true);
            ty += font.lineHeight + 1;
        }
        rendered = true;
    }
}
