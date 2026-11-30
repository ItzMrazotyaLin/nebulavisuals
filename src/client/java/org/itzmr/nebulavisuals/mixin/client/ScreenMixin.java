package org.itzmr.nebulavisuals.mixin.client;

import me.itzmr.nebulavisuals.config.ThemeManager;
import me.itzmr.nebulavisuals.module.ModuleManager;
import me.itzmr.nebulavisuals.module.visuals.AnimationsModule;
import me.itzmr.nebulavisuals.render.engine2d.AnimatedScreenAccess;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.util.math.MathHelper;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

/**
 * Реализует плавное открытие и закрытие для контейнеров/инвентаря ({@link HandledScreen}),
 * {@link ChatScreen} и меню паузы ({@link GameMenuScreen}).
 */
@Mixin(Screen.class)
public abstract class ScreenMixin implements AnimatedScreenAccess {
    @Unique private static final float GUI_BASE_SPEED = 4.8f;
    @Unique private static final float CLOSE_DURATION_SEC = 0.14f;
    @Unique private static final float MIN_OPEN_SCALE = 0.94f;
    @Unique private static final float MIN_CLOSE_SCALE = 0.90f;
    @Unique private static final float CHAT_OPEN_SLIDE_PX = 18.0f;
    @Unique private static final float CHAT_CLOSE_SLIDE_PX = 28.0f;

    @Shadow public int width;
    @Shadow public int height;
    @Shadow @Nullable protected MinecraftClient client;

    @Shadow protected abstract void setWidgetAlpha(float alpha);

    @Unique private float nebulavisuals$animProgress = 0.0f;
    @Unique private long nebulavisuals$lastFrameNs = 0L;
    @Unique private boolean nebulavisuals$closing = false;
    @Unique private boolean nebulavisuals$forceClosing = false;
    @Unique private boolean nebulavisuals$appliedTransform = false;
    @Unique private boolean nebulavisuals$modifiedWidgetAlpha = false;

    @Unique
    private boolean nebulavisuals$isContainerScreen() {
        return (Object) this instanceof HandledScreen<?>;
    }

    @Unique
    private boolean nebulavisuals$isChatScreen() {
        return (Object) this instanceof ChatScreen;
    }

    @Unique
    private boolean nebulavisuals$isPauseScreen() {
        return (Object) this instanceof GameMenuScreen g && g.shouldShowMenu();
    }

    @Unique
    private boolean nebulavisuals$isAnimatedScreen() {
        return this.nebulavisuals$isContainerScreen()
                || this.nebulavisuals$isChatScreen()
                || this.nebulavisuals$isPauseScreen();
    }

    @Override
    public boolean nebulavisuals$isScaleActive() {
        return AnimationsModule.isGuiAnimationsActive()
                && this.nebulavisuals$isContainerScreen()
                && (this.nebulavisuals$animProgress < 1.0f || this.nebulavisuals$closing);
    }

    @Override
    public float nebulavisuals$getScale() {
        float eased = this.nebulavisuals$getEasedAlpha();
        float minScale = this.nebulavisuals$closing ? MIN_CLOSE_SCALE : MIN_OPEN_SCALE;
        return MathHelper.lerp(eased, minScale, 1.0f);
    }

    @Override
    public float nebulavisuals$getEasedAlpha() {
        if (this.nebulavisuals$closing) {
            return MathHelper.clamp(1.0f - AnimationsModule.easeOutCubic(1.0f - this.nebulavisuals$animProgress), 0.0f, 1.0f);
        }
        return AnimationsModule.easeOutCubic(this.nebulavisuals$animProgress);
    }

    @Override
    public boolean nebulavisuals$isClosing() {
        return this.nebulavisuals$closing;
    }

    @Override
    public boolean nebulavisuals$isForceClosing() {
        return this.nebulavisuals$forceClosing;
    }

