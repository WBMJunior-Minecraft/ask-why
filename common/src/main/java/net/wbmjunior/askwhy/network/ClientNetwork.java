package net.wbmjunior.askwhy.network;

/** Client side of the loader's networking, set by the Fabric or NeoForge client entry point. */
public interface ClientNetwork {
    /** True if the server we're on has Ask Why. */
    boolean serverHasMod();

    void ask();

    final class Holder {
        public static ClientNetwork instance;

        private Holder() {}
    }
}
