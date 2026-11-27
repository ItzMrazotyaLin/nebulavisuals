package me.itzmr.nebulavisuals.render.hud;

import me.itzmr.nebulavisuals.config.ClientSettings;
import me.itzmr.nebulavisuals.module.ModuleManager;
import me.itzmr.nebulavisuals.module.hud.WatermarkModule;
import me.itzmr.nebulavisuals.render.engine2d.NebulaRenderEngine;
import me.itzmr.nebulavisuals.render.engine2d.animation.AnimationEngine;
import me.itzmr.nebulavisuals.render.engine2d.batch.RenderBatch2D;
import me.itzmr.nebulavisuals.render.engine2d.blur.KawaseBlur;
import me.itzmr.nebulavisuals.render.engine2d.font.FontRenderer;
import me.itzmr.nebulavisuals.render.engine2d.screen.ClickGuiScreen;
import me.itzmr.nebulavisuals.render.engine2d.screen.NebulaScreen;
import me.itzmr.nebulavisuals.render.engine2d.util.ColorUtil;
import me.itzmr.nebulavisuals.render.engine2d.util.Texture2D;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.hud.BossBarHud;
import net.minecraft.client.gui.hud.ClientBossBar;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.texture.GlTexture;
import org.itzmr.nebulavisuals.mixin.client.BossBarHudAccessor;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Рендерер HUD-модуля Watermark (RenderBatch2D + KawaseBlur) с 4 структурными стилями:
 * {@code Pill} (капсула), {@code Card} (двухстрочная карточка), {@code Island} (раздельные плашки)
 * и {@code Minimal} (чистый текст с тенью).
 */
public final class WatermarkRenderer {
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm");
    private static final float PILL_HEIGHT = 28.0f;
    private static final float CARD_HEIGHT = 44.0f;
    private static final float ISLAND_GAP = 4.0f;
    private static final float MARGIN_EDGE = 8.0f;
    private static final float PAD_X = 12.0f;
    private static final float ICON_PAD_LEFT = 6.0f;
    private static final float FONT_SIZE = 13.0f;
    private static final float CARD_TITLE_FONT = 13.4f;
    private static final float CARD_SUB_FONT = 10.6f;
    private static final float BRAND_ICON_SIZE = 24.0f;
    private static final float ICON_SEP_GAP = 6.0f;
    private static final float SEP_GAP = 8.0f;
    private static final float SEP_DOT_SIZE = 3.0f;

    private static final List<String> SEGMENTS = new ArrayList<>(6);

    private static long lastTimeNs = 0L;
    private static float smoothWidth = -1.0f;
    private static float lastTargetScaledW = -1.0f;
    private static float smoothX = -1.0f;
    private static float smoothY = -1.0f;
    private static float fadeAlpha = 1.0f;

    private WatermarkRenderer() {}