    @Override
    public boolean nebulavisuals$canAnimateClose() {
        return AnimationsModule.isGuiAnimationsActive()
                && !this.nebulavisuals$forceClosing
                && this.nebulavisuals$isAnimatedScreen();
    }

    @Override
    public void nebulavisuals$startClosing() {
        if (this.nebulavisuals$closing || this.nebulavisuals$forceClosing) {
            return;
        }
        this.nebulavisuals$closing = true;
        this.nebulavisuals$lastFrameNs = System.nanoTime();
        if (this.nebulavisuals$animProgress <= 0.0f) {
            this.nebulavisuals$animProgress = 0.05f;
        }
    }

    @Override
    public void nebulavisuals$abortClosing() {
        this.nebulavisuals$closing = false;
        this.nebulavisuals$forceClosing = true;
        this.nebulavisuals$lastFrameNs = 0L;
        if (this.nebulavisuals$modifiedWidgetAlpha) {
            this.setWidgetAlpha(1.0f);
            this.nebulavisuals$modifiedWidgetAlpha = false;
        }
    }

    @Inject(method = "init(II)V", at = @At("HEAD"))
    private void nebulavisuals$invalidateBlurOnScreenInit(int width, int height, CallbackInfo ci) {
        ThemeManager.invalidateBlur();
    }

    @Inject(method = "onDisplayed", at = @At("HEAD"))
    private void nebulavisuals$resetOpenAnimation(CallbackInfo ci) {
        this.nebulavisuals$animProgress = 0.0f;
        this.nebulavisuals$lastFrameNs = 0L;
        this.nebulavisuals$closing = false;
        this.nebulavisuals$forceClosing = false;
        this.nebulavisuals$appliedTransform = false;
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void nebulavisuals$ignoreKeysWhileClosing(KeyInput keyInput, CallbackInfoReturnable<Boolean> cir) {
        if (this.nebulavisuals$closing) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "renderWithTooltip", at = @At("HEAD"), cancellable = true)
    private void nebulavisuals$updateOpenAnimation(DrawContext context, int mouseX, int mouseY, float deltaTicks, CallbackInfo ci) {
        if (!AnimationsModule.isGuiAnimationsActive() || !this.nebulavisuals$isAnimatedScreen()) {
            if (this.nebulavisuals$closing && !this.nebulavisuals$forceClosing) {
                this.nebulavisuals$closing = false;
                this.nebulavisuals$forceClosing = true;
                this.nebulavisuals$restoreWidgetAlpha();
                if (this.client != null) {
                    this.client.setScreen(null);
                    ci.cancel();
                    return;
                }
            }
            this.nebulavisuals$animProgress = 1.0f;
            this.nebulavisuals$lastFrameNs = 0L;
            this.nebulavisuals$restoreWidgetAlpha();
            return;
        }

        long now = System.nanoTime();
        float deltaTime = this.nebulavisuals$lastFrameNs == 0L
                ? 0.0f
                : MathHelper.clamp((now - this.nebulavisuals$lastFrameNs) / 1_000_000_000.0f, 0.0f, 0.05f);
        this.nebulavisuals$lastFrameNs = now;

        AnimationsModule animations = ModuleManager.getAnimationsModule();
        float speed = animations != null ? animations.getSpeedMultiplier() : 1.2f;

        if (this.nebulavisuals$closing) {
            float closeDuration = CLOSE_DURATION_SEC / MathHelper.clamp(speed / 1.2f, 0.7f, 1.8f);
            this.nebulavisuals$animProgress = Math.max(0.0f, this.nebulavisuals$animProgress - deltaTime / Math.max(0.05f, closeDuration));
            if (this.nebulavisuals$animProgress <= 0.001f) {
                this.nebulavisuals$animProgress = 0.0f;
                this.nebulavisuals$closing = false;
                this.nebulavisuals$forceClosing = true;
                this.nebulavisuals$restoreWidgetAlpha();
                if (this.client != null) {
                    this.client.setScreen(null);
                }
                ci.cancel();
                return;
            }
        } else {
            this.nebulavisuals$animProgress = Math.min(1.0f, this.nebulavisuals$animProgress + deltaTime * GUI_BASE_SPEED * speed);
        }

        if (!this.nebulavisuals$isPauseScreen()) {
            if (this.nebulavisuals$animProgress < 1.0f || this.nebulavisuals$closing) {
                float eased = this.nebulavisuals$getEasedAlpha();
                this.setWidgetAlpha(MathHelper.clamp(eased, 0.02f, 1.0f));
                this.nebulavisuals$modifiedWidgetAlpha = true;
            } else {
                this.nebulavisuals$restoreWidgetAlpha();
            }
        }
    }

    @Unique
    private void nebulavisuals$restoreWidgetAlpha() {
        if (this.nebulavisuals$modifiedWidgetAlpha) {
            this.setWidgetAlpha(1.0f);
            this.nebulavisuals$modifiedWidgetAlpha = false;
        }
    }

    @Inject(
            method = "renderWithTooltip",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/screen/Screen;render(Lnet/minecraft/client/gui/DrawContext;IIF)V"
            )
    )
    private void nebulavisuals$pushScreenTransform(DrawContext context, int mouseX, int mouseY, float deltaTicks, CallbackInfo ci) {
        this.nebulavisuals$appliedTransform = false;
        if (!AnimationsModule.isGuiAnimationsActive()
                || !this.nebulavisuals$isAnimatedScreen()
                || this.nebulavisuals$isPauseScreen()
                || (this.nebulavisuals$animProgress >= 1.0f && !this.nebulavisuals$closing)) {
            return;
        }

        float eased = this.nebulavisuals$getEasedAlpha();
        if (this.nebulavisuals$isChatScreen()) {
            float slideRange = this.nebulavisuals$closing ? CHAT_CLOSE_SLIDE_PX : CHAT_OPEN_SLIDE_PX;
            float offsetY = slideRange * (1.0f - eased);
            if (offsetY > 0.01f) {
                context.getMatrices().pushMatrix();
                context.getMatrices().translate(0.0f, offsetY);
                this.nebulavisuals$appliedTransform = true;
            }
            return;
        }

        float scale = this.nebulavisuals$getScale();
        float centerX = this.width / 2.0f;
        float centerY = this.height / 2.0f;
        context.getMatrices().pushMatrix();
        context.getMatrices().translate(centerX, centerY);
        context.getMatrices().scale(scale, scale);
        context.getMatrices().translate(-centerX, -centerY);
        this.nebulavisuals$appliedTransform = true;
    }

