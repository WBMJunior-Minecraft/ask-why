package net.wbmjunior.askwhy.neoforge;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterHudLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;
import net.wbmjunior.askwhy.AskWhy;
import net.wbmjunior.askwhy.client.AskWhyClient;
import net.wbmjunior.askwhy.client.SettingsScreen;
import net.wbmjunior.askwhy.network.AskPayload;
import net.wbmjunior.askwhy.network.ClientNetwork;

/** NeoForge client-only setup: the key, the panel and leaving a server. */
@Mod(value = AskWhy.MOD_ID, dist = Dist.CLIENT)
public final class AskWhyNeoForgeClient {
    public AskWhyNeoForgeClient(IEventBus modBus, ModContainer container) {
        // The Config button in the Mods list opens Ask Why's settings.
        container.registerExtensionPoint(IConfigScreenFactory.class, (mod, parent) -> new SettingsScreen(parent));
        net.wbmjunior.askwhy.config.ClientConfig.load(net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get());
        modBus.addListener((RegisterKeyMappingsEvent event) -> {
            KeyMapping.Category category = new KeyMapping.Category(AskWhyClient.CATEGORY_ID);
            event.registerCategory(category);
            event.register(AskWhyClient.createKey(category));
        });
        modBus.addListener((RegisterHudLayersEvent event) -> event.registerAboveAll(AskWhyClient.HUD_ID, AskWhyClient::render));
        ClientNetwork.Holder.instance = new ClientNetwork() {
            @Override
            public boolean serverHasMod() {
                var connection = Minecraft.getInstance().getConnection();
                return connection != null && connection.hasChannel(AskPayload.TYPE);
            }

            @Override
            public void ask() {
                ClientPacketDistributor.sendToServer(AskPayload.INSTANCE);
            }
        };
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> AskWhyClient.onClientTick(Minecraft.getInstance()));
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> AskWhyClient.clear());
    }
}
