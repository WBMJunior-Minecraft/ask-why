package net.wbmjunior.askwhy.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.wbmjunior.askwhy.AskWhy;

/** Client to server: "why isn't the thing I'm looking at working?" Carries nothing; the server finds the target itself. */
public record AskPayload() implements CustomPacketPayload {
    public static final AskPayload INSTANCE = new AskPayload();
    public static final Type<AskPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(AskWhy.MOD_ID, "ask"));
    public static final StreamCodec<RegistryFriendlyByteBuf, AskPayload> STREAM_CODEC = StreamCodec.unit(INSTANCE);

    @Override
    public Type<AskPayload> type() {
        return TYPE;
    }
}
