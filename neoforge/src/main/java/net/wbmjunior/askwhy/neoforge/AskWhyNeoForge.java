package net.wbmjunior.askwhy.neoforge;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.wbmjunior.askwhy.AskWhy;
import net.wbmjunior.askwhy.check.PlantCheck;
import net.wbmjunior.askwhy.client.AskWhyClient;
import net.wbmjunior.askwhy.network.AnswerPayload;
import net.wbmjunior.askwhy.network.AskPayload;
import net.wbmjunior.askwhy.network.Network;

/** NeoForge entry point. It only forwards loader events to the shared code. */
@Mod(AskWhy.MOD_ID)
public final class AskWhyNeoForge {
    public AskWhyNeoForge(IEventBus modBus) {
        // optional(): players without the mod can still join and use /askwhy.
        modBus.addListener((RegisterPayloadHandlersEvent event) -> event.registrar("1")
                .optional()
                .playToServer(AskPayload.TYPE, AskPayload.STREAM_CODEC, (payload, context) -> {
                    if (context.player() instanceof ServerPlayer player) AskWhy.ask(player, false);
                })
                .playToClient(AnswerPayload.TYPE, AnswerPayload.STREAM_CODEC, (payload, context) -> AskWhyClient.onAnswer(payload)));
        PlantCheck.game = GameGrowthSpeed::of;
        Network.Holder.instance = new Network() {
            @Override
            public boolean canReceive(ServerPlayer player) {
                return player.connection != null && player.connection.hasChannel(AnswerPayload.TYPE);
            }

            @Override
            public void send(ServerPlayer player, AnswerPayload payload) {
                PacketDistributor.sendToPlayer(player, payload);
            }

            @Override
            public void prepareTestConnection(net.minecraft.network.Connection connection) {
                net.neoforged.neoforge.network.registration.NetworkRegistry.configureMockConnection(connection);
            }
        };

        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> AskWhy.registerCommands(event.getDispatcher()));
        NeoForge.EVENT_BUS.addListener((ServerStartingEvent event) -> AskWhy.onServerStarting(event.getServer(), FMLPaths.CONFIGDIR.get()));
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> AskWhy.onServerStarted(event.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> AskWhy.onServerTick(event.getServer()));
    }
}
