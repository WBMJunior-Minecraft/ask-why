package net.wbmjunior.askwhy.compat.jade;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.wbmjunior.askwhy.AskWhy;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;

/**
 * Optional Jade hookup. Only Jade loads this class (Fabric: the "jade" entrypoint; NeoForge: the
 * annotation), so without Jade none of this runs and Ask Why never needs Jade. It calls Jade's
 * public plugin API and copies nothing from Jade.
 *
 * <p>With Jade on the server too, Jade's tooltip gets one short line when something is wrong,
 * for example "✖ Too dark  Y for why". The Ask Why key still opens the full panel.
 */
@WailaPlugin
public class AskWhyJadePlugin implements IWailaPlugin {
    public static final ResourceLocation UID = ResourceLocation.fromNamespaceAndPath(AskWhy.MOD_ID, "summary");

    @Override
    public void register(IWailaCommonRegistration registration) {
        registration.registerBlockDataProvider(SummaryData.BLOCK, Block.class);
        registration.registerEntityDataProvider(SummaryData.ENTITY, Entity.class);
    }

    @Override
    public void registerClient(IWailaClientRegistration registration) {
        registration.registerBlockComponent(SummaryLine.BLOCK, Block.class);
        registration.registerEntityComponent(SummaryLine.ENTITY, Entity.class);
        // Both sit at the top middle by default. While the Ask Why panel is open there, Jade's
        // tooltip waits, since the panel already shows the same thing in full.
        registration.addBeforeRenderCallback((box, animation, graphics, accessor) -> SummaryLine.panelInTheWay());
    }
}
