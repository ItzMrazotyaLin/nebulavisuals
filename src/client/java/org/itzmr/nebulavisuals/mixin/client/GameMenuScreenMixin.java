package org.itzmr.nebulavisuals.mixin.client;

import me.itzmr.nebulavisuals.config.LocalizationManager;
import me.itzmr.nebulavisuals.render.engine2d.screen.BindsScreen;
import me.itzmr.nebulavisuals.render.engine2d.screen.NebulaPauseMenuRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.Element;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.AbstractTextWidget;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.text.Text;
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
 * Переводит экран паузы ({@link GameMenuScreen}) в фирменный Flat Dark/Light Glassmorphism дизайн Nebula Visuals,
 * сохраняя все стандартные кнопки и добавляя кнопку {@code Binds} в правом верхнем углу.
 */
@Mixin(GameMenuScreen.class)
public abstract class GameMenuScreenMixin extends Screen {
    protected GameMenuScreenMixin(Text title) {
        super(title);
    }

    @Shadow @Final private boolean showMenu;
    @Shadow @Nullable private ButtonWidget exitButton;

    @Unique
    @Nullable
    private ButtonWidget nebulavisuals$bindsButton;

    @Unique
    private final Map<ClickableWidget, Float> nebulavisuals$hoverStates = new IdentityHashMap<>();

    @Inject(method = "init", at = @At("HEAD"))
    private void nebulavisuals$clearHoverStates(CallbackInfo ci) {
        this.nebulavisuals$hoverStates.clear();
        this.nebulavisuals$bindsButton = null;
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void nebulavisuals$hideGameMenuHeaderText(CallbackInfo ci) {
        for (Element child : this.children()) {
            if (child instanceof AbstractTextWidget textWidget) {
                textWidget.visible = false;
            }
        }
        if (this.showMenu) {
            String label = LocalizationManager.tr("binds.button");
            int pad = 12;
            int btnH = 22;
            int textW = this.textRenderer != null ? this.textRenderer.getWidth(label) : 40;
            int btnW = Math.max(76, textW + 36);
            int btnX = Math.max(pad, this.width - pad - btnW);
            int btnY = pad;
            this.nebulavisuals$bindsButton = this.addDrawableChild(
                    ButtonWidget.builder(Text.literal(label), btn -> {
                                if (this.client != null) {
                                    this.client.setScreen(new BindsScreen(this));
                                }
                            })
                            .dimensions(btnX, btnY, btnW, btnH)
                            .build()
            );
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
                this.nebulavisuals$bindsButton,
                this.nebulavisuals$hoverStates,
                mouseX,
                mouseY
        );
    }
}