    @Inject(
            method = "renderWithTooltip",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/screen/Screen;render(Lnet/minecraft/client/gui/DrawContext;IIF)V",
                    shift = At.Shift.AFTER
            )
    )
    private void nebulavisuals$popScreenTransform(DrawContext context, int mouseX, int mouseY, float deltaTicks, CallbackInfo ci) {
        if (this.nebulavisuals$appliedTransform) {
            context.getMatrices().popMatrix();
            this.nebulavisuals$appliedTransform = false;
        }
    }

    @ModifyArgs(
            method = "renderInGameBackground",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/DrawContext;fillGradient(IIIIII)V"
            )
    )
    private void nebulavisuals$fadeInGameBackdrop(Args args) {
        if (!this.nebulavisuals$isScaleActive()) {
            return;
        }
        float alphaFactor = MathHelper.clamp(this.nebulavisuals$getEasedAlpha(), 0.0f, 1.0f);
        args.set(4, nebulavisuals$scaleColorAlpha((Integer) args.get(4), alphaFactor));
        args.set(5, nebulavisuals$scaleColorAlpha((Integer) args.get(5), alphaFactor));
    }

    @Unique
    private static int nebulavisuals$scaleColorAlpha(int argb, float factor) {
        int a = MathHelper.clamp(Math.round(((argb >>> 24) & 0xFF) * factor), 0, 255);
        return (a << 24) | (argb & 0x00FFFFFF);
    }
}
