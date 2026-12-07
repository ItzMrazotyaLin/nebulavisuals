package org.itzmr.nebulavisuals.mixin.client;

import me.itzmr.nebulavisuals.config.LocalizationManager;
import me.itzmr.nebulavisuals.config.ThemeManager;
import me.itzmr.nebulavisuals.render.engine2d.screen.NebulaTitleScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import org.itzmr.nebulavisuals.client.NebulavisualsClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Добавляет на стандартный {@link TitleScreen} (при активном режиме ванильного меню)
 * кнопку возврата в главное меню {@link NebulaTitleScreen}.
 */
@Mixin(TitleScreen.class)
public abstract class TitleScreenMixin extends Screen {
    protected TitleScreenMixin(Text title) {
        super(title);
    }

    @Inject(method = "init", at = @At("HEAD"))
    private void nebulavisuals$clearBlurAndHudOnTitleInit(CallbackInfo ci) {
        ThemeManager.invalidateBlur();
        if (this.client == null || this.client.player == null || this.client.world == null) {
            NebulavisualsClient.onDisconnectOrWorldUnload();
        }
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void nebulavisuals$addReturnToNebulaButton(CallbackInfo ci) {
        if (!LocalizationManager.isVanillaMenu()) {
            return;
        }
        String label = LocalizationManager.tr("title.nebula_menu");
        int btnWidth = Math.max(126, this.textRenderer.getWidth(label) + 18);
        this.addDrawableChild(
                ButtonWidget.builder(Text.literal(label), button -> {
                            LocalizationManager.setVanillaMenu(false);
                            if (this.client != null) {
                                this.client.setScreen(new NebulaTitleScreen());
                            }
                        })
                        .dimensions(12, 12, btnWidth, 20)
                        .build()
        );
    }
}
