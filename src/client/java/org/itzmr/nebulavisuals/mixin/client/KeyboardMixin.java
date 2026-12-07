package org.itzmr.nebulavisuals.mixin.client;

import me.itzmr.nebulavisuals.config.BindManager;
import net.minecraft.client.Keyboard;
import net.minecraft.client.input.KeyInput;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Перехватывает нажатия клавиш клавиатуры для мгновенного срабатывания пользовательских биндов ({@link BindManager}).
 */
@Mixin(Keyboard.class)
public class KeyboardMixin {
    @Inject(method = "onKey", at = @At("HEAD"))
    private void nebulavisuals$handleCustomBindsOnKey(long window, int action, KeyInput input, CallbackInfo ci) {
        if (action == GLFW.GLFW_PRESS && input != null) {
            BindManager.onKeyPressed(input.key());
        }
    }
}
