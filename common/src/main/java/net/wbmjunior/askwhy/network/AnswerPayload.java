package net.wbmjunior.askwhy.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.wbmjunior.askwhy.AskWhy;
import net.wbmjunior.askwhy.answer.Answer;
import net.wbmjunior.askwhy.answer.Line;

import java.util.ArrayList;
import java.util.List;

/** Server to client: the answer to show in the panel. */
public record AnswerPayload(Answer answer) implements CustomPacketPayload {
    public static final Type<AnswerPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(AskWhy.MOD_ID, "answer"));
    private static final int MAX = 64;

    public static final StreamCodec<RegistryFriendlyByteBuf, AnswerPayload> STREAM_CODEC =
            StreamCodec.ofMember(AnswerPayload::write, AnswerPayload::read);

    private void write(RegistryFriendlyByteBuf buf) {
        ComponentSerialization.STREAM_CODEC.encode(buf, answer.title());
        buf.writeVarInt(answer.lines().size());
        for (Line line : answer.lines()) {
            buf.writeByte(line.kind().ordinal());
            ComponentSerialization.STREAM_CODEC.encode(buf, line.text());
            buf.writeUtf(line.code());
        }
        buf.writeVarInt(answer.entities().size());
        for (int id : answer.entities()) buf.writeVarInt(id);
        buf.writeVarInt(answer.blocks().size());
        for (BlockPos pos : answer.blocks()) buf.writeBlockPos(pos);
        ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, answer.icon());
    }

    private static AnswerPayload read(RegistryFriendlyByteBuf buf) {
        Component title = ComponentSerialization.STREAM_CODEC.decode(buf);
        int n = count(buf);
        List<Line> lines = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            Line.Kind kind = Line.Kind.byId(buf.readByte());
            Component text = ComponentSerialization.STREAM_CODEC.decode(buf);
            lines.add(new Line(kind, text, buf.readUtf(128)));
        }
        n = count(buf);
        List<Integer> entities = new ArrayList<>(n);
        for (int i = 0; i < n; i++) entities.add(buf.readVarInt());
        n = count(buf);
        List<BlockPos> blocks = new ArrayList<>(n);
        for (int i = 0; i < n; i++) blocks.add(buf.readBlockPos());
        ItemStack icon = ItemStack.OPTIONAL_STREAM_CODEC.decode(buf);
        return new AnswerPayload(new Answer(title, lines, entities, blocks, icon));
    }

    private static int count(RegistryFriendlyByteBuf buf) {
        int n = buf.readVarInt();
        if (n < 0 || n > MAX) throw new IllegalArgumentException("Bad Ask Why list size: " + n);
        return n;
    }

    @Override
    public Type<AnswerPayload> type() {
        return TYPE;
    }
}
