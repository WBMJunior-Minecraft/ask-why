package net.wbmjunior.askwhy.compat.jade;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.wbmjunior.askwhy.AskWhy;
import net.wbmjunior.askwhy.answer.Summary;
import net.wbmjunior.askwhy.check.Target;
import org.jspecify.annotations.Nullable;
import snownee.jade.api.Accessor;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.EntityAccessor;
import snownee.jade.api.StreamServerDataProvider;

import java.util.Map;
import java.util.Objects;
import java.util.WeakHashMap;

/** Server side: runs Ask Why's quick checks on what Jade is showing and sends back the worst problem. */
abstract class SummaryData<T extends Accessor<?>> implements StreamServerDataProvider<T, Summary> {
    static final SummaryData<BlockAccessor> BLOCK = new SummaryData<>() {
        @Override
        Target target(BlockAccessor accessor) {
            return Target.block(accessor.getPosition(), accessor.getSide());
        }
    };
    static final SummaryData<EntityAccessor> ENTITY = new SummaryData<>() {
        @Override
        Target target(EntityAccessor accessor) {
            return Target.of(accessor.getEntity());
        }
    };

    /** Jade asks several times a second; the same target within this many ticks reuses the last result. */
    private static final int REUSE_TICKS = 10;
    private static final Map<Player, Cached> CACHE = new WeakHashMap<>();

    private record Cached(Target target, int tick, @Nullable Summary summary) {}

    abstract Target target(T accessor);

    @Override
    public @Nullable Summary streamData(T accessor) {
        if (!(accessor.getPlayer() instanceof ServerPlayer player)) return null;
        Target target = target(accessor);
        int now = player.serverLevel().getServer().getTickCount();
        synchronized (CACHE) {
            Cached last = CACHE.get(player);
            if (last != null && Objects.equals(last.target(), target) && now - last.tick() >= 0 && now - last.tick() < REUSE_TICKS) {
                return last.summary();
            }
        }
        Summary summary = Summary.of(AskWhy.explainQuietly(player, target));
        synchronized (CACHE) {
            CACHE.put(player, new Cached(target, now, summary));
        }
        return summary;
    }

    @Override
    public StreamCodec<RegistryFriendlyByteBuf, Summary> streamCodec() {
        return Summary.STREAM_CODEC;
    }

    @Override
    public ResourceLocation getUid() {
        return AskWhyJadePlugin.UID;
    }
}
