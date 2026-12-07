package me.itzmr.nebulavisuals.render.engine2d.screen;

import me.itzmr.nebulavisuals.config.ClientSettings;
import me.itzmr.nebulavisuals.config.ThemeManager;
import me.itzmr.nebulavisuals.module.visuals.AnimationsModule;
import me.itzmr.nebulavisuals.render.engine2d.AnimatedScreenAccess;
import me.itzmr.nebulavisuals.render.engine2d.NebulaRenderEngine;
import me.itzmr.nebulavisuals.render.engine2d.animation.AnimationEngine;
import me.itzmr.nebulavisuals.render.engine2d.batch.RenderBatch2D;
import me.itzmr.nebulavisuals.render.engine2d.blur.KawaseBlur;
import me.itzmr.nebulavisuals.render.engine2d.font.FontRenderer;
import me.itzmr.nebulavisuals.render.engine2d.util.ColorUtil;
import me.itzmr.nebulavisuals.render.engine2d.util.IconAtlas;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Element;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.widget.AbstractTextWidget;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.texture.GlTexture;
import net.minecraft.util.math.MathHelper;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Минималистичный рендерер меню паузы ({@link GameMenuScreen}) в стиле Nebula Visuals:
 * плавное размытие фона игры ({@link KawaseBlur}) и фирменные капсульные кнопки на стандартных позициях сетки.
 */
public final class NebulaPauseMenuRenderer {
    private static final int BLUR_PASSES = 4;
    private static final float BLUR_OFFSET = 2.4f;

    private NebulaPauseMenuRenderer() {}

