package org.itzmr.nebulavisuals.mixin.client;

import me.itzmr.nebulavisuals.module.utilities.StreamerModeModule;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.TextFieldWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Временно отключает подмену ника {@link StreamerModeModule} при отрисовке полей ввода ({@link TextFieldWidget}),
 * чтобы ввод текста в чате и экранных формах отображался без искажения курсора.
 */
@Mixin(TextFieldWidget.class)
public class TextFieldWidgetMixin {
    @Inject(method = "renderWidget", at = @At("HEAD"))
    private void nebulavisuals$suppressStreamerSpoofStart(DrawContext context, int mouseX, int mouseY, float deltaTicks, CallbackInfo ci) {
        StreamerModeModule.beginSuppress();
    }

    @Inject(method = "renderWidget", at = @At("RETURN"))
    private void nebulavisuals$suppressStreamerSpoofEnd(DrawContext context, int mouseX, int mouseY, float deltaTicks, CallbackInfo ci) {
        StreamerModeModule.endSuppress();
    }
}
