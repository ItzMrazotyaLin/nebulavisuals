package me.itzmr.nebulavisuals.render.engine2d.screen;

import me.itzmr.nebulavisuals.config.ClientSettings;
import me.itzmr.nebulavisuals.config.LocalizationManager;
import me.itzmr.nebulavisuals.render.engine2d.batch.RenderBatch2D;
import me.itzmr.nebulavisuals.render.engine2d.blur.KawaseBlur;
import me.itzmr.nebulavisuals.render.engine2d.font.FontRenderer;
import me.itzmr.nebulavisuals.render.engine2d.util.ColorUtil;
import me.itzmr.nebulavisuals.render.engine2d.util.IconAtlas;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.texture.GlTexture;
import org.jetbrains.annotations.Nullable;

/**
 * Общие компоненты Flat Dark Glassmorphism (стеклянная панель с {@link KawaseBlur}
 * и капсульные кнопки с иконками) для экранов Nebula Visuals.
 */
public final class NebulaUiHelper {
    public static final int MENU_ACCENT = LocalizationManager.DEFAULT_MENU_ACCENT;
    public static final int MENU_ACCENT_HOVER = 0xFF968DF9;

    private static final int BLUR_PASSES = 4;
    private static final float BLUR_OFFSET = 2.4f;

    private NebulaUiHelper() {}

    public static int getMenuAccent() {
        return LocalizationManager.getMenuAccentColor();
    }

    public static int getMenuAccentHover() {
        return ColorUtil.lerp(getMenuAccent(), 0xFFFFFFFF, 0.22f);
    }

    public static int prepareFramebufferBlur(@Nullable MinecraftClient client,
                                             @Nullable KawaseBlur blur,
                                             int fbWidth, int fbHeight,
                                             float progress) {
        float blurStrength = ClientSettings.getBlurStrength();
        float blurFade = blurStrength <= 0.01f ? 0.0f : Math.clamp(blurStrength / 0.25f, 0.0f, 1.0f);
        if (blur == null || progress <= 0.005f || blurFade <= 0.001f
                || client == null || client.getFramebuffer() == null
                || fbWidth <= 0 || fbHeight <= 0) {
            return 0;
        }
        if (client.getFramebuffer().getColorAttachment() instanceof GlTexture glTex && !glTex.isClosed()) {
            int fbTex = glTex.getGlId();
            if (fbTex > 0) {
                float offset = Math.clamp(BLUR_OFFSET * blurStrength, 0.35f, 4.5f);
                return blur.renderBlur(fbTex, fbWidth, fbHeight, BLUR_PASSES, offset);
            }
        }
        return 0;
    }

    public static void drawGlassPanel(RenderBatch2D batch, @Nullable KawaseBlur blur, int blurredTex,
                                      float x, float y, float w, float h, float radius,
                                      float cx, float cy, float scale, float alpha,
                                      float canvasW, float canvasH) {
        float sx = scaleCoord(x, cx, scale);
        float sy = scaleCoord(y, cy, scale);
        float sw = w * scale;
        float sh = h * scale;
        float sr = radius * scale;

        float uiOpacity = ClientSettings.getUiOpacity();
        float blurStrength = ClientSettings.getBlurStrength();
        float blurFade = blurStrength <= 0.01f ? 0.0f : Math.clamp(blurStrength / 0.25f, 0.0f, 1.0f);

        batch.drawShadow(sx, sy, sw, sh, sr, 26.0f * scale, ColorUtil.argb((int) (145 * alpha), 0, 0, 0));
        if (blur != null && blurredTex != 0 && blurFade > 0.001f) {
            blur.drawBlurredRect(
                    batch, blurredTex,
                    sx, sy, sw, sh, sr,
                    canvasW, canvasH,
                    ColorUtil.argb((int) (255.0f * alpha * blurFade), 255, 255, 255)
            );
        }

        int glassBg = ColorUtil.argb((int) (182.0f * uiOpacity * alpha), 15, 16, 26);
        int glassBorder = ColorUtil.argb((int) (34.0f * alpha), 255, 255, 255);
        batch.drawRoundedRectWithOutline(sx, sy, sw, sh, sr, glassBg, 1.0f * scale, glassBorder);
    }

