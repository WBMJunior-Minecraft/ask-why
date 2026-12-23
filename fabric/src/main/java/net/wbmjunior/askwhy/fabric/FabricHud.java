package net.wbmjunior.askwhy.fabric;

import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.Minecraft;
import net.wbmjunior.askwhy.client.AskWhyClient;

/** Adds the panel to the HUD. This event also runs while F1 hides the HUD, so it checks that itself. */
final class FabricHud {
    private FabricHud() {}

    static void register() {
        HudRenderCallback.EVENT.register((graphics, deltaTracker) -> {
            if (!Minecraft.getInstance().options.hideGui) AskWhyClient.render(graphics);
        });
    }
}