    public static void render(MinecraftClient client) {
        if (client == null || client.world == null || client.player == null || client.getWindow() == null) {
            return;
        }
        if (client.options.hudHidden) {
            return;
        }
        if (client.currentScreen != null
                && !(client.currentScreen instanceof ChatScreen)
                && !(client.currentScreen instanceof ClickGuiScreen)) {
            return;
        }

        WatermarkModule module = ModuleManager.getWatermarkModule();
        if (module == null) {
            return;
        }

        float dt = computeHudDelta();
        float targetFade = module.isEnabled() ? 1.0f : 0.0f;
        fadeAlpha = AnimationEngine.expLerp(fadeAlpha, targetFade, 16.0f, dt);
        if (!module.isEnabled() && fadeAlpha <= 0.01f) {
            return;
        }

        if (!NebulaRenderEngine.isInitialized()) {
            NebulaRenderEngine.init();
        }
        if (!FontRenderer.hasDefaultFont()) {
            return;
        }

        int fbW = Math.max(1, client.getWindow().getFramebufferWidth());
        int fbH = Math.max(1, client.getWindow().getFramebufferHeight());
        float uiScale = NebulaScreen.computeHudBaseScale(fbW, fbH);
        float canvasW = fbW / uiScale;
        float canvasH = fbH / uiScale;

        buildSegments(client, module);

        String wmStyle = module.style.getValue();
        boolean isCard = WatermarkModule.STYLE_CARD.equals(wmStyle);
        boolean isIsland = WatermarkModule.STYLE_ISLAND.equals(wmStyle);
        boolean isMinimal = WatermarkModule.STYLE_MINIMAL.equals(wmStyle);

        String brand = "NebulaVisuals";
        Texture2D logoTex = NebulaRenderEngine.getLogoTexture();
        boolean hasLogo = logoTex != null && logoTex.getTextureId() > 0;
        boolean useIconBrand = "Icon".equals(module.brandStyle.getValue()) && hasLogo;

        float baseH;
        float targetWidth;
        float brandIslandUnscaledW = 0.0f;
        float infoIslandUnscaledW = 0.0f;

        if (isCard) {
            float titleIconW = hasLogo ? 16.0f : 0.0f;
            float titleGap = hasLogo ? 6.0f : 0.0f;
            float headerW = titleIconW + titleGap + FontRenderer.getWidth(brand, CARD_TITLE_FONT);
            float subW = 0.0f;
            for (int i = 0; i < SEGMENTS.size(); i++) {
                if (i > 0) subW += 7.0f + 2.6f + 7.0f;
                subW += FontRenderer.getWidth(SEGMENTS.get(i), CARD_SUB_FONT);
            }
            baseH = CARD_HEIGHT;
            targetWidth = Math.max(120.0f, Math.max(headerW, subW) + 24.0f);
        } else if (isIsland) {
            baseH = PILL_HEIGHT;
            float brandInnerW = useIconBrand ? 20.0f : FontRenderer.getWidth(brand, FONT_SIZE);
            float brandPad = useIconBrand ? 7.0f : 11.0f;
            brandIslandUnscaledW = brandInnerW + brandPad * 2.0f;
            if (!SEGMENTS.isEmpty()) {
                float segContentW = 0.0f;
                for (int i = 0; i < SEGMENTS.size(); i++) {
                    if (i > 0) segContentW += SEP_GAP + SEP_DOT_SIZE + SEP_GAP;
                    segContentW += FontRenderer.getWidth(SEGMENTS.get(i), FONT_SIZE);
                }
                infoIslandUnscaledW = segContentW + 22.0f;
                targetWidth = brandIslandUnscaledW + ISLAND_GAP + infoIslandUnscaledW;
            } else {
                targetWidth = brandIslandUnscaledW;
            }
        } else {
            // Pill и Minimal — компактная однострочная геометрия
            baseH = PILL_HEIGHT;
            float brandW = useIconBrand ? BRAND_ICON_SIZE : FontRenderer.getWidth(brand, FONT_SIZE);
            float leftPad = useIconBrand ? ICON_PAD_LEFT : PAD_X;
            float rightPad = isMinimal ? 4.0f : PAD_X;
            float firstLeftGap = useIconBrand ? ICON_SEP_GAP : SEP_GAP;
            float contentW = brandW;
            for (int i = 0; i < SEGMENTS.size(); i++) {
                float gapBeforeDot = (i == 0) ? firstLeftGap : SEP_GAP;
                contentW += gapBeforeDot + SEP_DOT_SIZE + SEP_GAP + FontRenderer.getWidth(SEGMENTS.get(i), FONT_SIZE);
            }
            float minW = useIconBrand ? 36.0f : 80.0f;
            targetWidth = Math.max(minW, contentW + leftPad + rightPad);
        }

        if (smoothWidth < 0.0f) {
            smoothWidth = targetWidth;
        } else {
            smoothWidth = AnimationEngine.expLerp(smoothWidth, targetWidth, 14.0f, dt);
        }

        float hudScale = module.getHudScale();
        float targetScaledW = targetWidth * hudScale;
        float scaledW = smoothWidth * hudScale;
        float scaledH = baseH * hudScale;

        boolean dragging = HudEditor.isDragging(module) || HudEditor.isResizing(module);
        float maxTargetX = Math.max(MARGIN_EDGE, canvasW - targetScaledW - MARGIN_EDGE);

        float anchorX = module.getHudX();
        float refW = (lastTargetScaledW > 0.0f && !dragging) ? lastTargetScaledW : targetScaledW;
        float centerRatio = (anchorX + refW * 0.5f) / Math.max(1.0f, canvasW);

        if (!dragging && lastTargetScaledW > 0.0f) {
            float deltaW = targetScaledW - lastTargetScaledW;
            if (Math.abs(deltaW) > 0.01f) {
                float shiftedX = anchorX;
                if (centerRatio >= 0.35f && centerRatio <= 0.65f) {
                    shiftedX = anchorX - deltaW * 0.5f;
                } else if (centerRatio > 0.65f) {
                    shiftedX = anchorX - deltaW;
                }
                shiftedX = Math.clamp(shiftedX, MARGIN_EDGE, maxTargetX);
                module.setHudPositionSilently(shiftedX, module.getHudY());
                anchorX = shiftedX;
            }
        }
        lastTargetScaledW = targetScaledW;

        float maxX = Math.max(MARGIN_EDGE, canvasW - scaledW - MARGIN_EDGE);
        float maxY = Math.max(MARGIN_EDGE, canvasH - scaledH - MARGIN_EDGE);
        float targetX;
        if (!dragging && centerRatio >= 0.35f && centerRatio <= 0.65f) {
            float anchoredCenter = Math.clamp(anchorX, MARGIN_EDGE, maxTargetX) + targetScaledW * 0.5f;
            targetX = Math.clamp(anchoredCenter - scaledW * 0.5f, MARGIN_EDGE, maxX);
        } else if (!dragging && centerRatio > 0.65f) {
            float anchoredRight = Math.clamp(anchorX, MARGIN_EDGE, maxTargetX) + targetScaledW;
            targetX = Math.clamp(anchoredRight - scaledW, MARGIN_EDGE, maxX);
        } else {
            targetX = Math.clamp(anchorX, MARGIN_EDGE, maxX);
        }

        float baseY = Math.clamp(module.getHudY(), MARGIN_EDGE, maxY);
        float targetY = baseY;
        if (!dragging && module.avoidBossBars.getValue()) {
            targetY = computeBossBarSafeY(client, uiScale, fbW, fbH, targetX, baseY, scaledW, scaledH, canvasH);
        }

        if (dragging || smoothX < 0.0f || smoothY < 0.0f) {
            smoothX = targetX;
            smoothY = targetY;
        } else {
            smoothX = targetX;
            smoothY = AnimationEngine.expLerp(smoothY, targetY, 12.0f, dt);
        }

        module.updateRenderedBounds(smoothX, smoothY, scaledW, scaledH);
        if (client.currentScreen instanceof ClickGuiScreen clickGui
                && clickGui.isRectOverlappingWindow(smoothX, smoothY, scaledW, scaledH)) {
            return;
        }

        RenderBatch2D batch = NebulaRenderEngine.getBatch();
        KawaseBlur blur = NebulaRenderEngine.getBlur();

        int blurredTex = 0;
        float blurStrength = ClientSettings.getBlurStrength();
        float blurFade = blurStrength <= 0.01f ? 0.0f : Math.clamp(blurStrength / 0.25f, 0.0f, 1.0f);
        if (!isMinimal && blurFade > 0.001f && client.getFramebuffer() != null
                && client.getFramebuffer().getColorAttachment() instanceof GlTexture glTexture) {
            int fbTex = glTexture.getGlId();
            if (fbTex > 0) {
                float offset = Math.clamp(1.6f * blurStrength, 0.25f, 4.0f);
                blurredTex = blur.renderBlur(fbTex, fbW, fbH, 3, offset);
            }
        }

        int accent = ClientSettings.getAccentColor();
        int brandAccent = ColorUtil.lerp(accent, 0xFFFFFFFF, 0.25f);
        float uiOpacity = ClientSettings.getUiOpacity();

        batch.begin(canvasW, canvasH, uiScale);

        if (isCard) {
            renderCardLayout(batch, blur, blurredTex, blurFade, canvasW, canvasH,
                    smoothX, smoothY, scaledW, scaledH, hudScale,
                    brand, logoTex, hasLogo, useIconBrand, accent, brandAccent, uiOpacity);
        } else if (isIsland) {
            renderIslandLayout(batch, blur, blurredTex, blurFade, canvasW, canvasH,
                    smoothX, smoothY, scaledW, scaledH, hudScale,
                    brandIslandUnscaledW * hudScale,
                    brand, logoTex, useIconBrand, accent, brandAccent, uiOpacity);
        } else {
            renderSingleRowLayout(batch, blur, blurredTex, blurFade, canvasW, canvasH,
                    smoothX, smoothY, scaledW, scaledH, hudScale,
                    isMinimal, brand, logoTex, useIconBrand, accent, brandAccent, uiOpacity);
        }

        batch.end();
    }

