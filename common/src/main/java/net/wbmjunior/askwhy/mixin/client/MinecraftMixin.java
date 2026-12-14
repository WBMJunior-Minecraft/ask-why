package net.wbmjunior.askwhy.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.wbmjunior.askwhy.client.AskWhyClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Makes the entities an answer points at glow, for this player only, while the panel is up. */
@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    @Inject(method = "shouldEntityAppearGlowing", at = @At("HEAD"), cancellable = true)
    private void askwhy$glow(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (AskWhyClient.glows(entity.getId())) cir.setReturnValue(true);
    }
}
