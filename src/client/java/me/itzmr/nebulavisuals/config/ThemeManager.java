package me.itzmr.nebulavisuals.config;

import me.itzmr.nebulavisuals.render.engine2d.NebulaRenderEngine;
import me.itzmr.nebulavisuals.render.engine2d.animation.AnimationEngine;
import me.itzmr.nebulavisuals.render.engine2d.blur.KawaseBlur;
import me.itzmr.nebulavisuals.render.engine2d.util.ColorUtil;

/**
 * Централизованный менеджер тем оформления ({@link ClientTheme#DARK} / {@link ClientTheme#LIGHT})
 * для всего интерфейса клиента: ClickGUI, экранов меню и HUD-виджетов.
 *
 * <p>Поддерживает плавную интерполяцию всех палитр ({@code lightMix: 0.0 -> 1.0})
 * при переключении темы в реальном времени.</p>
 */
public final class ThemeManager {
    private static boolean animInitialized = false;
    private static float lightMix = 0.0f;
    private static long lastStepNs = 0L;

    private ThemeManager() {}

    public static ClientTheme getTheme() {
        return LocalizationManager.getClientTheme();
    }

    public static boolean isLight() {
        return getTheme() == ClientTheme.LIGHT;
    }

    public static void setTheme(ClientTheme theme) {
        ClientTheme prev = getTheme();
        LocalizationManager.setClientTheme(theme);
        if (theme != prev) {
            invalidateBlur();
        }
    }

    public static void invalidateBlur() {
        if (NebulaRenderEngine.isInitialized()) {
            KawaseBlur blur = NebulaRenderEngine.getBlur();
            if (blur != null) {
                blur.invalidate();
            }
        }
    }

    public static float getLightMix() {
        ClientTheme targetTheme = getTheme();
        float target = targetTheme == ClientTheme.LIGHT ? 1.0f : 0.0f;
        long now = System.nanoTime();
        if (!animInitialized) {
            animInitialized = true;
            lightMix = target;
            lastStepNs = now;
            return lightMix;
        }
        if (now - lastStepNs >= 1_500_000L) {
            float dt = Math.clamp((now - lastStepNs) * 1.0e-9f, 0.0f, 0.05f);
            lastStepNs = now;
            lightMix = AnimationEngine.expLerp(lightMix, target, 12.0f, dt);
        }
        return lightMix;
    }

    // ==================== Текст и акценты ====================

    public static int textPrimary(float alpha) {
        float m = getLightMix();
        int rgb = ColorUtil.lerp(0xFFF4F4F8, 0xFF18181B, m);
        return ColorUtil.withAlpha(rgb, alpha);
    }

    public static int textSecondary(float alpha) {
        float m = getLightMix();
        int rgb = ColorUtil.lerp(0xFFD1D5DB, 0xFF3F3F46, m);
        return ColorUtil.withAlpha(rgb, alpha);
    }

    public static int textMuted(float alpha) {
        float m = getLightMix();
        int rgb = ColorUtil.lerp(0xFF9CA3AF, 0xFF52525B, m);
        return ColorUtil.withAlpha(rgb, alpha);
    }

    /**
     * Затемняет слишком яркие акцентные цвета на светлой теме для комфортной читаемости текста и иконок.
     */
    public static int accentForText(int accent, float alpha) {
        float m = getLightMix();
        if (m <= 0.01f) {
            return ColorUtil.withAlpha(accent, alpha);
        }
        float[] hsb = ClientSettings.argbToHsb(accent);
        float maxBright = 0.62f;
        if (hsb[2] > maxBright) {
            float targetBright = Math.max(0.32f, hsb[2] * 0.68f);
            float adjustedSat = hsb[1] < 0.15f ? hsb[1] : Math.min(1.0f, hsb[1] * 1.12f);
            int darkened = ClientSettings.hsbToArgb(hsb[0], adjustedSat, targetBright);
            return ColorUtil.withAlpha(ColorUtil.lerp(accent, darkened, m), alpha);
        }
        return ColorUtil.withAlpha(accent, alpha);
    }