    private static void renderCardLayout(RenderBatch2D batch, KawaseBlur blur, int blurredTex, float blurFade,
                                         float canvasW, float canvasH,
                                         float x, float y, float w, float h, float hudScale,
                                         String brand, Texture2D logoTex, boolean hasLogo, boolean useIconBrand,
                                         int accent, int brandAccent, float uiOpacity) {
        float cardRadius = 7.5f * hudScale;
        int bgColor = ColorUtil.argb((int) (232.0f * uiOpacity * fadeAlpha), 14, 15, 22);
        int borderColor = ColorUtil.withAlpha(accent, 0.42f * fadeAlpha);

        batch.drawShadow(x, y, w, h, cardRadius, 14.0f * hudScale, ColorUtil.argb((int) (105 * fadeAlpha), 0, 0, 0));
        if (blurredTex != 0 && blurFade > 0.001f) {
            blur.drawBlurredRect(batch, blurredTex, x, y, w, h, cardRadius, canvasW, canvasH,
                    ColorUtil.argb((int) (255.0f * fadeAlpha * blurFade), 255, 255, 255));
        }
        batch.drawRoundedRectWithOutline(x, y, w, h, cardRadius, bgColor, 1.0f * hudScale, borderColor);

        batch.beginScissor(x + 1.0f, y + 1.0f, Math.max(1.0f, w - 2.0f), Math.max(1.0f, h - 2.0f), canvasW, canvasH);

        float padX = 12.0f * hudScale;
        float topY = y + 6.5f * hudScale;
        float iconSize = (useIconBrand ? 17.5f : 15.0f) * hudScale;
        float titleFont = CARD_TITLE_FONT * hudScale;
        float titleH = FontRenderer.getHeight(titleFont);
        float rowTopH = Math.max(iconSize, titleH);

        float curX = x + padX;
        if (hasLogo) {
            float logoY = topY + (rowTopH - iconSize) * 0.5f;
            batch.drawTexturedRect(
                    logoTex.getTextureId(),
                    curX, logoY, iconSize, iconSize,
                    0.0f, 0.0f, 1.0f, 1.0f,
                    ColorUtil.withAlpha(accent, fadeAlpha)
            );
            curX += iconSize + 6.0f * hudScale;
        }
        float titleY = topY + (rowTopH - titleH) * 0.5f;
        FontRenderer.drawText(batch, brand, curX, titleY, titleFont, ColorUtil.withAlpha(brandAccent, fadeAlpha));

        // Тонкая разделительная линия между строками карточки
        float sepLineY = y + 25.0f * hudScale;
        batch.drawRect(
                x + padX,
                sepLineY,
                Math.max(4.0f, w - padX * 2.0f),
                1.0f * hudScale,
                ColorUtil.argb((int) (26 * fadeAlpha), 255, 255, 255)
        );

        // Нижняя строка телеметрии
        float subFont = CARD_SUB_FONT * hudScale;
        float subH = FontRenderer.getHeight(subFont);
        float subY = y + 28.5f * hudScale + ((h - 32.0f * hudScale) - subH) * 0.5f;
        float subDotSize = 2.6f * hudScale;
        float subDotY = subY + (subH - subDotSize) * 0.5f;
        float subGap = 7.0f * hudScale;
        float sx = x + padX;
        int dotCol = ColorUtil.withAlpha(accent, 0.82f * fadeAlpha);
        int infoCol = ColorUtil.argb((int) (228 * fadeAlpha), 224, 227, 236);

        for (int i = 0; i < SEGMENTS.size(); i++) {
            String seg = SEGMENTS.get(i);
            if (i > 0) {
                sx += subGap;
                batch.drawRoundedRect(sx, subDotY, subDotSize, subDotSize, subDotSize * 0.5f, dotCol);
                sx += subDotSize + subGap;
            }
            FontRenderer.drawText(batch, seg, sx, subY, subFont, infoCol);
            sx += FontRenderer.getWidth(seg, subFont);
        }

        batch.endScissor();
    }

