package net.wbmjunior.askwhy.network;

import net.minecraft.server.level.ServerPlayer;

/** Server side of the loader's networking, set by the Fabric or NeoForge entry point. */
public interface Network {
    boolean canReceive(ServerPlayer player);

    void send(ServerPlayer player, AnswerPayload payload);

    /** Self-test only: lets a stand-in player's connection take the messages other mods send when someone joins. */
    default void prepareTestConnection(net.minecraft.network.Connection connection) {}

    final class Holder {
        public static Network instance = new Network() {
            @Override
            public boolean canReceive(ServerPlayer player) {
                return false;
            }

            @Override
            public void send(ServerPlayer player, AnswerPayload payload) {}
        };

        private Holder() {}
    }
}
