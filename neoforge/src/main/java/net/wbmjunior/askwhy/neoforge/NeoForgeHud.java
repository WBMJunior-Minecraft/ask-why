package net.wbmjunior.askwhy.neoforge;

import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.wbmjunior.askwhy.client.AskWhyClient;

/** Adds the panel to the HUD. Layers also run while F1 hides the HUD, so it checks that itself. */
final class NeoForgeHud {
    private NeoForgeHud() {}

    static void register(IEventBus modBus) {
        modBus.addListener((RegisterGuiLayersEvent event) -> event.registerAboveAll(AskWhyClient.HUD_ID, (graphics, deltaTracker) -> {
            if (!Minecraft.getInstance().options.hideGui) AskWhyClient.render(graphics);
        }));
    }
}