    private static void renderIslandLayout(RenderBatch2D batch, KawaseBlur blur, int blurredTex, float blurFade,
                                           float canvasW, float canvasH,
                                           float x, float y, float totalW, float h, float hudScale,
                                           float brandIslandW,
                                           String brand, Texture2D logoTex, boolean useIconBrand,
                                           int accent, int brandAccent, float uiOpacity) {
        float islandRadius = 8.0f * hudScale;
        float gap = ISLAND_GAP * hudScale;
        float leftW = Math.min(totalW, brandIslandW);

        // 1. Левая акцентно-тёмная плашка с брендом
        int brandBg = ColorUtil.withAlpha(
                ColorUtil.lerp(0xFF0E1018, accent, 0.24f),
                Math.clamp(0.72f + 0.24f * uiOpacity, 0.72f, 0.96f) * fadeAlpha
        );
        batch.drawShadow(x, y, leftW, h, islandRadius, 11.0f * hudScale, ColorUtil.withAlpha(accent, 0.24f * fadeAlpha));
        if (blurredTex != 0 && blurFade > 0.001f) {
            blur.drawBlurredRect(batch, blurredTex, x, y, leftW, h, islandRadius, canvasW, canvasH,
                    ColorUtil.argb((int) (255.0f * fadeAlpha * blurFade), 255, 255, 255));
        }
        batch.drawRoundedRectWithOutline(
                x, y, leftW, h, islandRadius,
                brandBg, 1.1f * hudScale, ColorUtil.withAlpha(accent, 0.72f * fadeAlpha)
        );

        batch.beginScissor(x + 1.0f, y, Math.max(1.0f, leftW - 2.0f), h, canvasW, canvasH);
        if (useIconBrand) {
            float logoSize = 20.0f * hudScale;
            batch.drawTexturedRect(
                    logoTex.getTextureId(),
                    x + (leftW - logoSize) * 0.5f,
                    y + (h - logoSize) * 0.5f,
                    logoSize, logoSize,
                    0.0f, 0.0f, 1.0f, 1.0f,
                    ColorUtil.withAlpha(accent, fadeAlpha)
            );
        } else {
            float scaledFont = FONT_SIZE * hudScale;
            float textW = FontRenderer.getWidth(brand, scaledFont);
            float textY = y + (h - FontRenderer.getHeight(scaledFont)) * 0.5f;
            FontRenderer.drawText(batch, brand, x + (leftW - textW) * 0.5f, textY, scaledFont, ColorUtil.withAlpha(brandAccent, fadeAlpha));
        }
        batch.endScissor();

        // 2. Правая стеклянная плашка с информацией (с зазором 4 px)
        if (SEGMENTS.isEmpty()) {
            return;
        }
        float infoX = x + leftW + gap;
        float infoW = totalW - leftW - gap;
        if (infoW <= 6.0f) {
            return;
        }

        int infoBg = ColorUtil.argb((int) (226.0f * uiOpacity * fadeAlpha), 13, 15, 20);
        int infoBorder = ColorUtil.argb((int) (40 * fadeAlpha), 255, 255, 255);
        batch.drawShadow(infoX, y, infoW, h, islandRadius, 10.0f * hudScale, ColorUtil.argb((int) (85 * fadeAlpha), 0, 0, 0));
        if (blurredTex != 0 && blurFade > 0.001f) {
            blur.drawBlurredRect(batch, blurredTex, infoX, y, infoW, h, islandRadius, canvasW, canvasH,
                    ColorUtil.argb((int) (255.0f * fadeAlpha * blurFade), 255, 255, 255));
        }
        batch.drawRoundedRectWithOutline(infoX, y, infoW, h, islandRadius, infoBg, 1.0f * hudScale, infoBorder);

        batch.beginScissor(infoX + 1.0f, y, Math.max(1.0f, infoW - 2.0f), h, canvasW, canvasH);
        float scaledFont = FONT_SIZE * hudScale;
        float textY = y + (h - FontRenderer.getHeight(scaledFont)) * 0.5f;
        float dotSize = SEP_DOT_SIZE * hudScale;
        float dotY = y + (h - dotSize) * 0.5f;
        float scaledGap = SEP_GAP * hudScale;
        int dotColor = ColorUtil.withAlpha(accent, 0.78f * fadeAlpha);
        int infoColor = ColorUtil.argb((int) (238 * fadeAlpha), 229, 231, 235);

        float curX = infoX + 11.0f * hudScale;
        for (int i = 0; i < SEGMENTS.size(); i++) {
            String seg = SEGMENTS.get(i);
            if (i > 0) {
                curX += scaledGap;
                batch.drawRoundedRect(curX, dotY, dotSize, dotSize, dotSize * 0.5f, dotColor);
                curX += dotSize + scaledGap;
            }
            FontRenderer.drawText(batch, seg, curX, textY, scaledFont, infoColor);
            curX += FontRenderer.getWidth(seg, scaledFont);
        }
        batch.endScissor();
    }

