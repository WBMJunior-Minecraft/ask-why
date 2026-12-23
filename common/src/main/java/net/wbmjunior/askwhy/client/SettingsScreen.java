package net.wbmjunior.askwhy.client;

import com.mojang.serialization.Codec;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.wbmjunior.askwhy.compat.McClient;
import net.wbmjunior.askwhy.config.ClientConfig;

import java.util.Arrays;
import java.util.Locale;

/**
 * Ask Why's own settings screen, built from vanilla option buttons so it looks like the game's menus.
 * Opened from Mod Menu on Fabric and from the Mods list on NeoForge. Changes apply at once and are saved
 * to config/askwhy-client.properties when the screen closes.
 */
public final class SettingsScreen extends OptionsSubScreen {
    private static final String P = "askwhy.settings.";

    public SettingsScreen(Screen parent) {
        super(parent, Minecraft.getInstance().options, Component.translatable(P + "title"));
    }

    @Override
    protected void addOptions() {
        if (list == null) return;
        header("panel");
        list.addSmall(
                new OptionInstance<>(P + "position", tip("position"),
                        (caption, value) -> Component.translatable(P + "position." + value.name().toLowerCase(Locale.ROOT)),
                        new OptionInstance.Enum<>(Arrays.asList(ClientConfig.Position.values()),
                                Codec.STRING.xmap(ClientConfig.Position::valueOf, ClientConfig.Position::name)),
                        ClientConfig.position, value -> ClientConfig.position = value),
                new OptionInstance<>(P + "scale", tip("scale"),
                        (caption, value) -> Options.genericValueLabel(caption, Component.literal((value * 10) + "%")),
                        new OptionInstance.IntRange(5, 20), Math.round(ClientConfig.scalePercent / 10f),
                        value -> ClientConfig.scalePercent = value * 10),
                new OptionInstance<>(P + "background", tip("background"),
                        (caption, value) -> Options.genericValueLabel(caption, Component.literal((value * 5) + "%")),
                        new OptionInstance.IntRange(0, 20), Math.round(ClientConfig.backgroundPercent / 5f),
                        value -> ClientConfig.backgroundPercent = value * 5),
                OptionInstance.createBoolean(P + "icon", tip("icon"), ClientConfig.showIcon, value -> ClientConfig.showIcon = value),
                OptionInstance.createBoolean(P + "details", tip("details"), ClientConfig.showDetails, value -> ClientConfig.showDetails = value));
        header("timing");
        list.addSmall(
                new OptionInstance<>(P + "panel_seconds", tip("panel_seconds"),
                        (caption, value) -> Options.genericValueLabel(caption, Component.translatable(P + "seconds", value)),
                        new OptionInstance.IntRange(1, 30), Math.min(30, ClientConfig.panelSeconds),
                        value -> ClientConfig.panelSeconds = value),
                new OptionInstance<>(P + "glow_seconds", tip("glow_seconds"),
                        (caption, value) -> Options.genericValueLabel(caption, Component.translatable(P + "seconds", value)),
                        new OptionInstance.IntRange(1, 30), Math.min(30, ClientConfig.glowSeconds),
                        value -> ClientConfig.glowSeconds = value),
                OptionInstance.createBoolean(P + "look_away", tip("look_away"), ClientConfig.closeWhenLookingAway,
                        value -> ClientConfig.closeWhenLookingAway = value));
    }

    /** A heading across both columns; the game's own list has none on 1.21.1. */
    private void header(String key) {
        list.addSmall(new StringWidget(310, 20, Component.translatable(P + key), font), null);
    }

    @Override
    protected void addFooter() {
        LinearLayout row = layout.addToFooter(LinearLayout.horizontal().spacing(8));
        row.addChild(Button.builder(Component.translatable(P + "key"), button -> McClient.setScreen(minecraft, new KeyBindsScreen(this, options))).width(150).build());
        row.addChild(Button.builder(CommonComponents.GUI_DONE, button -> onClose()).width(150).build());
    }

    @Override
    public void removed() {
        super.removed();
        ClientConfig.save();
    }

    private static <T> OptionInstance.TooltipSupplier<T> tip(String key) {
        return OptionInstance.cachedConstantTooltip(Component.translatable(P + key + ".tip"));
    }
}
