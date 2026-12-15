package net.wbmjunior.askwhy.fabric;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.KeyMapping;
import net.wbmjunior.askwhy.client.AskWhyClient;
import net.wbmjunior.askwhy.network.AnswerPayload;
import net.wbmjunior.askwhy.network.AskPayload;
import net.wbmjunior.askwhy.network.ClientNetwork;

/** Fabric client entry point: the key, the panel and the answer receiver. */
public final class AskWhyFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        net.wbmjunior.askwhy.config.ClientConfig.load(net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir());
        KeyMappingHelper.registerKeyMapping(AskWhyClient.createKey(KeyMapping.Category.register(AskWhyClient.CATEGORY_ID)));
        ClientPlayNetworking.registerGlobalReceiver(AnswerPayload.TYPE, (payload, context) -> AskWhyClient.onAnswer(payload));
        ClientNetwork.Holder.instance = new ClientNetwork() {
            @Override
            public boolean serverHasMod() {
                return ClientPlayNetworking.canSend(AskPayload.TYPE);
            }

            @Override
            public void ask() {
                ClientPlayNetworking.send(AskPayload.INSTANCE);
            }
        };
        ClientTickEvents.END_CLIENT_TICK.register(AskWhyClient::onClientTick);
        HudElementRegistry.addLast(AskWhyClient.HUD_ID, AskWhyClient::render);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> AskWhyClient.clear());
    }
}