    private static void renderSingleRowLayout(RenderBatch2D batch, KawaseBlur blur, int blurredTex, float blurFade,
                                              float canvasW, float canvasH,
                                              float x, float y, float w, float h, float hudScale,
                                              boolean isMinimal,
                                              String brand, Texture2D logoTex, boolean useIconBrand,
                                              int accent, int brandAccent, float uiOpacity) {
        if (!isMinimal) {
            // Классическая круглая капсула: borderRadius = height / 2
            float pillRadius = h * 0.5f;
            int borderColor = ColorUtil.withAlpha(accent, 0.45f * fadeAlpha);
            int bgColor = ColorUtil.argb((int) (235.0f * uiOpacity * fadeAlpha), 13, 15, 18);

            batch.drawShadow(x, y, w, h, pillRadius, 12.0f * hudScale,
                    ColorUtil.argb((int) (90 * fadeAlpha), 0, 0, 0));

            if (blurredTex != 0 && blurFade > 0.001f) {
                blur.drawBlurredRect(
                        batch, blurredTex,
                        x, y, w, h,
                        pillRadius, canvasW, canvasH,
                        ColorUtil.argb((int) (255.0f * fadeAlpha * blurFade), 255, 255, 255)
                );
            }

            batch.drawRoundedRectWithOutline(
                    x, y, w, h,
                    pillRadius, bgColor, 1.0f * hudScale, borderColor
            );
        }

        batch.beginScissor(x + 1.0f, y, Math.max(1.0f, w - 2.0f), h, canvasW, canvasH);

        float scaledFont = FONT_SIZE * hudScale;
        float scaledDot = SEP_DOT_SIZE * hudScale;
        float scaledGap = SEP_GAP * hudScale;
        float scaledFirstGap = (useIconBrand ? ICON_SEP_GAP : SEP_GAP) * hudScale;
        float leftPad = (useIconBrand ? ICON_PAD_LEFT : PAD_X) * hudScale;
        float textY = y + (h - FontRenderer.getHeight(scaledFont)) * 0.5f;
        float dotY = y + (h - scaledDot) * 0.5f;
        float curX = x + leftPad;
        int shadowCol = ColorUtil.argb((int) (175 * fadeAlpha), 0, 0, 0);
        float shOff = 1.15f * hudScale;

        if (useIconBrand) {
            float scaledLogo = BRAND_ICON_SIZE * hudScale;
            float logoY = y + (h - scaledLogo) * 0.5f;
            if (isMinimal) {
                batch.drawTexturedRect(
                        logoTex.getTextureId(),
                        curX + shOff, logoY + shOff, scaledLogo, scaledLogo,
                        0.0f, 0.0f, 1.0f, 1.0f,
                        shadowCol
                );
            }
            batch.drawTexturedRect(
                    logoTex.getTextureId(),
                    curX, logoY, scaledLogo, scaledLogo,
                    0.0f, 0.0f, 1.0f, 1.0f,
                    ColorUtil.withAlpha(accent, fadeAlpha)
            );
            curX += scaledLogo;
        } else {
            if (isMinimal) {
                FontRenderer.drawText(batch, brand, curX + shOff, textY + shOff, scaledFont, shadowCol);
            }
            FontRenderer.drawText(batch, brand, curX, textY, scaledFont, ColorUtil.withAlpha(brandAccent, fadeAlpha));
            curX += FontRenderer.getWidth(brand, scaledFont);
        }

        int dotColor = ColorUtil.withAlpha(accent, 0.82f * fadeAlpha);
        int infoColor = ColorUtil.argb((int) (242 * fadeAlpha), 232, 235, 242);

        for (int i = 0; i < SEGMENTS.size(); i++) {
            String seg = SEGMENTS.get(i);
            curX += (i == 0) ? scaledFirstGap : scaledGap;
            if (isMinimal) {
                batch.drawRoundedRect(curX + shOff, dotY + shOff, scaledDot, scaledDot, scaledDot * 0.5f, shadowCol);
            }
            batch.drawRoundedRect(curX, dotY, scaledDot, scaledDot, scaledDot * 0.5f, dotColor);
            curX += scaledDot + scaledGap;

            if (isMinimal) {
                FontRenderer.drawText(batch, seg, curX + shOff, textY + shOff, scaledFont, shadowCol);
            }
            FontRenderer.drawText(batch, seg, curX, textY, scaledFont, infoColor);
            curX += FontRenderer.getWidth(seg, scaledFont);
        }

        batch.endScissor();
    }

