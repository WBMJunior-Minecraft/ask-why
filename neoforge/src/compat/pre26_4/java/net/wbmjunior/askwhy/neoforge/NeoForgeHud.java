package net.wbmjunior.askwhy.neoforge;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.wbmjunior.askwhy.client.AskWhyClient;

/** Adds the panel to the HUD. NeoForge renamed its GUI layer event in 26.4. */
final class NeoForgeHud {
    private NeoForgeHud() {}

    static void register(IEventBus modBus) {
        modBus.addListener((RegisterGuiLayersEvent event) -> event.registerAboveAll(AskWhyClient.HUD_ID, (graphics, deltaTracker) -> AskWhyClient.render(graphics)));
    }
}
