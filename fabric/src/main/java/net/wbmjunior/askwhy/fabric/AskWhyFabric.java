package net.wbmjunior.askwhy.fabric;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.level.ServerPlayer;
import net.wbmjunior.askwhy.AskWhy;
import net.wbmjunior.askwhy.check.PlantCheck;
import net.wbmjunior.askwhy.network.AnswerPayload;
import net.wbmjunior.askwhy.network.AskPayload;
import net.wbmjunior.askwhy.network.Network;

/** Fabric entry point. It only forwards loader events to the shared code. */
public final class AskWhyFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        PayloadTypeRegistry.serverboundPlay().register(AskPayload.TYPE, AskPayload.STREAM_CODEC);
        PayloadTypeRegistry.clientboundPlay().register(AnswerPayload.TYPE, AnswerPayload.STREAM_CODEC);
        ServerPlayNetworking.registerGlobalReceiver(AskPayload.TYPE, (payload, context) -> AskWhy.ask(context.player(), false));
        PlantCheck.game = GameGrowthSpeed::of;
        Network.Holder.instance = new Network() {
            @Override
            public boolean canReceive(ServerPlayer player) {
                return ServerPlayNetworking.canSend(player, AnswerPayload.TYPE);
            }

            @Override
            public void send(ServerPlayer player, AnswerPayload payload) {
                ServerPlayNetworking.send(player, payload);
            }
        };

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> AskWhy.registerCommands(dispatcher));
        ServerLifecycleEvents.SERVER_STARTING.register(server -> AskWhy.onServerStarting(server, FabricLoader.getInstance().getConfigDir()));
        ServerLifecycleEvents.SERVER_STARTED.register(AskWhy::onServerStarted);
        ServerTickEvents.END_SERVER_TICK.register(AskWhy::onServerTick);
    }
}
