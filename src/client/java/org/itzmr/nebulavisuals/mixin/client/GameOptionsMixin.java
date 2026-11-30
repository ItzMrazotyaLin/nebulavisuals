package org.itzmr.nebulavisuals.mixin.client;

import net.minecraft.client.option.GameOptions;
import net.minecraft.client.option.SimpleOption;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Расширяет максимальное значение ползунка FOV в настройках игры с 110 до 130.
 */
@Mixin(GameOptions.class)
public class GameOptionsMixin {
    @Redirect(
            method = "<init>",
            at = @At(
                    value = "NEW",
                    target = "(II)Lnet/minecraft/client/option/SimpleOption$ValidatingIntSliderCallbacks;"
            ),
            require = 0
    )
    private SimpleOption.ValidatingIntSliderCallbacks nebulavisuals$expandFovRange(int min, int max) {
        if (min == 30 && max == 110) {
            return new SimpleOption.ValidatingIntSliderCallbacks(30, 130);
        }
        return new SimpleOption.ValidatingIntSliderCallbacks(min, max);
    }
}