    public static void drawCapsuleButton(RenderBatch2D batch,
                                         float x, float y, float w, float h,
                                         String label,
                                         @Nullable IconAtlas.Icon icon,
                                         boolean active, boolean accentPrimary, boolean danger,
                                         float hoverAnim,
                                         float cx, float cy, float scale, float alpha) {
        float sx = scaleCoord(x, cx, scale);
        float sy = scaleCoord(y, cy, scale);
        float sw = w * scale;
        float sh = h * scale;
        float radius = sh * 0.5f;

        int accent = getMenuAccent();
        int accentHover = getMenuAccentHover();
        int glowCol = danger ? 0xFFD95353 : accent;

        if (active && hoverAnim > 0.04f) {
            batch.drawShadow(
                    sx, sy, sw, sh, radius, 12.0f * scale,
                    ColorUtil.withAlpha(glowCol, (accentPrimary ? 0.26f : 0.18f) * hoverAnim * alpha)
            );
        }

        int fillColor;
        int borderColor;
        if (!active) {
            fillColor = ColorUtil.argb((int) (115 * alpha), 28, 27, 40);
            borderColor = ColorUtil.argb((int) (14 * alpha), 255, 255, 255);
        } else if (accentPrimary) {
            fillColor = ColorUtil.lerp(
                    ColorUtil.withAlpha(accent, 0.84f * alpha),
                    ColorUtil.withAlpha(accentHover, 0.96f * alpha),
                    hoverAnim
            );
            borderColor = ColorUtil.withAlpha(accentHover, (0.55f + 0.35f * hoverAnim) * alpha);
        } else if (danger) {
            fillColor = ColorUtil.lerp(
                    ColorUtil.argb((int) (212 * alpha), 44, 21, 31),
                    ColorUtil.argb((int) (238 * alpha), 66, 26, 40),
                    hoverAnim
            );
            borderColor = ColorUtil.lerp(
                    ColorUtil.argb((int) (80 * alpha), 217, 83, 83),
                    ColorUtil.withAlpha(0xFFEA6262, 0.85f * alpha),
                    hoverAnim
            );
        } else {
            fillColor = ColorUtil.lerp(
                    ColorUtil.argb((int) (205 * alpha), 35, 32, 48),
                    ColorUtil.argb((int) (235 * alpha), 49, 45, 68),
                    hoverAnim
            );
            borderColor = ColorUtil.lerp(
                    ColorUtil.argb((int) (26 * alpha), 255, 255, 255),
                    ColorUtil.withAlpha(accent, 0.78f * alpha),
                    hoverAnim
            );
        }

        batch.drawRoundedRectWithOutline(sx, sy, sw, sh, radius, fillColor, 1.0f * scale, borderColor);

        boolean drawIcon = icon != null && IconAtlas.hasGlyph(icon);
        float iconSize = 11.5f;
        float iconGap = 5.0f;
        float fontSize = 11.2f;
        float reservedIconW = drawIcon ? (iconSize + iconGap) : 0.0f;
        float maxW = Math.max(16.0f, w - 14.0f - reservedIconW);
        float textW = FontRenderer.getWidth(label, fontSize);
        if (textW > maxW && textW > 1.0f) {
            fontSize = Math.max(8.2f, fontSize * (maxW / textW));
            textW = FontRenderer.getWidth(label, fontSize);
        }

        float scaledFont = fontSize * scale;
        float textY = sy + Math.max(1.0f, (sh - FontRenderer.getHeight(scaledFont)) * 0.5f);
        int textColor;
        if (!active) {
            textColor = ColorUtil.argb((int) (115 * alpha), 156, 163, 175);
        } else if (danger) {
            textColor = ColorUtil.withAlpha(ColorUtil.lerp(0xFFD95353, 0xFFFF8888, hoverAnim), alpha);
        } else if (accentPrimary) {
            textColor = ColorUtil.argb((int) (255 * alpha), 255, 255, 255);
        } else {
            textColor = ColorUtil.withAlpha(ColorUtil.lerp(0xFFE5E7EB, 0xFFFFFFFF, hoverAnim), alpha);
        }

        if (drawIcon) {
            float pairW = iconSize + iconGap + textW;
            float startX = (w - pairW) * 0.5f;
            IconAtlas.drawIcon(batch, icon, sx + (startX + iconSize * 0.5f) * scale, sy + sh * 0.5f, iconSize * scale, textColor);
            FontRenderer.drawText(batch, label, sx + (startX + iconSize + iconGap) * scale, textY, scaledFont, textColor);
        } else {
            FontRenderer.drawCenteredText(batch, label, sx + sw * 0.5f, textY, scaledFont, textColor);
        }
    }

    public static void playClickSound(@Nullable MinecraftClient client) {
        if (client != null && client.getSoundManager() != null) {
            ClickableWidget.playClickSound(client.getSoundManager());
        }
    }

    public static boolean isInside(float px, float py, float x, float y, float w, float h) {
        return px >= x && px <= x + w && py >= y && py <= y + h;
    }

    public static float scaleCoord(float coord, float center, float scale) {
        return center + (coord - center) * scale;
    }
}