    public static int accentActiveText(int accentHover, float alpha) {
        float m = getLightMix();
        int darkCol = ColorUtil.lerp(0xFFFFFFFF, accentHover, 0.55f);
        int lightCol = accentForText(accentHover, 1.0f);
        return ColorUtil.withAlpha(ColorUtil.lerp(darkCol, lightCol, m), alpha);
    }

    // ==================== Окна, карточки и стеклянные поверхности ====================

    public static int clickGuiWindowCorner(int corner, float uiOpacity, float alpha) {
        float m = getLightMix();
        float op = Math.clamp(uiOpacity, 0.08f, 1.0f);
        int darkRgb = switch (corner) {
            case 0 -> 0xFF100F18;
            case 2 -> 0xFF0C0B13;
            default -> 0xFF0E0D16;
        };
        int lightRgb = switch (corner) {
            case 0 -> 0xFFF8F9FD;
            case 2 -> 0xFFEEF1FA;
            default -> 0xFFF4F6FC;
        };
        float darkA = (switch (corner) {
            case 0 -> 222.0f / 255.0f;
            case 2 -> 236.0f / 255.0f;
            default -> 228.0f / 255.0f;
        }) * op;
        float lightA = (switch (corner) {
            case 0 -> 236.0f / 255.0f;
            case 2 -> 226.0f / 255.0f;
            default -> 232.0f / 255.0f;
        }) * op;
        int colDark = ColorUtil.withAlpha(darkRgb, darkA * alpha);
        int colLight = ColorUtil.withAlpha(lightRgb, lightA * alpha);
        return ColorUtil.lerp(colDark, colLight, m);
    }

    public static int clickGuiSidebarBg(float uiOpacity, float alpha) {
        float m = getLightMix();
        float op = Math.clamp(uiOpacity, 0.08f, 1.0f);
        int colDark = ColorUtil.argb(Math.round(230.0f * op * alpha), 14, 13, 21);
        int colLight = ColorUtil.argb(Math.round(236.0f * op * alpha), 240, 242, 249);
        return ColorUtil.lerp(colDark, colLight, m);
    }

    public static int clickGuiContentBg(float uiOpacity, float alpha) {
        float m = getLightMix();
        float op = Math.clamp(uiOpacity, 0.08f, 1.0f);
        int colDark = ColorUtil.argb(Math.round(176.0f * op * alpha), 12, 11, 19);
        int colLight = ColorUtil.argb(Math.round(226.0f * op * alpha), 248, 249, 253);
        return ColorUtil.lerp(colDark, colLight, m);
    }

    public static int glassPanelBg(float uiOpacity, float alpha) {
        float m = getLightMix();
        float op = Math.clamp(uiOpacity, 0.08f, 1.0f);
        int colDark = ColorUtil.argb(Math.round(230.0f * op * alpha), 16, 15, 24);
        int colLight = ColorUtil.argb(Math.round(234.0f * op * alpha), 248, 249, 253);
        return ColorUtil.lerp(colDark, colLight, m);
    }

    public static int hudCardBg(float uiOpacity, float alpha) {
        float m = getLightMix();
        float op = Math.clamp(uiOpacity, 0.08f, 1.0f);
        int colDark = ColorUtil.argb(Math.round(234.0f * op * alpha), 16, 15, 24);
        int colLight = ColorUtil.argb(Math.round(238.0f * op * alpha), 248, 249, 253);
        return ColorUtil.lerp(colDark, colLight, m);
    }

    public static int glassSectionBg(float uiOpacity, float alpha) {
        float m = getLightMix();
        float op = Math.clamp(uiOpacity, 0.08f, 1.0f);
        int colDark = ColorUtil.argb(Math.round(18.0f * op * alpha), 255, 255, 255);
        int colLight = ColorUtil.argb(Math.round(185.0f * op * alpha), 255, 255, 255);
        return ColorUtil.lerp(colDark, colLight, m);
    }

