package net.wbmjunior.askwhy.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.wbmjunior.askwhy.AskWhy;
import net.wbmjunior.askwhy.answer.Answer;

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

    private static int inWorld;
    private static boolean done;
    private static Answer before;

    public static void tick(Minecraft mc) {
        if (done || mc.player == null || mc.level == null) return;
        inWorld++;
        String setup = System.getenv("ASKWHY_CLIENTTEST_SETUP");
        if (inWorld == 60 && setup != null) {
            // Optional scene for screenshots, run as the (op) test player: commands split by ";".
            for (String command : setup.split(";")) mc.player.connection.sendCommand(command.strip());
        }
        if (inWorld == 96 && setup != null) {
            // What the player sees before asking (with Jade installed, its tooltip and Ask Why's short line).
            Screenshot.grab(mc, false);
        }
        if (inWorld == 100) {
            if (setup == null) mc.player.setXRot(90);
            before = AskWhyClient.current();
            KeyMapping.click(InputConstants.Type.KEYBOARD.getOrCreate(AskWhyClient.DEFAULT_KEY));
        } else if (inWorld == 160) {
            Answer got = AskWhyClient.current();
            String problem = null;
            if (got == null || got == before) problem = "no answer arrived";
            else if (!AskWhyClient.rendered()) problem = "panel never drew";
            if (problem == null && !got.entities().isEmpty() && !mc.shouldEntityAppearGlowing(mc.level.getEntity(got.entities().get(0)))) {
                problem = "glow hook not applied";
            }
            if (problem == null) {
                AskWhy.LOG.info("ASKWHY CLIENTTEST PASSED: {}", net.wbmjunior.askwhy.AskWhy.toChat(got).getString().replace('\n', '|'));
            } else {
                AskWhy.LOG.error("ASKWHY CLIENTTEST FAILED: {}", problem);
            }
            Screenshot.grab(mc, false);
        } else if (inWorld == 165) {
            // A second press opens the rest of the reasons.
            KeyMapping.click(InputConstants.Type.KEYBOARD.getOrCreate(AskWhyClient.DEFAULT_KEY));
        } else if (inWorld == 185) {
            Screenshot.grab(mc, false);
        } else if (inWorld == 190) {
            mc.gui.setScreen(new SettingsScreen(null));
        } else if (inWorld == 215) {
            Screenshot.grab(mc, false);
        } else if (inWorld == 230) {
            done = true;
            mc.stop();
        }
    }
}