    private static float computeHudDelta() {
        long now = System.nanoTime();
        double dt = (now - lastTimeNs) / 1_000_000_000.0;
        if (lastTimeNs == 0L || dt <= 0.0 || dt > 0.1) {
            dt = 0.016;
        }
        lastTimeNs = now;
        float rawDt = (float) Math.clamp(dt, 0.0001, 0.05);
        return Math.clamp(rawDt * ClientSettings.getAnimationSpeed(), 0.0001f, 0.1f);
    }

    private static void buildSegments(MinecraftClient client, WatermarkModule module) {
        SEGMENTS.clear();

        if (module.showUsername.getValue()) {
            String username = (client.getSession() != null && client.getSession().getUsername() != null)
                    ? client.getSession().getUsername()
                    : "Player";
            SEGMENTS.add(username);
        }

        if (module.showServer.getValue()) {
            String server = "Singleplayer";
            if (!client.isInSingleplayer()) {
                ServerInfo entry = client.getCurrentServerEntry();
                if (entry != null && entry.address != null && !entry.address.isBlank()) {
                    server = entry.address;
                } else {
                    server = "Multiplayer";
                }
            }
            SEGMENTS.add(server);
        }

        if (module.showFps.getValue()) {
            SEGMENTS.add(client.getCurrentFps() + " FPS");
        }

        if (module.showPing.getValue()) {
            int pingMs = 0;
            if (!client.isInSingleplayer() && client.getNetworkHandler() != null && client.player != null) {
                PlayerListEntry entry = client.getNetworkHandler().getPlayerListEntry(client.player.getUuid());
                if (entry != null) {
                    pingMs = Math.max(0, entry.getLatency());
                }
            }
            SEGMENTS.add(pingMs + " ms");
        }

        if (module.showSystemTime.getValue()) {
            SEGMENTS.add(LocalTime.now().format(TIME_FORMATTER));
        }
    }

