package net.wbmjunior.askwhy.fabric;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.wbmjunior.askwhy.client.AskWhyClient;

/** Adds the panel to the HUD. Fabric API's HUD element took a second argument before 26.4. */
final class FabricHud {
    private FabricHud() {}

    static void register() {
        HudElementRegistry.addLast(AskWhyClient.HUD_ID, (graphics, deltaTracker) -> AskWhyClient.render(graphics));
    }
}