    public static int moduleCardBg(float hoverAnim, float uiOpacity, float alpha) {
        float m = getLightMix();
        float op = Math.clamp(uiOpacity, 0.08f, 1.0f);
        int colDark = ColorUtil.lerp(
                ColorUtil.argb(Math.round(12.0f * op * alpha), 255, 255, 255),
                ColorUtil.argb(Math.round(24.0f * op * alpha), 255, 255, 255),
                hoverAnim
        );
        int colLight = ColorUtil.lerp(
                ColorUtil.argb(Math.round(175.0f * op * alpha), 255, 255, 255),
                ColorUtil.argb(Math.round(225.0f * op * alpha), 255, 255, 255),
                hoverAnim
        );
        return ColorUtil.lerp(colDark, colLight, m);
    }

    public static int dropdownBg(float uiOpacity, float alpha) {
        float m = getLightMix();
        int darkA = Math.round(Math.max(214.0f, 224.0f * (0.85f + 0.15f * uiOpacity)) * alpha);
        int lightA = Math.round(Math.max(228.0f, 240.0f * (0.85f + 0.15f * uiOpacity)) * alpha);
        int colDark = ColorUtil.argb(darkA, 20, 18, 28);
        int colLight = ColorUtil.argb(lightA, 248, 249, 253);
        return ColorUtil.lerp(colDark, colLight, m);
    }

    public static int modalBg(float uiOpacity, float alpha) {
        float m = getLightMix();
        int colDark = ColorUtil.argb(Math.round(Math.clamp(228.0f * uiOpacity + 24.0f, 180.0f, 248.0f) * alpha), 14, 17, 23);
        int colLight = ColorUtil.argb(Math.round(244.0f * alpha), 248, 249, 253);
        return ColorUtil.lerp(colDark, colLight, m);
    }

    public static int modalScrim(float alpha) {
        float m = getLightMix();
        return ColorUtil.lerp(
                ColorUtil.argb(Math.round(145.0f * alpha), 5, 7, 11),
                ColorUtil.argb(Math.round(110.0f * alpha), 24, 24, 32),
                m
        );
    }

    public static int pauseOverlayBg(float alpha) {
        float m = getLightMix();
        return ColorUtil.lerp(
                ColorUtil.argb(Math.round(110.0f * alpha), 7, 8, 14),
                ColorUtil.argb(Math.round(78.0f * alpha), 232, 236, 246),
                m
        );
    }

    public static int worldOverlayBg(float alpha) {
        float m = getLightMix();
        return ColorUtil.lerp(
                ColorUtil.argb(Math.round(40.0f * alpha), 6, 8, 12),
                ColorUtil.argb(Math.round(34.0f * alpha), 234, 238, 246),
                m
        );
    }

    // ==================== Кнопки, капсулы, списки и поля ввода ====================

    public static int capsuleBg(boolean active, float hoverAnim, float alpha) {
        float m = getLightMix();
        int darkCol = !active
                ? ColorUtil.argb(Math.round(115.0f * alpha), 28, 27, 40)
                : ColorUtil.lerp(
                        ColorUtil.argb(Math.round(212.0f * alpha), 35, 32, 48),
                        ColorUtil.argb(Math.round(236.0f * alpha), 49, 45, 68),
                        hoverAnim
                );
        int lightCol = !active
                ? ColorUtil.argb(Math.round(150.0f * alpha), 228, 231, 242)
                : ColorUtil.lerp(
                        ColorUtil.argb(Math.round(217.0f * alpha), 232, 235, 245),
                        ColorUtil.argb(Math.round(240.0f * alpha), 220, 224, 238),
                        hoverAnim
                );
        return ColorUtil.lerp(darkCol, lightCol, m);
    }

    public static int capsuleBorder(boolean active, float hoverAnim, int accent, float alpha) {
        float m = getLightMix();
        if (!active) {
            return ColorUtil.lerp(
                    ColorUtil.argb(Math.round(14.0f * alpha), 255, 255, 255),
                    ColorUtil.argb(Math.round(20.0f * alpha), 24, 24, 27),
                    m
            );
        }
        int idleBorder = ColorUtil.lerp(
                ColorUtil.argb(Math.round(22.0f * alpha), 255, 255, 255),
                ColorUtil.argb(Math.round(34.0f * alpha), 24, 24, 27),
                m
        );
        int hoverBorder = ColorUtil.withAlpha(accent, 0.82f * alpha);
        return ColorUtil.lerp(idleBorder, hoverBorder, hoverAnim);
    }

