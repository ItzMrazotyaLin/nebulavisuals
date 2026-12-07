package org.itzmr.nebulavisuals.mixin.client;

import me.itzmr.nebulavisuals.module.utilities.StreamerModeModule;
import net.minecraft.client.util.ChatMessages;
import net.minecraft.text.StringVisitable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Подменяет никнейм до переноса строк входящего сообщения чата в {@link ChatMessages#breakRenderedChatMessageLines},
 * чтобы ширина переноса соответствовала длине {@code Spoof Name}.
 */
@Mixin(ChatMessages.class)
public class ChatMessagesMixin {
    @ModifyVariable(
            method = "breakRenderedChatMessageLines",
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 0
    )
    private static StringVisitable nebulavisuals$spoofChatWrapMessage(StringVisitable message) {
        return StreamerModeModule.spoofStringVisitable(message);
    }
}
