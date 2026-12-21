package net.wbmjunior.askwhy.compat;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.Screen;
import org.jspecify.annotations.Nullable;

/** Client-only names that moved between 26.x versions. See {@link Mc}. */
public final class McClient {
    private McClient() {}

    /** The keyboard key with this GLFW key code. */
    public static InputConstants.Key keyboardKey(int keyCode) {
        return InputConstants.Type.KEYSYM.getOrCreate(keyCode);
    }

    /** Opens a screen, or closes the open one with null. */
    public static void setScreen(Minecraft mc, @Nullable Screen screen) {
        mc.setScreen(screen);
    }

    /** Saves a screenshot to the screenshots folder, as F2 does. */
    public static void screenshot(Minecraft mc) {
        Screenshot.grab(mc.gameDirectory, mc.getMainRenderTarget(), message -> {});
    }
}
