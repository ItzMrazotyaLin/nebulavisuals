package org.itzmr.nebulavisuals.mixin.client;

import me.itzmr.nebulavisuals.config.ThemeManager;
import net.minecraft.client.gui.screen.DisconnectedScreen;
import org.itzmr.nebulavisuals.client.NebulavisualsClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Принудительно очищает KawaseBlur FBO и сбрасывает кэши HUD при инициализации {@link DisconnectedScreen},
 * исключая отпечаток HUD на фоне экрана кика/отключения.
 */
@Mixin(DisconnectedScreen.class)
public class DisconnectedScreenMixin {
    @Inject(method = "init", at = @At("HEAD"))
    private void nebulavisuals$clearBlurAndHudOnDisconnectScreenInit(CallbackInfo ci) {
        ThemeManager.invalidateBlur();
        NebulavisualsClient.onDisconnectOrWorldUnload();
    }
}
