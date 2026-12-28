package net.wbmjunior.askwhy.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.wbmjunior.askwhy.answer.T;
import net.wbmjunior.askwhy.config.ClientConfig;
import net.wbmjunior.askwhy.network.ClientNetwork;

/**
 * Xaero's Minimap opens its settings with Y too. NeoForge gives one press to both mods, so the settings cover the
 * panel; Fabric gives it to only one of them. Ask Why says so in chat, once, and leaves the keys to the player.
 */
public final class SharedKey {
    private SharedKey() {}

    static final String XAERO_SETTINGS = "gui.xaero_minimap_settings";
    /** Ticks in a world before the notice, so it isn't lost among the messages that come with joining. */
    static final int WAIT = 60;

    private static int ticksInWorld;
    private static int shown;

    static void tick(Minecraft mc) {
        if (mc.player == null) {
            ticksInWorld = 0;
            return;
        }
        if (++ticksInWorld != WAIT) return;
        // Where the server can't answer, the key does nothing worth sharing. The notice waits for a world where it does.
        ClientNetwork net = ClientNetwork.Holder.instance;
        if (net != null && net.serverHasMod()) tellOnce(mc, mc.options.keyMappings);
    }

    static void leftWorld() {
        ticksInWorld = 0;
    }

    /** Tells the player when one of these keys is Xaero's Minimap's and shares Ask Why's, unless they've been told before. */
    static void tellOnce(Minecraft mc, KeyMapping[] keys) {
        KeyMapping ask = AskWhyClient.ask;
        if (ClientConfig.sharedKeyNoticeShown || mc.player == null || ask == null || !sharedWithXaero(ask, keys)) return;
        ClientConfig.sharedKeyNoticeShown = true;
        ClientConfig.save();
        shown++;
        mc.player.sendSystemMessage(T.t("notice.shared_key",
                "Ask Why and Xaero's Minimap both use the %s key. To use both, change one of them in Options > Controls > Key Binds.",
                ask.getTranslatedKeyMessage()).withStyle(ChatFormatting.YELLOW));
    }

    static boolean sharedWithXaero(KeyMapping ask, KeyMapping[] keys) {
        if (ask.isUnbound()) return false;
        for (KeyMapping key : keys) {
            if (key != ask && key.getName().equals(XAERO_SETTINGS) && ask.same(key)) return true;
        }
        return false;
    }

    /** For the client test: how many times the notice was shown since the game started. */
    static int shown() {
        return shown;
    }
}