    public static int capsuleText(boolean active, float hoverAnim, float alpha) {
        float m = getLightMix();
        if (!active) {
            return textMuted(0.70f * alpha);
        }
        int darkText = ColorUtil.withAlpha(ColorUtil.lerp(0xFFEAE8F2, 0xFFFFFFFF, hoverAnim), alpha);
        int lightText = ColorUtil.withAlpha(ColorUtil.lerp(0xFF18181B, 0xFF09090B, hoverAnim), alpha);
        return ColorUtil.lerp(darkText, lightText, m);
    }

    public static int exitCapsuleBg(float hoverAnim, float confirmBoost, float alpha) {
        float m = getLightMix();
        int darkIdle = ColorUtil.lerp(
                ColorUtil.argb(Math.round(215.0f * alpha), 44, 21, 31),
                ColorUtil.argb(Math.round(235.0f * alpha), 68, 25, 39),
                confirmBoost
        );
        int darkHover = ColorUtil.lerp(
                ColorUtil.argb(Math.round(238.0f * alpha), 62, 26, 39),
                ColorUtil.argb(Math.round(245.0f * alpha), 84, 29, 45),
                confirmBoost
        );
        int lightIdle = ColorUtil.lerp(
                ColorUtil.argb(Math.round(222.0f * alpha), 252, 228, 232),
                ColorUtil.argb(Math.round(238.0f * alpha), 250, 208, 214),
                confirmBoost
        );
        int lightHover = ColorUtil.lerp(
                ColorUtil.argb(Math.round(242.0f * alpha), 250, 210, 216),
                ColorUtil.argb(Math.round(248.0f * alpha), 246, 188, 198),
                confirmBoost
        );
        return ColorUtil.lerp(
                ColorUtil.lerp(darkIdle, darkHover, hoverAnim),
                ColorUtil.lerp(lightIdle, lightHover, hoverAnim),
                m
        );
    }

    public static int exitCapsuleBorder(float hoverAnim, float confirmBoost, float alpha) {
        float m = getLightMix();
        int darkIdle = ColorUtil.argb(Math.round((78.0f + 110.0f * confirmBoost) * alpha), 217, 83, 83);
        int lightIdle = ColorUtil.argb(Math.round((95.0f + 100.0f * confirmBoost) * alpha), 220, 38, 38);
        int idle = ColorUtil.lerp(darkIdle, lightIdle, m);
        int hover = ColorUtil.withAlpha(m > 0.5f ? 0xFFDC2626 : 0xFFEA6262, 0.85f * alpha);
        return ColorUtil.lerp(idle, hover, hoverAnim);
    }

    public static int exitCapsuleText(float hoverAnim, float confirmBoost, float alpha) {
        float m = getLightMix();
        int darkCol = ColorUtil.withAlpha(ColorUtil.lerp(ColorUtil.lerp(0xFFD95353, 0xFFF27676, confirmBoost), 0xFFFF9292, hoverAnim), alpha);
        int lightCol = ColorUtil.withAlpha(ColorUtil.lerp(ColorUtil.lerp(0xFFDC2626, 0xFFB91C1C, confirmBoost), 0xFF991B1B, hoverAnim), alpha);
        return ColorUtil.lerp(darkCol, lightCol, m);
    }

    public static int controlFill(float hoverAnim, float alpha) {
        float m = getLightMix();
        int dark = ColorUtil.argb(Math.round((14.0f + 14.0f * hoverAnim) * alpha), 255, 255, 255);
        int light = ColorUtil.argb(Math.round((165.0f + 45.0f * hoverAnim) * alpha), 255, 255, 255);
        return ColorUtil.lerp(dark, light, m);
    }

    public static int sidebarTabNeutralFill(float hoverAnim, float alpha) {
        float m = getLightMix();
        int dark = ColorUtil.argb(Math.round((8.0f + 13.0f * hoverAnim) * alpha), 255, 255, 255);
        int light = ColorUtil.argb(Math.round((14.0f + 22.0f * hoverAnim) * alpha), 24, 24, 27);
        return ColorUtil.lerp(dark, light, m);
    }

