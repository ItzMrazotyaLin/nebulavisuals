package org.itzmr.nebulavisuals.mixin.client;

import me.itzmr.nebulavisuals.config.LocalizationManager;
import me.itzmr.nebulavisuals.config.ThemeManager;
import me.itzmr.nebulavisuals.render.engine2d.AnimatedScreenAccess;
import me.itzmr.nebulavisuals.render.engine2d.screen.NebulaTitleScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Overlay;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import org.itzmr.nebulavisuals.client.NebulavisualsClient;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Управляет плавной анимацией закрытия экранов ({@link Screen}) с защитой от блокировки при открытии
 * другого экрана, а также заменяет ванильный {@link TitleScreen} на {@link NebulaTitleScreen}.
 */
@Mixin(MinecraftClient.class)
public class MinecraftClientMixin {
    @Shadow @Nullable public Screen currentScreen;
    @Shadow @Nullable public ClientWorld world;
    @Shadow @Nullable public ClientPlayerEntity player;
    @Shadow private boolean disconnecting;

    @Inject(method = "setScreen", at = @At("HEAD"), cancellable = true)
    private void nebulavisuals$handleAnimatedScreenClose(@Nullable Screen screen, CallbackInfo ci) {
        if (!(this.currentScreen instanceof AnimatedScreenAccess access)) {
            return;
        }

        // Если закрывается экран, но тут же открывается другой (ESC/ClickGUI/Настройки и т.д.),
        // мгновенно прерываем анимацию закрытия без блокировки нового экрана.
        if (screen != null) {
            if (access.nebulavisuals$isClosing()) {
                access.nebulavisuals$abortClosing();
            }
            return;
        }

        if (!this.disconnecting
                && this.world != null
                && (this.player == null || !this.player.isDead())
                && access.nebulavisuals$canAnimateClose()
                && !access.nebulavisuals$isForceClosing()) {
            if (!access.nebulavisuals$isClosing()) {
                access.nebulavisuals$startClosing();
            }
            ci.cancel();
        }
    }

    @Inject(method = "setOverlay", at = @At("HEAD"))
    private void nebulavisuals$invalidateBlurWhenOverlayCleared(@Nullable Overlay overlay, CallbackInfo ci) {
        if (overlay == null) {
            ThemeManager.invalidateBlur();
        }
    }

    @Inject(method = "disconnect(Lnet/minecraft/client/gui/screen/Screen;ZZ)V", at = @At("HEAD"))
    private void nebulavisuals$cleanupBeforeDisconnect(Screen disconnectionScreen, boolean transferring, boolean stopSound, CallbackInfo ci) {
        NebulavisualsClient.onDisconnectOrWorldUnload();
    }

    @Inject(method = "disconnect(Lnet/minecraft/client/gui/screen/Screen;ZZ)V", at = @At("TAIL"))
    private void nebulavisuals$cleanupAfterDisconnect(Screen disconnectionScreen, boolean transferring, boolean stopSound, CallbackInfo ci) {
        NebulavisualsClient.onDisconnectOrWorldUnload();
    }

    @ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
    private @Nullable Screen nebulavisuals$replaceTitleScreen(@Nullable Screen screen) {
        if (LocalizationManager.isVanillaMenu()) {
            return screen;
        }
        if (screen instanceof TitleScreen) {
            return new NebulaTitleScreen();
        }
        if (screen == null && !this.disconnecting && this.world == null) {
            return new NebulaTitleScreen();
        }
        return screen;
    }
}