    private static float computeBossBarSafeY(MinecraftClient client, float uiScale, int fbW, int fbH,
                                             float wmX, float baseY, float wmW, float wmH, float canvasH) {
        var bossbarChanger = ModuleManager.getBossbarChangerModule();
        if (bossbarChanger != null && bossbarChanger.isEnabled()) {
            return baseY;
        }
        if (client.inGameHud == null) return baseY;
        BossBarHud bossBarHud = client.inGameHud.getBossBarHud();
        if (bossBarHud == null) return baseY;

        Map<UUID, ClientBossBar> bossBars = ((BossBarHudAccessor) bossBarHud).nebulavisuals$getBossBars();
        if (bossBars == null || bossBars.isEmpty()) {
            return baseY;
        }

        int scaledW = Math.max(1, client.getWindow().getScaledWidth());
        int scaledH = Math.max(1, client.getWindow().getScaledHeight());

        int curScaledY = 12;
        int bottomScaledY = 0;
        int maxHalfWidth = 91;

        for (ClientBossBar bar : bossBars.values()) {
            if (curScaledY >= scaledH / 3) {
                break;
            }
            if (client.textRenderer != null && bar.getName() != null) {
                int titleW = client.textRenderer.getWidth(bar.getName());
                maxHalfWidth = Math.max(maxHalfWidth, titleW / 2);
            }
            bottomScaledY = curScaledY + 5;
            curScaledY += 19;
        }

        if (bottomScaledY <= 0) {
            return baseY;
        }

        float scaleToCanvasX = (float) fbW / (scaledW * uiScale);
        float scaleToCanvasY = (float) fbH / (scaledH * uiScale);

        float barLeftCanvas = (scaledW * 0.5f - maxHalfWidth) * scaleToCanvasX;
        float barRightCanvas = (scaledW * 0.5f + maxHalfWidth) * scaleToCanvasX;
        float bossBarTopCanvas = 6.0f * scaleToCanvasY;
        float bossBarBottomCanvas = bottomScaledY * scaleToCanvasY;

        boolean overlapsX = wmX + wmW + 6.0f > barLeftCanvas && wmX - 6.0f < barRightCanvas;
        boolean overlapsY = baseY < bossBarBottomCanvas + 6.0f && (baseY + wmH) > bossBarTopCanvas;
        if (!overlapsX || !overlapsY) {
            return baseY;
        }

        float maxY = Math.max(MARGIN_EDGE, canvasH - wmH - MARGIN_EDGE);
        return Math.min(maxY, Math.max(baseY, bossBarBottomCanvas + 6.0f));
    }
}
