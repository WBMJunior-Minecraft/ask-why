package net.wbmjunior.askwhy.compat.jade;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.wbmjunior.askwhy.AskWhy;
import net.wbmjunior.askwhy.answer.Summary;
import net.wbmjunior.askwhy.answer.T;
import net.wbmjunior.askwhy.client.AskWhyClient;
import net.wbmjunior.askwhy.config.ClientConfig;
import snownee.jade.api.Accessor;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.EntityAccessor;
import snownee.jade.api.IComponentProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.TooltipPosition;
import snownee.jade.api.config.IPluginConfig;

import java.util.Optional;

/** Client side: adds the one short Ask Why line to Jade's tooltip. Jade's own settings can turn it off. */
final class SummaryLine<A extends Accessor<?>> implements IComponentProvider<A> {
    static final SummaryLine<BlockAccessor> BLOCK = new SummaryLine<>(SummaryData.BLOCK);
    static final SummaryLine<EntityAccessor> ENTITY = new SummaryLine<>(SummaryData.ENTITY);

    /** Longest reason shown before it is cut with "…". */
    private static final int MAX_CHARS = 32;

    private final SummaryData<A> data;

    private SummaryLine(SummaryData<A> data) {
        this.data = data;
    }

    @Override
    public void appendTooltip(ITooltip tooltip, A accessor, IPluginConfig config) {
        Optional<Summary> found = data.decodeFromData(accessor);
        if (found.isEmpty()) return;
        tooltip.add(line(found.get()), AskWhyJadePlugin.UID);
    }

    /** True while the Ask Why panel is open in the top middle, where Jade's tooltip sits by default. */
    static boolean panelInTheWay() {
        return ClientConfig.position == ClientConfig.Position.TOP && AskWhyClient.panelShowing();
    }

    static Component line(Summary summary) {
        ChatFormatting color = AskWhy.color(summary.kind());
        MutableComponent out = Component.literal(AskWhy.symbol(summary.kind()) + " ").withStyle(color)
                .append(Component.translatableWithFallback("askwhy.short." + summary.code(),
                        Summary.shorten(summary.text().getString(), MAX_CHARS)).withStyle(color));
        if (summary.more() > 0) out.append(Component.literal(" +" + summary.more()).withStyle(ChatFormatting.GRAY));
        Component key = AskWhyClient.ask != null ? AskWhyClient.ask.getTranslatedKeyMessage() : Component.literal("Y");
        out.append(Component.literal("  ").append(T.t("jade.hint", "%s for why", key)).withStyle(ChatFormatting.GRAY));
        return out;
    }

    @Override
    public ResourceLocation getUid() {
        return AskWhyJadePlugin.UID;
    }

    @Override
    public int getDefaultPriority() {
        return TooltipPosition.BODY + 500;
    }
}
