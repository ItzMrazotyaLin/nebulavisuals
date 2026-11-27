package org.itzmr.nebulavisuals.mixin.client;

import me.itzmr.nebulavisuals.render.engine2d.screen.NebulaPauseMenuRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.Element;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.AbstractTextWidget;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Переводит экран паузы ({@link GameMenuScreen}) в фирменный Flat Dark Glassmorphism дизайн Nebula Visuals,
 * сохраняя все стандартные кнопки и функционал модов.
 */
@Mixin(GameMenuScreen.class)
public class GameMenuScreenMixin {
    @Shadow @Final private boolean showMenu;
    @Shadow @Nullable private ButtonWidget exitButton;

    @Unique
    private final Map<ClickableWidget, Float> nebulavisuals$hoverStates = new IdentityHashMap<>();

    @Inject(method = "init", at = @At("HEAD"))
    private void nebulavisuals$clearHoverStates(CallbackInfo ci) {
        this.nebulavisuals$hoverStates.clear();
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void nebulavisuals$hideGameMenuHeaderText(CallbackInfo ci) {
        Screen self = (Screen) (Object) this;
        for (Element child : self.children()) {
            if (child instanceof AbstractTextWidget textWidget) {
                textWidget.visible = false;
            }
        }
    }

    @Inject(method = "renderBackground", at = @At("HEAD"), cancellable = true)
    private void nebulavisuals$cancelVanillaBackground(DrawContext context, int mouseX, int mouseY, float deltaTicks, CallbackInfo ci) {
        if (this.showMenu) {
            ci.cancel();
        }
    }

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void nebulavisuals$renderNebulaPauseMenu(DrawContext context, int mouseX, int mouseY, float deltaTicks, CallbackInfo ci) {
        if (!this.showMenu) {
            return;
        }
        ci.cancel();
        NebulaPauseMenuRenderer.render(
                (GameMenuScreen) (Object) this,
                this.exitButton,
                this.nebulavisuals$hoverStates,
                mouseX,
                mouseY
        );
    }
}
