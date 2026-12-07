package org.itzmr.nebulavisuals.mixin.client;

import me.itzmr.nebulavisuals.module.utilities.StreamerModeModule;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.text.OrderedText;
import net.minecraft.text.StringVisitable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Подменяет никнейм игрока в {@link TextRenderer} (чат, скорборд, Tab, неймтеги, оверлеи)
 * при активном модуле {@link StreamerModeModule} с сохранением цветов и стилей {@code OrderedText}.
 */
@Mixin(TextRenderer.class)
public class TextRendererMixin {

    @ModifyVariable(
            method = "prepare(Ljava/lang/String;FFIZI)Lnet/minecraft/client/font/TextRenderer$GlyphDrawable;",
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 0
    )
    private String nebulavisuals$spoofPrepareString(String text) {
        return StreamerModeModule.spoofString(text);
    }

    @ModifyVariable(
            method = "prepare(Lnet/minecraft/text/OrderedText;FFIZZI)Lnet/minecraft/client/font/TextRenderer$GlyphDrawable;",
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 0
    )
    private OrderedText nebulavisuals$spoofPrepareOrderedText(OrderedText text) {
        return StreamerModeModule.spoofOrderedText(text);
    }

    @ModifyVariable(
            method = "drawWithOutline",
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 0
    )
    private OrderedText nebulavisuals$spoofDrawWithOutline(OrderedText text) {
        return StreamerModeModule.spoofOrderedText(text);
    }

    @ModifyVariable(
            method = "getWidth(Ljava/lang/String;)I",
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 0
    )
    private String nebulavisuals$spoofGetWidthString(String text) {
        return StreamerModeModule.spoofString(text);
    }

    @ModifyVariable(
            method = "getWidth(Lnet/minecraft/text/StringVisitable;)I",
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 0
    )
    private StringVisitable nebulavisuals$spoofGetWidthVisitable(StringVisitable text) {
        return StreamerModeModule.spoofStringVisitable(text);
    }

    @ModifyVariable(
            method = "getWidth(Lnet/minecraft/text/OrderedText;)I",
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 0
    )
    private OrderedText nebulavisuals$spoofGetWidthOrderedText(OrderedText text) {
        return StreamerModeModule.spoofOrderedText(text);
    }

    @ModifyVariable(
            method = "wrapLines(Lnet/minecraft/text/StringVisitable;I)Ljava/util/List;",
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 0
    )
    private StringVisitable nebulavisuals$spoofWrapLines(StringVisitable text) {
        return StreamerModeModule.spoofStringVisitable(text);
    }

    @ModifyVariable(
            method = "trimToWidth(Ljava/lang/String;IZ)Ljava/lang/String;",
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 0
    )
    private String nebulavisuals$spoofTrimString(String text) {
        return StreamerModeModule.spoofString(text);
    }

    @ModifyVariable(
            method = "trimToWidth(Lnet/minecraft/text/StringVisitable;I)Lnet/minecraft/text/StringVisitable;",
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 0
    )
    private StringVisitable nebulavisuals$spoofTrimVisitable(StringVisitable text) {
        return StreamerModeModule.spoofStringVisitable(text);
    }
}