    public static void render(GameMenuScreen screen,
                              @Nullable ButtonWidget exitButton,
                              @Nullable ButtonWidget bindsButton,
                              Map<ClickableWidget, Float> hoverStates,
                              int mouseX,
                              int mouseY) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.getWindow() == null) {
            return;
        }
        if (!NebulaRenderEngine.isInitialized()) {
            NebulaRenderEngine.init();
        }

        float scale = 1.0f;
        float alpha = 1.0f;
        boolean closing = false;
        if (AnimationsModule.isGuiAnimationsActive() && (Object) screen instanceof AnimatedScreenAccess access) {
            scale = access.nebulavisuals$getScale();
            alpha = MathHelper.clamp(access.nebulavisuals$getEasedAlpha(), 0.0f, 1.0f);
            closing = access.nebulavisuals$isClosing();
        }
        if (alpha <= 0.005f) {
            return;
        }

        int fbW = client.getWindow().getFramebufferWidth();
        int fbH = client.getWindow().getFramebufferHeight();
        float uiScale = Math.max(1.0f, (float) client.getWindow().getScaleFactor());
        float screenW = Math.max(1.0f, screen.width);
        float screenH = Math.max(1.0f, screen.height);

        RenderBatch2D batch = NebulaRenderEngine.getBatch();
        KawaseBlur blur = NebulaRenderEngine.getBlur();
        float dt = AnimationEngine.updateDelta();

        float blurStrength = ClientSettings.getBlurStrength();
        float blurFade = blurStrength <= 0.01f ? 0.0f : MathHelper.clamp(blurStrength / 0.25f, 0.0f, 1.0f);
        int blurredTex = 0;
        if (blur != null && blurFade > 0.001f && fbW > 0 && fbH > 0 && client.getFramebuffer() != null
                && client.getFramebuffer().getColorAttachment() instanceof GlTexture glTexture
                && !glTexture.isClosed()) {
            int fbTex = glTexture.getGlId();
            if (fbTex > 0) {
                float offset = MathHelper.clamp(BLUR_OFFSET * blurStrength, 0.35f, 4.5f);
                blurredTex = blur.renderBlur(fbTex, fbW, fbH, BLUR_PASSES, offset);
            }
        }

        List<ClickableWidget> widgets = new ArrayList<>();
        for (Element child : screen.children()) {
            if (child instanceof ClickableWidget widget
                    && !(child instanceof AbstractTextWidget)
                    && widget.visible) {
                widgets.add(widget);
            }
        }

        float cx = screenW * 0.5f;
        float cy = screenH * 0.5f;
        int accent = ClientSettings.getAccentColor();

        batch.begin(screenW, screenH, uiScale);
        try {
            if (blurredTex != 0 && blurFade > 0.001f) {
                batch.drawTexturedRect(
                        blurredTex,
                        0.0f, 0.0f, screenW, screenH,
                        0.0f, 1.0f, 1.0f, 0.0f,
                        ColorUtil.argb((int) (185.0f * alpha * blurFade), 255, 255, 255)
                );
            }
            batch.drawRect(
                    0.0f, 0.0f, screenW, screenH,
                    ThemeManager.pauseOverlayBg(alpha)
            );

            for (ClickableWidget widget : widgets) {
                renderPillWidget(batch, widget, exitButton, bindsButton, hoverStates, mouseX, mouseY, cx, cy, scale, alpha, accent, closing, dt);
            }
        } finally {
            batch.end();
        }
    }

    private static void renderPillWidget(RenderBatch2D batch,
                                         ClickableWidget widget,
                                         @Nullable ButtonWidget exitButton,
                                         @Nullable ButtonWidget bindsButton,
                                         Map<ClickableWidget, Float> hoverStates,
                                         int mouseX,
                                         int mouseY,
                                         float cx,
                                         float cy,
                                         float scale,
                                         float alpha,
                                         int accent,
                                         boolean closing,
                                         float dt) {
        float x = widget.getX();
        float y = widget.getY();
        float w = widget.getWidth();
        float h = widget.getHeight();
        boolean active = widget.active;
        boolean hovered = active && !closing
                && mouseX >= x && mouseX <= x + w
                && mouseY >= y && mouseY <= y + h;

        float targetHover = hovered ? 1.0f : 0.0f;
        float hAnim = AnimationEngine.expLerp(hoverStates.getOrDefault(widget, 0.0f), targetHover, 16.0f, dt);
        hoverStates.put(widget, hAnim);

        boolean isExit = (widget == exitButton);
        boolean isBinds = (widget == bindsButton);
        float drawX = scaleCoord(x, cx, scale);
        float drawY = scaleYOrX(y, cy, scale);
        float drawW = w * scale;
        float drawH = h * scale;
        float radius = drawH * 0.5f;

        float hoverVal = active ? hAnim : 0.0f;
        int bgColor = isExit
                ? ThemeManager.exitCapsuleBg(hoverVal, 0.0f, alpha)
                : ThemeManager.capsuleBg(active, hoverVal, alpha);

        int glowAccent = isExit ? 0xFFD95353 : accent;
        if (hAnim > 0.04f && active) {
            batch.drawShadow(
                    drawX, drawY, drawW, drawH, radius, 12.0f * scale,
                    ColorUtil.withAlpha(glowAccent, 0.18f * hAnim * alpha)
            );
        }

        int borderColor = isExit
                ? ThemeManager.exitCapsuleBorder(hoverVal, 0.0f, alpha)
                : ThemeManager.capsuleBorder(active, hoverVal, accent, alpha);

        batch.drawRoundedRectWithOutline(
                drawX, drawY, drawW, drawH, radius,
                bgColor, 1.0f * scale, borderColor
        );

        String label = widget.getMessage() != null ? widget.getMessage().getString() : "";
        if (!label.isEmpty()) {
            float baseFontSize = h <= 18.0f ? 8.2f : (h <= 22.0f ? 8.8f : 9.6f);
            float maxTextW = Math.max(16.0f, w - (isBinds ? 28.0f : 12.0f));
            float measured = FontRenderer.getWidth(label, baseFontSize);
            if (measured > maxTextW && measured > 1.0f) {
                baseFontSize = Math.max(6.8f, baseFontSize * (maxTextW / measured));
                measured = FontRenderer.getWidth(label, baseFontSize);
            }
            float scaledFont = baseFontSize * scale;
            float textY = drawY + Math.max(1.0f, (drawH - FontRenderer.getHeight(scaledFont)) * 0.5f);
            int textColor = isExit
                    ? ThemeManager.exitCapsuleText(hoverVal, 0.0f, alpha)
                    : ThemeManager.capsuleText(active, hoverVal, alpha);
            if (isBinds) {
                float iconSize = 10.5f * scale;
                float gap = 5.0f * scale;
                float textW = measured * scale;
                float totalW = iconSize + gap + textW;
                float startX = drawX + (drawW - totalW) * 0.5f;
                IconAtlas.drawIcon(
                        batch,
                        IconAtlas.Icon.KEYBOARD,
                        startX + iconSize * 0.5f,
                        drawY + drawH * 0.5f,
                        iconSize,
                        ColorUtil.lerp(textColor, ThemeManager.accentForText(accent, alpha), 0.35f + 0.45f * hoverVal)
                );
                FontRenderer.drawText(
                        batch,
                        label,
                        startX + iconSize + gap,
                        textY,
                        scaledFont,
                        textColor
                );
            } else {
                FontRenderer.drawCenteredText(
                        batch,
                        label,
                        drawX + drawW * 0.5f,
                        textY,
                        scaledFont,
                        textColor
                );
            }
        }
    }

    private static float scaleYOrX(float coord, float center, float scale) {
        return center + (coord - center) * scale;
    }

    private static float scaleCoord(float coord, float center, float scale) {
        return center + (coord - center) * scale;
    }
}
