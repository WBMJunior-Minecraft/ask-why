package net.wbmjunior.askwhy.fabric;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import net.wbmjunior.askwhy.client.SettingsScreen;

/** Gives Mod Menu a Settings button for Ask Why. Only loaded when Mod Menu is installed. */
public final class AskWhyModMenu implements ModMenuApi {
    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return SettingsScreen::new;
    }
}