    public static int dropdownRowHoverBg(float hoverAnim, float alpha) {
        float m = getLightMix();
        int dark = ColorUtil.argb(Math.round(24.0f * hoverAnim * alpha), 255, 255, 255);
        int light = ColorUtil.argb(Math.round(22.0f * hoverAnim * alpha), 24, 24, 27);
        return ColorUtil.lerp(dark, light, m);
    }

    public static int inputBg(float uiOpacity, float alpha) {
        float m = getLightMix();
        int dark = ColorUtil.argb(Math.round(170.0f * uiOpacity * alpha), 12, 13, 21);
        int light = ColorUtil.argb(Math.round((185.0f + 50.0f * uiOpacity) * alpha), 255, 255, 255);
        return ColorUtil.lerp(dark, light, m);
    }

    public static int subListBg(float uiOpacity, float alpha) {
        float m = getLightMix();
        int dark = ColorUtil.argb(Math.round(135.0f * uiOpacity * alpha), 11, 12, 20);
        int light = ColorUtil.argb(Math.round((125.0f + 55.0f * uiOpacity) * alpha), 232, 235, 244);
        return ColorUtil.lerp(dark, light, m);
    }

    public static int subCardBg(float hoverAnim, float uiOpacity, float alpha) {
        float m = getLightMix();
        int dark = ColorUtil.lerp(
                ColorUtil.argb(Math.round(165.0f * uiOpacity * alpha), 24, 24, 38),
                ColorUtil.argb(Math.round(205.0f * uiOpacity * alpha), 36, 35, 54),
                hoverAnim
        );
        int light = ColorUtil.lerp(
                ColorUtil.argb(Math.round((190.0f + 35.0f * uiOpacity) * alpha), 255, 255, 255),
                ColorUtil.argb(Math.round(242.0f * alpha), 255, 255, 255),
                hoverAnim
        );
        return ColorUtil.lerp(dark, light, m);
    }

    public static int trackBg(float alpha) {
        float m = getLightMix();
        int dark = ColorUtil.argb(Math.round(36.0f * alpha), 255, 255, 255);
        int light = ColorUtil.argb(Math.round(36.0f * alpha), 24, 24, 27);
        return ColorUtil.lerp(dark, light, m);
    }

    public static int knobColor(float alpha) {
        return ColorUtil.argb(Math.round(255.0f * alpha), 255, 255, 255);
    }

    // ==================== Рамки, разделители, тени ====================

    public static int windowBorder(float alpha) {
        float m = getLightMix();
        return ColorUtil.lerp(
                ColorUtil.argb(Math.round(135.0f * alpha), 58, 62, 74),
                ColorUtil.argb(Math.round(42.0f * alpha), 24, 24, 27),
                m
        );
    }

    public static int panelBorder(float alpha) {
        float m = getLightMix();
        return ColorUtil.lerp(
                ColorUtil.argb(Math.round(23.0f * alpha), 255, 255, 255),
                ColorUtil.argb(Math.round(26.0f * alpha), 24, 24, 27),
                m
        );
    }

    public static int subtleBorder(float alpha) {
        float m = getLightMix();
        return ColorUtil.lerp(
                ColorUtil.argb(Math.round(22.0f * alpha), 255, 255, 255),
                ColorUtil.argb(Math.round(30.0f * alpha), 24, 24, 27),
                m
        );
    }

    public static int dropdownBorder(float alpha) {
        float m = getLightMix();
        return ColorUtil.lerp(
                ColorUtil.argb(Math.round(56.0f * alpha), 255, 255, 255),
                ColorUtil.argb(Math.round(36.0f * alpha), 24, 24, 27),
                m
        );
    }

    public static int dividerColor(float alpha) {
        float m = getLightMix();
        return ColorUtil.lerp(
                ColorUtil.argb(Math.round(22.0f * alpha), 255, 255, 255),
                ColorUtil.argb(Math.round(30.0f * alpha), 24, 24, 27),
                m
        );
    }

    public static int shadowColor(int darkAlpha, float alpha) {
        float m = getLightMix();
        float scaled = darkAlpha * (1.0f - 0.56f * m);
        return ColorUtil.argb(Math.round(scaled * alpha), 0, 0, 0);
    }
}
