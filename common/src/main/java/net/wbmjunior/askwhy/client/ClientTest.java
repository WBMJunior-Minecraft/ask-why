package net.wbmjunior.askwhy.client;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.wbmjunior.askwhy.AskWhy;
import net.wbmjunior.askwhy.answer.Answer;
import net.wbmjunior.askwhy.config.ClientConfig;
import net.wbmjunior.askwhy.compat.McClient;

/**
 * Used only by the build machine: when ASKWHY_CLIENTTEST is set and the client has joined a test
 * server, it presses the Ask Why key while looking down, waits for the answer, checks the panel draws
 * and the glow hook works, saves a screenshot, logs the result and closes the game.
 */
public final class ClientTest {
    private ClientTest() {}

    public static boolean enabled() {
        return System.getenv("ASKWHY_CLIENTTEST") != null;
    }

    /** How many players to wait for before starting, so that they ask at the same time. */
    private static final int PLAYERS = Integer.parseInt(System.getenv().getOrDefault("ASKWHY_CLIENTTEST_PLAYERS", "1"));

    private static int inWorld;
    private static boolean done;
    private static Answer before;

    public static void tick(Minecraft mc) {
        if (done || mc.player == null || mc.level == null) return;
        if (inWorld == 0 && mc.player.connection.getOnlinePlayers().size() < PLAYERS) return;
        inWorld++;
        // A second player stands well away on a redstone lamp, so an answer that reaches the wrong player shows.
        boolean second = !mc.player.getGameProfile().getName().equals("Tester");
        if (second && inWorld == 20) mc.player.connection.sendCommand("tp @s ~40 ~ ~");
        if (second && inWorld == 60) mc.player.connection.sendCommand("setblock ~ ~-1 ~ redstone_lamp");
        String setup = System.getenv("ASKWHY_CLIENTTEST_SETUP");
        if (inWorld == 60 && setup != null) {
            // Optional scene for screenshots, run as the (op) test player: commands split by ";".
            for (String command : setup.split(";")) mc.player.connection.sendCommand(command.strip());
        }
        // The "chat can't be verified" notice would cover the panel in the pictures.
        mc.getToasts().clear();
        // Look down a few ticks before asking, so the server already knows.
        if (inWorld == 92 && setup == null) mc.player.setXRot(90);
        if (inWorld == 96 && setup != null) {
            // What the player sees before asking (with Jade installed, its tooltip and Ask Why's short line).
            McClient.screenshot(mc);
        }
        if (inWorld == 100) {
            before = AskWhyClient.current();
            KeyMapping.click(McClient.keyboardKey(AskWhyClient.DEFAULT_KEY));
        } else if (inWorld == 160) {
            Answer got = AskWhyClient.current();
            String problem = null;
            if (got == null || got == before) problem = "no answer arrived";
            else if (got.title().getString().equals("Ask Why")) problem = "the answer is about nothing";
            else if (!AskWhyClient.rendered()) problem = "panel never drew";
            String under = mc.level.getBlockState(mc.player.getBlockPosBelowThatAffectsMyMovement()).getBlock().getName().getString();
            if (problem == null && PLAYERS > 1 && !got.title().getString().contains(under)) {
                problem = "standing on " + under + ", but the answer is about " + got.title().getString();
            }
            if (problem == null && !got.entities().isEmpty() && !mc.shouldEntityAppearGlowing(mc.level.getEntity(got.entities().get(0)))) {
                problem = "glow hook not applied";
            }
            if (problem == null) {
                AskWhy.LOG.info("ASKWHY CLIENTTEST PASSED: {}", net.wbmjunior.askwhy.AskWhy.toChat(got).getString().replace('\n', '|'));
            } else {
                AskWhy.LOG.error("ASKWHY CLIENTTEST FAILED: {}", problem);
            }
            McClient.screenshot(mc);
        } else if (inWorld == 165) {
            // A second press opens the rest of the reasons.
            KeyMapping.click(McClient.keyboardKey(AskWhyClient.DEFAULT_KEY));
        } else if (inWorld == 185) {
            McClient.screenshot(mc);
        } else if (inWorld == 190) {
            McClient.setScreen(mc, new SettingsScreen(null));
        } else if (inWorld == 215) {
            McClient.screenshot(mc);
        } else if (inWorld == 225) {
            McClient.setScreen(mc, null);
            mc.player.setXRot(setup == null ? 90 : 30);
        } else if (inWorld == 240) {
            // The second-press rule with "close when looking away" off: ask again about the same thing...
            ClientConfig.closeWhenLookingAway = false;
            KeyMapping.click(McClient.keyboardKey(AskWhyClient.DEFAULT_KEY));
        } else if (inWorld == 290) {
            before = AskWhyClient.current();
            // ...then look somewhere else while that panel is still up, and press again.
            mc.player.setYRot(mc.player.getYRot() + 120);
            mc.player.setXRot(-60);
        } else if (inWorld == 295) {
            KeyMapping.click(McClient.keyboardKey(AskWhyClient.DEFAULT_KEY));
        } else if (inWorld == 345) {
            Answer got = AskWhyClient.current();
            if (before == null) {
                AskWhy.LOG.error("ASKWHY CLIENTTEST FAILED: no answer before looking away");
            } else if (got == before) {
                AskWhy.LOG.error("ASKWHY CLIENTTEST FAILED: a press while looking elsewhere opened the old answer instead of asking again");
            } else {
                AskWhy.LOG.info("ASKWHY CLIENTTEST SECOND PRESS PASSED: asked again, got {}", got.title().getString());
            }
            ClientConfig.closeWhenLookingAway = true;
        } else if (inWorld == 350) {
            done = true;
            mc.stop();
        }
    }
}
