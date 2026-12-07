package me.itzmr.nebulavisuals.render.engine2d.screen;

import me.itzmr.nebulavisuals.alt.AltManager;
import me.itzmr.nebulavisuals.config.ClientSettings;
import me.itzmr.nebulavisuals.config.ClientTheme;
import me.itzmr.nebulavisuals.config.LocalizationManager;
import me.itzmr.nebulavisuals.config.ThemeManager;
import me.itzmr.nebulavisuals.render.engine2d.NebulaRenderEngine;
import me.itzmr.nebulavisuals.render.engine2d.animation.Animation;
import me.itzmr.nebulavisuals.render.engine2d.animation.AnimationEngine;
import me.itzmr.nebulavisuals.render.engine2d.animation.Easing;
import me.itzmr.nebulavisuals.render.engine2d.batch.RenderBatch2D;
import me.itzmr.nebulavisuals.render.engine2d.blur.KawaseBlur;
import me.itzmr.nebulavisuals.render.engine2d.font.FontRenderer;
import me.itzmr.nebulavisuals.render.engine2d.util.ColorUtil;
import me.itzmr.nebulavisuals.render.engine2d.util.IconAtlas;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.text.Text;
import org.itzmr.nebulavisuals.client.NebulavisualsClient;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Главное меню Nebula Visuals с GLSL-шейдером звёздного неба и падающих звёзд,
 * английским приветствием с акцентным никнеймом, компактными капсульными кнопками с иконками,
 * адаптацией под Mod Menu и inline-подтверждением выхода прямо на кнопке.
 */
public class NebulaTitleScreen extends NebulaScreen {
    private static final Logger LOGGER = LoggerFactory.getLogger("NebulaTitleScreen");
    private static final long EXIT_CONFIRM_TIMEOUT_MS = 5000L;

    private static final String[][] GREETING_TEMPLATES = {
            {"Good Afternoon, ", "!"},
            {"It's time to play, ", "!"},
            {"Good to see you, ", "!"},
            {"Welcome back, ", "!"},
            {"Ready to play, ", "?"}
    };

    private enum DropdownKind {
        NONE,
        BACKGROUND,
        LANGUAGE,
        THEME
    }

    private static final float CUSTOMIZE_X = 14.0f;
    private static final float CUSTOMIZE_Y = 14.0f;
    private static final float CUSTOMIZE_H = 28.0f;
    private static final float PANEL_W = 228.0f;
    private static final float PANEL_PAD = 14.0f;
    private static final float PANEL_RADIUS = 14.0f;
    private static final float DROPDOWN_H = 26.0f;
    private static final float DROPDOWN_ITEM_H = 24.0f;
    private static final float CHECKBOX_ROW_H = 20.0f;
    private static final float SWATCH_SIZE = 22.0f;
    private static final float SWATCH_GAP = 6.0f;
    private static final float MENU_BTN_H = 26.0f;

    private final Animation fadeAnim = new Animation(0.22f, 0.0f, 1.0f, Easing.EASE_OUT_CUBIC);
    private final float[] buttonHovers = new float[6];
    private final float[] swatchHovers = new float[LocalizationManager.MENU_ACCENT_PRESETS.length];
    private final float[] bgItemHovers = new float[LocalizationManager.TitleShaderPreset.values().length];
    private final float[] langItemHovers = new float[2];
    private final float[] themeItemHovers = new float[2];

    private int greetingIndex = -1;
    private boolean transitionActive = false;
    private Runnable pendingAction = null;

    // Inline-подтверждение выхода прямо на кнопке (таймаут 5 секунд)
    private boolean exitConfirmPending = false;
    private long exitConfirmTimestampMs = 0L;
    private float exitConfirmAnim = 0.0f;

    // Кнопка Customize и выпадающая карточка Main Menu Settings
    private boolean customizeOpen = false;
    private DropdownKind activeDropdown = DropdownKind.NONE;
    private float customizeBtnHover = 0.0f;
    private float customizePanelAnim = 0.0f;
    private float bgBoxHover = 0.0f;
    private float langBoxHover = 0.0f;
    private float themeBoxHover = 0.0f;
    private float adaptBgHover = 0.0f;
    private float adaptBgCheckAnim = 1.0f;
    private float minecraftMenuHover = 0.0f;
    private float dropdownAnim = 0.0f;
    private float lightBgMix = 0.0f;
    private int displayedAccent = NebulaUiHelper.getMenuAccent();
    private int activeBlurTex = 0;

    public NebulaTitleScreen() {
        super(Text.literal("Nebula Visuals"));
        this.enableBackgroundBlur = false;
    }

    @Override
    protected void onInit() {
        ThemeManager.invalidateBlur();
        if (client == null || client.player == null || client.world == null) {
            NebulavisualsClient.onDisconnectOrWorldUnload();
        }
        activeBlurTex = 0;
        AltManager.tryRestoreLastSessionOnBoot();
        if (greetingIndex < 0) {
            greetingIndex = ThreadLocalRandom.current().nextInt(GREETING_TEMPLATES.length);
        }
        transitionActive = false;
        pendingAction = null;
        exitConfirmPending = false;
        exitConfirmTimestampMs = 0L;
        exitConfirmAnim = 0.0f;
        customizeOpen = false;
        activeDropdown = DropdownKind.NONE;
        customizePanelAnim = 0.0f;
        dropdownAnim = 0.0f;
        adaptBgCheckAnim = LocalizationManager.isAdaptMenuBackground() ? 1.0f : 0.0f;
        lightBgMix = LocalizationManager.isLightMenuBackground() ? 1.0f : 0.0f;
        displayedAccent = NebulaUiHelper.getMenuAccent();
        fadeAnim.setDuration(0.22f);
        fadeAnim.reset(0.0f, 1.0f);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        if (!NebulaRenderEngine.isInitialized()) {
            NebulaRenderEngine.init();
        }
        updateViewportMetrics();

        float dt = AnimationEngine.updateDelta();
        onTickAnimations(dt);

        // 1. Полноэкранный космический GLSL-шейдер (до 2D-батча)
        boolean shaderDrawn = NebulaSpaceBackground.draw(client, framebufferWidth, framebufferHeight);

        // Подготавливаем KawaseBlur только пока открыта/затухает карточка Main Menu Settings
        activeBlurTex = customizePanelAnim > 0.005f
                ? NebulaUiHelper.prepareFramebufferBlur(
                        client, NebulaRenderEngine.getBlur(),
                        framebufferWidth, framebufferHeight,
                        customizePanelAnim * Math.clamp(fadeAnim.getValue(), 0.0f, 1.0f)
                )
                : 0;

        float vMouseX = getCursorCanvasX(mouseX);
        float vMouseY = getCursorCanvasY(mouseY);

        RenderBatch2D batch = NebulaRenderEngine.getBatch();
        batch.begin(canvasWidth, canvasHeight, uiScale);
        try {
            if (!shaderDrawn) {
                int topCol = ColorUtil.lerp(0xFF130D24, 0xFFF6F7FB, lightBgMix);
                int botCol = ColorUtil.lerp(0xFF0A0714, 0xFFFFFFFF, lightBgMix);
                batch.drawGradientRoundedRect(
                        0.0f, 0.0f, canvasWidth, canvasHeight, 0.0f,
                        topCol, topCol, botCol, botCol
                );
            }
            onRender(batch, vMouseX, vMouseY, dt);
        } finally {
            batch.end();
        }
    }

    @Override
    protected void onTickAnimations(float dt) {
        fadeAnim.update(dt);
        if (exitConfirmPending && (System.currentTimeMillis() - exitConfirmTimestampMs) > EXIT_CONFIRM_TIMEOUT_MS) {
            exitConfirmPending = false;
        }
        exitConfirmAnim = AnimationEngine.expLerp(exitConfirmAnim, exitConfirmPending ? 1.0f : 0.0f, 14.0f, dt);
        customizePanelAnim = AnimationEngine.expLerp(customizePanelAnim, customizeOpen ? 1.0f : 0.0f, 16.0f, dt);
        dropdownAnim = AnimationEngine.expLerp(dropdownAnim, activeDropdown != DropdownKind.NONE ? 1.0f : 0.0f, 18.0f, dt);
        adaptBgCheckAnim = AnimationEngine.expLerp(
                adaptBgCheckAnim, LocalizationManager.isAdaptMenuBackground() ? 1.0f : 0.0f, 18.0f, dt
        );
        lightBgMix = AnimationEngine.expLerp(
                lightBgMix, LocalizationManager.isLightMenuBackground() ? 1.0f : 0.0f, 10.0f, dt
        );

        float accentLerp = 1.0f - (float) Math.exp(-12.0f * Math.max(0.0f, dt));
        displayedAccent = ColorUtil.lerp(displayedAccent, NebulaUiHelper.getMenuAccent(), accentLerp);

        if (transitionActive && (fadeAnim.isFinished() || fadeAnim.getValue() <= 0.01f)) {
            Runnable action = pendingAction;
            transitionActive = false;
            pendingAction = null;
            if (action != null) {
                action.run();
            }
        }
    }

    @Override
    protected void onRender(RenderBatch2D batch, float mouseX, float mouseY, float dt) {
        float progress = Math.clamp(fadeAnim.getValue(), 0.0f, 1.0f);
        if (progress <= 0.005f) {
            return;
        }

        float scale = 0.97f + 0.03f * progress;
        float cx = canvasWidth * 0.5f;
        float cy = canvasHeight * 0.5f;
        Layout L = computeLayout();
        int accent = displayedAccent;
        boolean pointerCapturedByPanel = customizeOpen && isInsideCustomizeOverlay(mouseX, mouseY);

        // Случайное английское приветствие с акцентным ником по центру над кнопками
        String[] template = GREETING_TEMPLATES[Math.clamp(greetingIndex, 0, GREETING_TEMPLATES.length - 1)];
        String prefix = template[0];
        String nick = resolvePlayerName();
        String suffix = template[1];

        float greetSize = L.compact ? 19.0f : 23.0f;
        float fullW = FontRenderer.getWidth(prefix, greetSize)
                + FontRenderer.getWidth(nick, greetSize)
                + FontRenderer.getWidth(suffix, greetSize);
        float maxGreetW = Math.max(180.0f, canvasWidth - 48.0f);
        if (fullW > maxGreetW && fullW > 1.0f) {
            greetSize = Math.max(13.0f, greetSize * (maxGreetW / fullW));
            fullW = FontRenderer.getWidth(prefix, greetSize)
                    + FontRenderer.getWidth(nick, greetSize)
                    + FontRenderer.getWidth(suffix, greetSize);
        }

        float prefixW = FontRenderer.getWidth(prefix, greetSize);
        float nickW = FontRenderer.getWidth(nick, greetSize);
        float greetX = cx - fullW * 0.5f;
        float greetY = L.greetingY;
        float scaledGreetSize = greetSize * scale;

        int greetTextCol = ColorUtil.withAlpha(ColorUtil.lerp(0xFFFFFFFF, 0xFF18181B, lightBgMix), progress);
        int greetNickCol = ColorUtil.withAlpha(
                ColorUtil.lerp(accent, ThemeManager.accentForText(accent, 1.0f), lightBgMix),
                progress
        );

        FontRenderer.drawText(
                batch, prefix,
                scaleCoord(greetX, cx, scale), scaleCoord(greetY, cy, scale),
                scaledGreetSize, greetTextCol
        );
        FontRenderer.drawText(
                batch, nick,
                scaleCoord(greetX + prefixW, cx, scale), scaleCoord(greetY, cy, scale),
                scaledGreetSize, greetNickCol
        );
        FontRenderer.drawText(
                batch, suffix,
                scaleCoord(greetX + prefixW + nickW, cx, scale), scaleCoord(greetY, cy, scale),
                scaledGreetSize, greetTextCol
        );

        // Ряд 1: Singleplayer | Multiplayer
        float btnMouseX = pointerCapturedByPanel ? -10000.0f : mouseX;
        float btnMouseY = pointerCapturedByPanel ? -10000.0f : mouseY;
        renderCapsuleButton(
                batch, 0,
                L.row1X1, L.row1Y, L.row1W, L.btnH,
                IconAtlas.Icon.PERSON,
                LocalizationManager.tr("title.singleplayer"),
                false, false, cx, cy, scale, progress, accent, btnMouseX, btnMouseY, dt
        );
        renderCapsuleButton(
                batch, 1,
                L.row1X2, L.row1Y, L.row1W, L.btnH,
                IconAtlas.Icon.GROUP,
                LocalizationManager.tr("title.multiplayer"),
                false, false, cx, cy, scale, progress, accent, btnMouseX, btnMouseY, dt
        );

        // Ряд 2: Settings | Accounts | Exit :( / Sure?
        renderCapsuleButton(
                batch, 2,
                L.row2X1, L.row2Y, L.row2W, L.btnH,
                IconAtlas.Icon.SETTINGS,
                LocalizationManager.tr("title.settings"),
                false, true, cx, cy, scale, progress, accent, btnMouseX, btnMouseY, dt
        );
        renderCapsuleButton(
                batch, 3,
                L.row2X2, L.row2Y, L.row2W, L.btnH,
                IconAtlas.Icon.ACCOUNT_CIRCLE,
                LocalizationManager.tr("title.accounts"),
                false, true, cx, cy, scale, progress, accent, btnMouseX, btnMouseY, dt
        );
        String exitLabel = exitConfirmPending
                ? LocalizationManager.tr("title.exit_sure")
                : LocalizationManager.tr("title.exit");
        renderCapsuleButton(
                batch, 4,
                L.row2X3, L.row2Y, L.row2W, L.btnH,
                IconAtlas.Icon.EXIT,
                exitLabel,
                true, true, cx, cy, scale, progress, accent, btnMouseX, btnMouseY, dt
        );

        // Ряд 3 (если установлен ModMenu): Mods
        if (L.hasModMenu) {
            renderCapsuleButton(
                    batch, 5,
                    L.row3X, L.row3Y, L.row3W, L.btnH,
                    IconAtlas.Icon.APPS,
                    LocalizationManager.tr("title.mods"),
                    false, false, cx, cy, scale, progress, accent, btnMouseX, btnMouseY, dt
            );
        }

        renderCustomizeButton(batch, progress, accent, mouseX, mouseY, dt);
        if (customizePanelAnim > 0.005f) {
            renderCustomizePanel(batch, progress, accent, mouseX, mouseY, dt);
        }

        String footer = "NebulaVisuals " + org.itzmr.nebulavisuals.Nebulavisuals.MOD_VERSION;
        int footerRgb = ColorUtil.lerp(0xFFB0ACC6, 0xFF52525B, lightBgMix);
        FontRenderer.drawCenteredText(
                batch, footer,
                cx, canvasHeight - 22.0f,
                10.5f, ColorUtil.withAlpha(footerRgb, (0.43f + 0.19f * lightBgMix) * progress)
        );
    }

    private float[] computeCustomizeButtonBounds() {
        String label = LocalizationManager.tr("title.customize");
        float fontSize = 11.4f;
        float iconSize = 13.0f;
        float padX = 12.0f;
        float iconGap = 6.0f;
        boolean hasIcon = IconAtlas.hasGlyph(IconAtlas.Icon.PALETTE);
        float textW = FontRenderer.getWidth(label, fontSize);
        float w = padX * 2.0f + textW + (hasIcon ? (iconSize + iconGap) : 0.0f);
        return new float[]{CUSTOMIZE_X, CUSTOMIZE_Y, Math.max(96.0f, w), CUSTOMIZE_H};
    }

    private CustomizeLayout computeCustomizeLayout() {
        boolean tight = canvasHeight < 410.0f;
        float panelPad = tight ? 10.0f : PANEL_PAD;
        float dropH = tight ? 22.0f : DROPDOWN_H;
        float checkH = tight ? 18.0f : CHECKBOX_ROW_H;
        float swatchSize = tight ? 20.0f : SWATCH_SIZE;
        float menuBtnH = tight ? 23.0f : MENU_BTN_H;
        float labelH = tight ? 13.0f : 15.0f;
        float gapMajor = tight ? 7.0f : 11.0f;
        float gapMinor = tight ? 6.0f : 9.0f;

        float cardX = CUSTOMIZE_X;
        float cardY = CUSTOMIZE_Y + CUSTOMIZE_H + 8.0f;
        float desiredPanelW = canvasWidth < 900.0f ? 206.0f : PANEL_W;
        float cardW = Math.min(desiredPanelW, Math.max(196.0f, canvasWidth - CUSTOMIZE_X * 2.0f));
        float innerX = cardX + panelPad;
        float innerW = cardW - panelPad * 2.0f;

        float headerY = cardY + panelPad;
        float dividerY = headerY + (tight ? 18.0f : 21.0f);

        float bgLabelY = dividerY + (tight ? 7.0f : 10.0f);
        float bgBoxY = bgLabelY + labelH;

        float langLabelY = bgBoxY + dropH + gapMajor;
        float langBoxY = langLabelY + labelH;

        float themeLabelY = langBoxY + dropH + gapMajor;
        float themeBoxY = themeLabelY + labelH;

        float adaptRowY = themeBoxY + dropH + gapMinor;

        float accentLabelY = adaptRowY + checkH + gapMinor;
        float swatchY = accentLabelY + labelH;

        float menuBtnDividerY = swatchY + swatchSize + (tight ? 7.0f : 10.0f);
        float minecraftMenuBtnY = menuBtnDividerY + (tight ? 6.0f : 9.0f);
        float cardH = (minecraftMenuBtnY + menuBtnH + panelPad) - cardY;

        return new CustomizeLayout(
                cardX, cardY, cardW, cardH,
                innerX, innerW,
                dropH, checkH, swatchSize, menuBtnH,
                headerY, dividerY,
                bgLabelY, bgBoxY,
                langLabelY, langBoxY,
                themeLabelY, themeBoxY,
                adaptRowY,
                accentLabelY, swatchY,
                menuBtnDividerY, minecraftMenuBtnY
        );
    }

    private float[] computeDropdownBounds(CustomizeLayout C, DropdownKind kind) {
        if (kind == DropdownKind.NONE) {
            return new float[]{0, 0, 0, 0};
        }
        int itemCount = kind == DropdownKind.BACKGROUND
                ? LocalizationManager.TitleShaderPreset.values().length
                : 2;
        float boxY = switch (kind) {
            case BACKGROUND -> C.bgBoxY;
            case LANGUAGE -> C.langBoxY;
            case THEME -> C.themeBoxY;
            default -> 0.0f;
        };
        float dropH = itemCount * DROPDOWN_ITEM_H + 8.0f;
        float dropY = boxY + C.dropH + 4.0f;
        if (dropY + dropH > canvasHeight - 14.0f) {
            dropY = Math.max(12.0f, Math.min(boxY - dropH - 4.0f, canvasHeight - dropH - 14.0f));
        }
        return new float[]{C.innerX, dropY, C.innerW, dropH};
    }

    private boolean isInsideCustomizeOverlay(float mx, float my) {
        float[] trigger = computeCustomizeButtonBounds();
        if (isInside(mx, my, trigger[0], trigger[1], trigger[2], trigger[3])) {
            return true;
        }
        CustomizeLayout C = computeCustomizeLayout();
        if (isInside(mx, my, C.cardX, C.cardY, C.cardW, C.cardH)) {
            return true;
        }
        if (activeDropdown != DropdownKind.NONE) {
            float[] drop = computeDropdownBounds(C, activeDropdown);
            return isInside(mx, my, drop[0], drop[1], drop[2], drop[3]);
        }
        return false;
    }

    private void renderCustomizeButton(RenderBatch2D batch, float alpha, int accent,
                                       float mouseX, float mouseY, float dt) {
        float[] b = computeCustomizeButtonBounds();
        float x = b[0];
        float y = b[1];
        float w = b[2];
        float h = b[3];
        float radius = h * 0.5f;

        boolean hovered = !transitionActive && isInside(mouseX, mouseY, x, y, w, h);
        customizeBtnHover = AnimationEngine.expLerp(customizeBtnHover, hovered ? 1.0f : 0.0f, 16.0f, dt);
        float activeFactor = Math.max(customizeBtnHover, customizeOpen ? 0.80f : 0.0f);

        if (activeFactor > 0.04f) {
            batch.drawShadow(
                    x, y, w, h, radius, 12.0f,
                    ColorUtil.withAlpha(accent, 0.22f * activeFactor * alpha)
            );
        }

        int fill = ThemeManager.capsuleBg(true, activeFactor, alpha);
        int border = ThemeManager.capsuleBorder(true, activeFactor, accent, alpha);
        batch.drawRoundedRectWithOutline(x, y, w, h, radius, fill, 1.0f, border);

        String label = LocalizationManager.tr("title.customize");
        float fontSize = 11.4f;
        float iconSize = 13.0f;
        float iconGap = 6.0f;
        boolean hasIcon = IconAtlas.hasGlyph(IconAtlas.Icon.PALETTE);
        float textW = FontRenderer.getWidth(label, fontSize);
        float contentW = textW + (hasIcon ? (iconSize + iconGap) : 0.0f);
        float startX = x + (w - contentW) * 0.5f;
        float textY = y + Math.max(1.0f, (h - FontRenderer.getHeight(fontSize)) * 0.5f);
        int fgCol = ThemeManager.capsuleText(true, activeFactor, alpha);

        if (hasIcon) {
            IconAtlas.drawIcon(
                    batch, IconAtlas.Icon.PALETTE,
                    startX + iconSize * 0.5f, y + h * 0.5f,
                    iconSize, fgCol
            );
            FontRenderer.drawText(batch, label, startX + iconSize + iconGap, textY, fontSize, fgCol);
        } else {
            FontRenderer.drawCenteredText(batch, label, x + w * 0.5f, textY, fontSize, fgCol);
        }
    }

    private void renderCustomizePanel(RenderBatch2D batch, float screenAlpha, int accent,
                                      float mouseX, float mouseY, float dt) {
        float panelProgress = Math.clamp(customizePanelAnim, 0.0f, 1.0f);
        float alpha = panelProgress * screenAlpha;
        if (alpha <= 0.005f) {
            return;
        }

        CustomizeLayout C = computeCustomizeLayout();
        float pScale = 0.95f + 0.05f * panelProgress;
        float anchorX = C.cardX + C.cardW * 0.5f;
        float anchorY = C.cardY;

        KawaseBlur blur = NebulaRenderEngine.getBlur();
        NebulaUiHelper.drawGlassPanel(
                batch, blur, activeBlurTex,
                C.cardX, C.cardY, C.cardW, C.cardH, PANEL_RADIUS,
                anchorX, anchorY, pScale, alpha, canvasWidth, canvasHeight
        );

        // Заголовок карточки
        FontRenderer.drawText(
                batch, LocalizationManager.tr("title.customize.header"),
                scaleCoord(C.innerX, anchorX, pScale),
                scaleCoord(C.headerY, anchorY, pScale),
                12.8f * pScale,
                ThemeManager.textPrimary(alpha)
        );
        batch.drawRect(
                scaleCoord(C.innerX, anchorX, pScale),
                scaleCoord(C.dividerY, anchorY, pScale),
                C.innerW * pScale, 1.0f,
                ThemeManager.dividerColor(alpha)
        );

        // Пункт 1: Background
        boolean overDropdownOverlay = activeDropdown != DropdownKind.NONE
                && isInside(mouseX, mouseY,
                computeDropdownBounds(C, activeDropdown)[0],
                computeDropdownBounds(C, activeDropdown)[1],
                computeDropdownBounds(C, activeDropdown)[2],
                computeDropdownBounds(C, activeDropdown)[3]);

        FontRenderer.drawText(
                batch, LocalizationManager.tr("title.customize.background"),
                scaleCoord(C.innerX, anchorX, pScale),
                scaleCoord(C.bgLabelY, anchorY, pScale),
                10.5f * pScale,
                ThemeManager.textMuted(alpha)
        );
        boolean overBgBox = !overDropdownOverlay && customizeOpen
                && isInside(mouseX, mouseY, C.innerX, C.bgBoxY, C.innerW, C.dropH);
        bgBoxHover = AnimationEngine.expLerp(bgBoxHover, (overBgBox || activeDropdown == DropdownKind.BACKGROUND) ? 1.0f : 0.0f, 16.0f, dt);
        renderDropdownTriggerBox(
                batch,
                C.innerX, C.bgBoxY, C.innerW, C.dropH,
                LocalizationManager.getTitleShaderPreset().displayName,
                activeDropdown == DropdownKind.BACKGROUND,
                bgBoxHover, accent, anchorX, anchorY, pScale, alpha
        );

        // Пункт 2: Language
        FontRenderer.drawText(
                batch, LocalizationManager.tr("title.customize.language"),
                scaleCoord(C.innerX, anchorX, pScale),
                scaleCoord(C.langLabelY, anchorY, pScale),
                10.5f * pScale,
                ThemeManager.textMuted(alpha)
        );
        boolean overLangBox = !overDropdownOverlay && customizeOpen
                && isInside(mouseX, mouseY, C.innerX, C.langBoxY, C.innerW, C.dropH);
        langBoxHover = AnimationEngine.expLerp(langBoxHover, (overLangBox || activeDropdown == DropdownKind.LANGUAGE) ? 1.0f : 0.0f, 16.0f, dt);
        renderDropdownTriggerBox(
                batch,
                C.innerX, C.langBoxY, C.innerW, C.dropH,
                LocalizationManager.isRussian() ? "Русский" : "English",
                activeDropdown == DropdownKind.LANGUAGE,
                langBoxHover, accent, anchorX, anchorY, pScale, alpha
        );

        // Пункт 3: Theme (Dark / Light)
        FontRenderer.drawText(
                batch, LocalizationManager.tr("title.customize.theme"),
                scaleCoord(C.innerX, anchorX, pScale),
                scaleCoord(C.themeLabelY, anchorY, pScale),
                10.5f * pScale,
                ThemeManager.textMuted(alpha)
        );
        boolean overThemeBox = !overDropdownOverlay && customizeOpen
                && isInside(mouseX, mouseY, C.innerX, C.themeBoxY, C.innerW, C.dropH);
        themeBoxHover = AnimationEngine.expLerp(themeBoxHover, (overThemeBox || activeDropdown == DropdownKind.THEME) ? 1.0f : 0.0f, 16.0f, dt);
        renderDropdownTriggerBox(
                batch,
                C.innerX, C.themeBoxY, C.innerW, C.dropH,
                ThemeManager.getTheme().displayName,
                activeDropdown == DropdownKind.THEME,
                themeBoxHover, accent, anchorX, anchorY, pScale, alpha
        );

        // Галочка под Theme: Adapt Background / Фон под тему
        boolean overAdaptBg = !overDropdownOverlay && customizeOpen
                && isInside(mouseX, mouseY, C.innerX, C.adaptRowY, C.innerW, C.checkH);
        adaptBgHover = AnimationEngine.expLerp(adaptBgHover, overAdaptBg ? 1.0f : 0.0f, 16.0f, dt);
        renderAdaptBackgroundCheckbox(batch, C, accent, anchorX, anchorY, pScale, alpha);

        // Пункт 4: Menu Accent (строго 4 скруглённых квадрата)
        FontRenderer.drawText(
                batch, LocalizationManager.tr("title.customize.accent"),
                scaleCoord(C.innerX, anchorX, pScale),
                scaleCoord(C.accentLabelY, anchorY, pScale),
                10.5f * pScale,
                ThemeManager.textMuted(alpha)
        );
        int selectedAccent = LocalizationManager.getMenuAccentColor();
        int[] presets = LocalizationManager.MENU_ACCENT_PRESETS;
        for (int i = 0; i < presets.length; i++) {
            float sx = C.innerX + i * (C.swatchSize + SWATCH_GAP);
            float sy = C.swatchY;
            boolean hovered = !overDropdownOverlay && customizeOpen && isInside(mouseX, mouseY, sx, sy, C.swatchSize, C.swatchSize);
            swatchHovers[i] = AnimationEngine.expLerp(swatchHovers[i], hovered ? 1.0f : 0.0f, 16.0f, dt);

            boolean selected = (presets[i] == selectedAccent);
            float dsx = scaleCoord(sx, anchorX, pScale);
            float dsy = scaleCoord(sy, anchorY, pScale);
            float ds = C.swatchSize * pScale;
            float dr = 6.0f * pScale;

            if (selected || swatchHovers[i] > 0.05f) {
                batch.drawShadow(
                        dsx, dsy, ds, ds, dr, 8.0f * pScale,
                        ColorUtil.withAlpha(presets[i], (selected ? 0.36f : 0.22f * swatchHovers[i]) * alpha)
                );
            }

            int swatchFill = ColorUtil.withAlpha(
                    ColorUtil.lerp(presets[i], 0xFFFFFFFF, 0.14f * swatchHovers[i]),
                    alpha
            );
            int swatchBorder = selected
                    ? ThemeManager.textPrimary(alpha)
                    : ColorUtil.lerp(ThemeManager.subtleBorder(alpha), ThemeManager.textSecondary(alpha), swatchHovers[i]);
            float borderW = (selected ? 1.5f : 1.0f) * pScale;
            batch.drawRoundedRectWithOutline(dsx, dsy, ds, ds, dr, swatchFill, borderW, swatchBorder);
        }

        // Тонкий разделитель и кнопка переключения в ванильное меню Minecraft
        batch.drawRect(
                scaleCoord(C.innerX, anchorX, pScale),
                scaleCoord(C.menuBtnDividerY, anchorY, pScale),
                C.innerW * pScale, 1.0f,
                ThemeManager.dividerColor(alpha)
        );
        boolean overMenuBtn = !overDropdownOverlay && customizeOpen
                && isInside(mouseX, mouseY, C.innerX, C.minecraftMenuBtnY, C.innerW, C.menuBtnH);
        minecraftMenuHover = AnimationEngine.expLerp(minecraftMenuHover, overMenuBtn ? 1.0f : 0.0f, 16.0f, dt);
        float mbx = scaleCoord(C.innerX, anchorX, pScale);
        float mby = scaleCoord(C.minecraftMenuBtnY, anchorY, pScale);
        float mbw = C.innerW * pScale;
        float mbh = C.menuBtnH * pScale;
        float mbr = mbh * 0.5f;
        if (minecraftMenuHover > 0.04f) {
            batch.drawShadow(mbx, mby, mbw, mbh, mbr, 10.0f * pScale,
                    ColorUtil.withAlpha(accent, 0.20f * minecraftMenuHover * alpha));
        }
        batch.drawRoundedRectWithOutline(
                mbx, mby, mbw, mbh, mbr,
                ThemeManager.capsuleBg(true, minecraftMenuHover, alpha),
                1.0f * pScale,
                ThemeManager.capsuleBorder(true, minecraftMenuHover, accent, alpha)
        );
        String mcMenuLabel = LocalizationManager.tr("title.customize.minecraft_menu");
        float mcFontSize = 10.8f * pScale;
        float maxMcTextW = Math.max(20.0f, mbw - 16.0f * pScale);
        float rawMcTextW = FontRenderer.getWidth(mcMenuLabel, mcFontSize);
        if (rawMcTextW > maxMcTextW && rawMcTextW > 1.0f) {
            mcFontSize = Math.max(8.0f * pScale, mcFontSize * (maxMcTextW / rawMcTextW));
        }
        float mcTextY = mby + Math.max(1.0f, (mbh - FontRenderer.getHeight(mcFontSize)) * 0.5f);
        FontRenderer.drawCenteredText(
                batch,
                mcMenuLabel,
                mbx + mbw * 0.5f,
                mcTextY,
                mcFontSize,
                ThemeManager.capsuleText(true, minecraftMenuHover, alpha)
        );

        // Выпадающий список (поверх содержимого карточки)
        if (activeDropdown != DropdownKind.NONE && dropdownAnim > 0.02f) {
            renderActiveDropdownMenu(batch, C, activeDropdown, accent, mouseX, mouseY, anchorX, anchorY, pScale, alpha * dropdownAnim, dt);
        }
    }

    private void renderAdaptBackgroundCheckbox(RenderBatch2D batch, CustomizeLayout C, int accent,
                                             float anchorX, float anchorY, float scale, float alpha) {
        float boxSize = C.checkH <= 18.5f ? 13.0f : 14.0f;
        float bx = scaleCoord(C.innerX, anchorX, scale);
        float by = scaleCoord(C.adaptRowY + (C.checkH - boxSize) * 0.5f, anchorY, scale);
        float bs = boxSize * scale;
        float br = 4.2f * scale;

        float checkT = Math.clamp(adaptBgCheckAnim, 0.0f, 1.0f);
        int offFill = ThemeManager.controlFill(adaptBgHover, alpha);
        int onFill = ColorUtil.withAlpha(ColorUtil.lerp(accent, 0xFFFFFFFF, 0.14f * adaptBgHover), alpha);
        int fill = ColorUtil.lerp(offFill, onFill, checkT);

        int offBorder = ColorUtil.lerp(
                ThemeManager.subtleBorder(alpha),
                ColorUtil.withAlpha(accent, 0.65f * alpha),
                adaptBgHover
        );
        int onBorder = ColorUtil.withAlpha(accent, 0.92f * alpha);
        int border = ColorUtil.lerp(offBorder, onBorder, checkT);

        batch.drawRoundedRectWithOutline(bx, by, bs, bs, br, fill, 1.0f * scale, border);

        if (checkT > 0.08f && IconAtlas.hasGlyph(IconAtlas.Icon.CHECK)) {
            IconAtlas.drawIcon(
                    batch, IconAtlas.Icon.CHECK,
                    bx + bs * 0.5f, by + bs * 0.5f,
                    9.5f * scale * (0.75f + 0.25f * checkT),
                    ColorUtil.withAlpha(0xFFFFFFFF, checkT * alpha)
            );
        }

        float fontSize = 10.6f * scale;
        float textX = bx + bs + 8.0f * scale;
        float textY = scaleCoord(C.adaptRowY, anchorY, scale)
                + Math.max(1.0f, (C.checkH * scale - FontRenderer.getHeight(fontSize)) * 0.5f);
        int textCol = ColorUtil.lerp(ThemeManager.textSecondary(alpha), ThemeManager.textPrimary(alpha), Math.max(adaptBgHover, checkT * 0.55f));
        FontRenderer.drawText(batch, LocalizationManager.tr("title.customize.adapt_bg"), textX, textY, fontSize, textCol);
    }

    private void renderDropdownTriggerBox(RenderBatch2D batch,
                                          float x, float y, float w, float h,
                                          String valueLabel, boolean open, float hoverAnim,
                                          int accent, float anchorX, float anchorY, float scale, float alpha) {
        float sx = scaleCoord(x, anchorX, scale);
        float sy = scaleCoord(y, anchorY, scale);
        float sw = w * scale;
        float sh = h * scale;
        float r = 8.0f * scale;

        int fill = ThemeManager.controlFill(hoverAnim, alpha);
        int border = open
                ? ColorUtil.withAlpha(accent, 0.85f * alpha)
                : ColorUtil.lerp(
                        ThemeManager.subtleBorder(alpha),
                        ColorUtil.withAlpha(accent, 0.65f * alpha),
                        hoverAnim
                );
        batch.drawRoundedRectWithOutline(sx, sy, sw, sh, r, fill, 1.0f * scale, border);

        float fontSize = 11.2f * scale;
        float textY = sy + Math.max(1.0f, (sh - FontRenderer.getHeight(fontSize)) * 0.5f);
        FontRenderer.drawText(
                batch, valueLabel,
                sx + 10.0f * scale, textY, fontSize,
                ThemeManager.textPrimary(alpha)
        );

        IconAtlas.Icon chevron = open ? IconAtlas.Icon.CHEVRON_UP : IconAtlas.Icon.CHEVRON_DOWN;
        if (IconAtlas.hasGlyph(chevron)) {
            IconAtlas.drawIcon(
                    batch, chevron,
                    sx + sw - 13.0f * scale, sy + sh * 0.5f,
                    12.0f * scale,
                    open ? ThemeManager.accentForText(accent, alpha) : ThemeManager.textMuted(alpha)
            );
        }
    }

    private void renderActiveDropdownMenu(RenderBatch2D batch, CustomizeLayout C, DropdownKind kind,
                                          int accent, float mouseX, float mouseY,
                                          float anchorX, float anchorY, float scale, float alpha, float dt) {
        float[] d = computeDropdownBounds(C, kind);
        float dx = scaleCoord(d[0], anchorX, scale);
        float dy = scaleCoord(d[1], anchorY, scale);
        float dw = d[2] * scale;
        float dh = d[3] * scale;
        float r = 9.0f * scale;

        batch.drawShadow(dx, dy, dw, dh, r, 16.0f * scale, ThemeManager.shadowColor(175, alpha));
        batch.drawRoundedRectWithOutline(
                dx, dy, dw, dh, r,
                ThemeManager.dropdownBg(ClientSettings.getUiOpacity(), alpha),
                1.0f * scale,
                ThemeManager.dropdownBorder(alpha)
        );

        if (kind == DropdownKind.BACKGROUND) {
            LocalizationManager.TitleShaderPreset[] presets = LocalizationManager.TitleShaderPreset.values();
            LocalizationManager.TitleShaderPreset current = LocalizationManager.getTitleShaderPreset();
            for (int i = 0; i < presets.length; i++) {
                float iy = d[1] + 4.0f + i * DROPDOWN_ITEM_H;
                boolean hovered = isInside(mouseX, mouseY, d[0] + 4.0f, iy, d[2] - 8.0f, DROPDOWN_ITEM_H);
                bgItemHovers[i] = AnimationEngine.expLerp(bgItemHovers[i], hovered ? 1.0f : 0.0f, 18.0f, dt);
                renderDropdownRow(
                        batch, d[0] + 4.0f, iy, d[2] - 8.0f, DROPDOWN_ITEM_H,
                        presets[i].displayName, presets[i] == current,
                        bgItemHovers[i], accent, anchorX, anchorY, scale, alpha
                );
            }
        } else if (kind == DropdownKind.LANGUAGE) {
            String[] labels = {"English", "Русский"};
            boolean isRu = LocalizationManager.isRussian();
            boolean[] active = {!isRu, isRu};
            for (int i = 0; i < 2; i++) {
                float iy = d[1] + 4.0f + i * DROPDOWN_ITEM_H;
                boolean hovered = isInside(mouseX, mouseY, d[0] + 4.0f, iy, d[2] - 8.0f, DROPDOWN_ITEM_H);
                langItemHovers[i] = AnimationEngine.expLerp(langItemHovers[i], hovered ? 1.0f : 0.0f, 18.0f, dt);
                renderDropdownRow(
                        batch, d[0] + 4.0f, iy, d[2] - 8.0f, DROPDOWN_ITEM_H,
                        labels[i], active[i],
                        langItemHovers[i], accent, anchorX, anchorY, scale, alpha
                );
            }
        } else if (kind == DropdownKind.THEME) {
            ClientTheme[] themes = ClientTheme.values();
            ClientTheme currentTheme = ThemeManager.getTheme();
            for (int i = 0; i < themes.length; i++) {
                float iy = d[1] + 4.0f + i * DROPDOWN_ITEM_H;
                boolean hovered = isInside(mouseX, mouseY, d[0] + 4.0f, iy, d[2] - 8.0f, DROPDOWN_ITEM_H);
                themeItemHovers[i] = AnimationEngine.expLerp(themeItemHovers[i], hovered ? 1.0f : 0.0f, 18.0f, dt);
                renderDropdownRow(
                        batch, d[0] + 4.0f, iy, d[2] - 8.0f, DROPDOWN_ITEM_H,
                        themes[i].displayName, themes[i] == currentTheme,
                        themeItemHovers[i], accent, anchorX, anchorY, scale, alpha
                );
            }
        }
    }

    private void renderDropdownRow(RenderBatch2D batch, float x, float y, float w, float h,
                                   String label, boolean selected, float hoverAnim,
                                   int accent, float anchorX, float anchorY, float scale, float alpha) {
        float sx = scaleCoord(x, anchorX, scale);
        float sy = scaleCoord(y, anchorY, scale);
        float sw = w * scale;
        float sh = h * scale;

        if (selected || hoverAnim > 0.02f) {
            int rowBg = selected
                    ? ColorUtil.withAlpha(accent, (0.20f + 0.08f * hoverAnim) * alpha)
                    : ThemeManager.dropdownRowHoverBg(hoverAnim, alpha);
            batch.drawRoundedRect(sx, sy, sw, sh, 6.0f * scale, rowBg);
        }

        float fontSize = 11.0f * scale;
        float textY = sy + Math.max(1.0f, (sh - FontRenderer.getHeight(fontSize)) * 0.5f);
        int textCol = selected
                ? (ThemeManager.isLight() ? ThemeManager.accentForText(accent, alpha) : ThemeManager.textPrimary(alpha))
                : ColorUtil.lerp(ThemeManager.textSecondary(alpha), ThemeManager.textPrimary(alpha), hoverAnim);
        FontRenderer.drawText(batch, label, sx + 9.0f * scale, textY, fontSize, textCol);

        if (selected && IconAtlas.hasGlyph(IconAtlas.Icon.CHECK)) {
            IconAtlas.drawIcon(
                    batch, IconAtlas.Icon.CHECK,
                    sx + sw - 12.0f * scale, sy + sh * 0.5f,
                    11.0f * scale,
                    ThemeManager.accentForText(accent, alpha)
            );
        }
    }

    private void renderCapsuleButton(RenderBatch2D batch,
                                     int index,
                                     float x,
                                     float y,
                                     float w,
                                     float h,
                                     IconAtlas.Icon icon,
                                     String label,
                                     boolean isExit,
                                     boolean secondaryRow,
                                     float cx,
                                     float cy,
                                     float scale,
                                     float alpha,
                                     int accent,
                                     float mouseX,
                                     float mouseY,
                                     float dt) {
        boolean hovered = !transitionActive && isInside(mouseX, mouseY, x, y, w, h);
        buttonHovers[index] = AnimationEngine.expLerp(buttonHovers[index], hovered ? 1.0f : 0.0f, 16.0f, dt);
        float hAnim = buttonHovers[index];
        float confirmBoost = isExit ? exitConfirmAnim : 0.0f;

        float sx = scaleCoord(x, cx, scale);
        float sy = scaleCoord(y, cy, scale);
        float sw = w * scale;
        float sh = h * scale;
        float radius = sh * 0.5f;

        float glowStrength = isExit ? Math.max(hAnim, confirmBoost * 0.85f) : hAnim;
        if (glowStrength > 0.04f) {
            int glowColor = isExit ? 0xFFD95353 : accent;
            batch.drawShadow(
                    sx, sy, sw, sh, radius, 14.0f * scale,
                    ColorUtil.withAlpha(glowColor, 0.22f * glowStrength * alpha)
            );
        }

        int fillColor = isExit
                ? ThemeManager.exitCapsuleBg(hAnim, confirmBoost, alpha)
                : ThemeManager.capsuleBg(true, hAnim, alpha);
        int borderColor = isExit
                ? ThemeManager.exitCapsuleBorder(hAnim, confirmBoost, alpha)
                : ThemeManager.capsuleBorder(true, hAnim, accent, alpha);

        batch.drawRoundedRectWithOutline(
                sx, sy, sw, sh, radius,
                fillColor, 1.0f * scale, borderColor
        );

        boolean drawIcon = IconAtlas.hasGlyph(icon);
        float iconSize = secondaryRow ? 13.5f : 14.5f;
        float iconGap = 6.5f;
        float baseFontSize = secondaryRow ? 12.2f : 13.4f;

        float reservedIconW = drawIcon ? (iconSize + iconGap) : 0.0f;
        float maxLabelW = Math.max(20.0f, w - 18.0f - reservedIconW);
        float measured = FontRenderer.getWidth(label, baseFontSize);
        if (measured > maxLabelW && measured > 1.0f) {
            baseFontSize = Math.max(9.0f, baseFontSize * (maxLabelW / measured));
            measured = FontRenderer.getWidth(label, baseFontSize);
        }

        float scaledFont = baseFontSize * scale;
        float textY = sy + Math.max(1.0f, (sh - FontRenderer.getHeight(scaledFont)) * 0.5f);
        int textColor = isExit
                ? ThemeManager.exitCapsuleText(hAnim, confirmBoost, alpha)
                : ThemeManager.capsuleText(true, hAnim, alpha);

        if (drawIcon) {
            float pairW = iconSize + iconGap + measured;
            float startX = (w - pairW) * 0.5f;
            float iconCenterX = sx + (startX + iconSize * 0.5f) * scale;
            float iconCenterY = sy + sh * 0.5f;
            IconAtlas.drawIcon(batch, icon, iconCenterX, iconCenterY, iconSize * scale, textColor);
            FontRenderer.drawText(
                    batch, label,
                    sx + (startX + iconSize + iconGap) * scale, textY,
                    scaledFont, textColor
            );
        } else {
            FontRenderer.drawCenteredText(batch, label, sx + sw * 0.5f, textY, scaledFont, textColor);
        }
    }

    @Override
    protected boolean onMouseClicked(float mouseX, float mouseY, int button) {
        if (button != 0) {
            return false;
        }

        if (transitionActive) {
            if (pendingAction != null) {
                Runnable action = pendingAction;
                transitionActive = false;
                pendingAction = null;
                action.run();
            }
            return true;
        }

        float[] customizeBtn = computeCustomizeButtonBounds();
        if (isInside(mouseX, mouseY, customizeBtn[0], customizeBtn[1], customizeBtn[2], customizeBtn[3])) {
            playButtonSound();
            customizeOpen = !customizeOpen;
            activeDropdown = DropdownKind.NONE;
            exitConfirmPending = false;
            return true;
        }

        if (customizeOpen) {
            CustomizeLayout C = computeCustomizeLayout();
            if (activeDropdown != DropdownKind.NONE) {
                float[] drop = computeDropdownBounds(C, activeDropdown);
                if (isInside(mouseX, mouseY, drop[0], drop[1], drop[2], drop[3])) {
                    if (activeDropdown == DropdownKind.BACKGROUND) {
                        LocalizationManager.TitleShaderPreset[] presets = LocalizationManager.TitleShaderPreset.values();
                        for (int i = 0; i < presets.length; i++) {
                            float iy = drop[1] + 4.0f + i * DROPDOWN_ITEM_H;
                            if (isInside(mouseX, mouseY, drop[0] + 4.0f, iy, drop[2] - 8.0f, DROPDOWN_ITEM_H)) {
                                playButtonSound();
                                LocalizationManager.setTitleShaderPreset(presets[i]);
                                activeDropdown = DropdownKind.NONE;
                                return true;
                            }
                        }
                    } else if (activeDropdown == DropdownKind.LANGUAGE) {
                        for (int i = 0; i < 2; i++) {
                            float iy = drop[1] + 4.0f + i * DROPDOWN_ITEM_H;
                            if (isInside(mouseX, mouseY, drop[0] + 4.0f, iy, drop[2] - 8.0f, DROPDOWN_ITEM_H)) {
                                playButtonSound();
                                LocalizationManager.setLanguageMode(i == 0
                                        ? LocalizationManager.LanguageMode.EN
                                        : LocalizationManager.LanguageMode.RU);
                                activeDropdown = DropdownKind.NONE;
                                return true;
                            }
                        }
                    } else if (activeDropdown == DropdownKind.THEME) {
                        ClientTheme[] themes = ClientTheme.values();
                        for (int i = 0; i < themes.length; i++) {
                            float iy = drop[1] + 4.0f + i * DROPDOWN_ITEM_H;
                            if (isInside(mouseX, mouseY, drop[0] + 4.0f, iy, drop[2] - 8.0f, DROPDOWN_ITEM_H)) {
                                playButtonSound();
                                ThemeManager.setTheme(themes[i]);
                                activeDropdown = DropdownKind.NONE;
                                return true;
                            }
                        }
                    }
                    return true;
                }
            }

            if (isInside(mouseX, mouseY, C.innerX, C.bgBoxY, C.innerW, C.dropH)) {
                playButtonSound();
                activeDropdown = (activeDropdown == DropdownKind.BACKGROUND)
                        ? DropdownKind.NONE
                        : DropdownKind.BACKGROUND;
                return true;
            }
            if (isInside(mouseX, mouseY, C.innerX, C.langBoxY, C.innerW, C.dropH)) {
                playButtonSound();
                activeDropdown = (activeDropdown == DropdownKind.LANGUAGE)
                        ? DropdownKind.NONE
                        : DropdownKind.LANGUAGE;
                return true;
            }
            if (isInside(mouseX, mouseY, C.innerX, C.themeBoxY, C.innerW, C.dropH)) {
                playButtonSound();
                activeDropdown = (activeDropdown == DropdownKind.THEME)
                        ? DropdownKind.NONE
                        : DropdownKind.THEME;
                return true;
            }
            if (isInside(mouseX, mouseY, C.innerX, C.adaptRowY, C.innerW, C.checkH)) {
                playButtonSound();
                LocalizationManager.setAdaptMenuBackground(!LocalizationManager.isAdaptMenuBackground());
                ThemeManager.invalidateBlur();
                activeDropdown = DropdownKind.NONE;
                return true;
            }
            int[] accentPresets = LocalizationManager.MENU_ACCENT_PRESETS;
            for (int i = 0; i < accentPresets.length; i++) {
                float sx = C.innerX + i * (C.swatchSize + SWATCH_GAP);
                if (isInside(mouseX, mouseY, sx, C.swatchY, C.swatchSize, C.swatchSize)) {
                    playButtonSound();
                    LocalizationManager.setMenuAccentColor(accentPresets[i]);
                    activeDropdown = DropdownKind.NONE;
                    return true;
                }
            }
            if (isInside(mouseX, mouseY, C.innerX, C.minecraftMenuBtnY, C.innerW, C.menuBtnH)) {
                playButtonSound();
                activeDropdown = DropdownKind.NONE;
                customizeOpen = false;
                LocalizationManager.setVanillaMenu(true);
                if (client != null) {
                    client.setScreen(new net.minecraft.client.gui.screen.TitleScreen());
                }
                return true;
            }
            if (isInside(mouseX, mouseY, C.cardX, C.cardY, C.cardW, C.cardH)) {
                activeDropdown = DropdownKind.NONE;
                return true;
            }

            // Клик мимо карточки плавно закрывает Main Menu Settings
            customizeOpen = false;
            activeDropdown = DropdownKind.NONE;
            return true;
        }

        Layout L = computeLayout();
        if (isInside(mouseX, mouseY, L.row1X1, L.row1Y, L.row1W, L.btnH)) {
            exitConfirmPending = false;
            triggerAction(() -> navigateTo(new SelectWorldScreen(this)));
            return true;
        }
        if (isInside(mouseX, mouseY, L.row1X2, L.row1Y, L.row1W, L.btnH)) {
            exitConfirmPending = false;
            triggerAction(() -> navigateTo(new MultiplayerScreen(this)));
            return true;
        }
        if (isInside(mouseX, mouseY, L.row2X1, L.row2Y, L.row2W, L.btnH)) {
            exitConfirmPending = false;
            triggerAction(() -> {
                if (client != null) {
                    navigateTo(new OptionsScreen(this, client.options));
                }
            });
            return true;
        }
        if (isInside(mouseX, mouseY, L.row2X2, L.row2Y, L.row2W, L.btnH)) {
            exitConfirmPending = false;
            triggerAction(() -> navigateTo(new AccountsScreen(this)));
            return true;
        }
        if (isInside(mouseX, mouseY, L.row2X3, L.row2Y, L.row2W, L.btnH)) {
            long now = System.currentTimeMillis();
            if (exitConfirmPending && (now - exitConfirmTimestampMs) <= EXIT_CONFIRM_TIMEOUT_MS) {
                exitConfirmPending = false;
                triggerAction(() -> {
                    if (client != null) {
                        client.scheduleStop();
                    }
                });
            } else {
                playButtonSound();
                exitConfirmPending = true;
                exitConfirmTimestampMs = now;
            }
            return true;
        }
        if (L.hasModMenu && isInside(mouseX, mouseY, L.row3X, L.row3Y, L.row3W, L.btnH)) {
            exitConfirmPending = false;
            triggerAction(() -> {
                Screen modMenuScreen = createModMenuScreen();
                if (modMenuScreen != null) {
                    navigateTo(modMenuScreen);
                }
            });
            return true;
        }

        exitConfirmPending = false;
        return false;
    }

    @Override
    protected boolean onKeyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE && customizeOpen) {
            if (activeDropdown != DropdownKind.NONE) {
                activeDropdown = DropdownKind.NONE;
            } else {
                customizeOpen = false;
            }
            return true;
        }
        return false;
    }

    private Screen createModMenuScreen() {
        try {
            Class<?> apiClass = Class.forName("com.terraformersmc.modmenu.api.ModMenuApi");
            Method createMethod = apiClass.getMethod("createModsScreen", Screen.class);
            Object result = createMethod.invoke(null, this);
            if (result instanceof Screen screen) {
                return screen;
            }
        } catch (Throwable ignored) {
        }
        try {
            Class<?> modsScreenClass = Class.forName("com.terraformersmc.modmenu.gui.ModsScreen");
            Constructor<?> ctor = modsScreenClass.getConstructor(Screen.class);
            Object result = ctor.newInstance(this);
            if (result instanceof Screen screen) {
                return screen;
            }
        } catch (Throwable t) {
            LOGGER.warn("Could not open ModMenu screen via reflection: {}", t.getMessage());
        }
        return null;
    }

    private void playButtonSound() {
        if (client != null && client.getSoundManager() != null) {
            ClickableWidget.playClickSound(client.getSoundManager());
        }
    }

    private void triggerAction(Runnable action) {
        playButtonSound();
        this.pendingAction = action;
        this.transitionActive = true;
        this.fadeAnim.setDuration(0.11f);
        this.fadeAnim.reset(fadeAnim.getValue(), 0.0f);
    }

    private void navigateTo(Screen target) {
        if (client != null && target != null) {
            client.setScreen(target);
        }
    }

    private String resolvePlayerName() {
        if (client != null && client.getSession() != null) {
            String username = client.getSession().getUsername();
            if (username != null && !username.isBlank()) {
                return username;
            }
        }
        String fallback = AltManager.getCurrentUsername();
        return (fallback == null || fallback.isBlank()) ? "Player" : fallback;
    }

    private Layout computeLayout() {
        boolean compact = canvasWidth < 560.0f || canvasHeight < 360.0f;
        boolean hasModMenu = FabricLoader.getInstance().isModLoaded("modmenu");

        float rowW = Math.min(compact ? 348.0f : 408.0f, Math.max(250.0f, canvasWidth - 60.0f));
        float gap = compact ? 6.0f : 7.0f;
        float btnH = compact ? 34.0f : 38.0f;

        float row1W = (rowW - gap) * 0.5f;
        float row2W = (rowW - gap * 2.0f) / 3.0f;

        int rowCount = hasModMenu ? 3 : 2;
        float blockH = btnH * rowCount + gap * (rowCount - 1);
        float centerY = canvasHeight * 0.52f;
        float minRow1Y = compact ? 64.0f : 72.0f;
        float maxRow1Y = Math.max(minRow1Y, canvasHeight - blockH - 18.0f);
        float row1Y = Math.clamp(centerY - blockH * 0.5f + 6.0f, minRow1Y, maxRow1Y);
        float row2Y = row1Y + btnH + gap;
        float row3Y = row2Y + btnH + gap;

        float startX = (canvasWidth - rowW) * 0.5f;
        float greetingY = row1Y - (compact ? 36.0f : 44.0f);

        return new Layout(
                compact, hasModMenu, btnH, greetingY,
                startX, startX + row1W + gap, row1Y, row1W,
                startX, startX + row2W + gap, startX + (row2W + gap) * 2.0f, row2Y, row2W,
                startX, row3Y, rowW
        );
    }

    private static float scaleCoord(float coord, float center, float scale) {
        return center + (coord - center) * scale;
    }

    private static boolean isInside(float px, float py, float x, float y, float w, float h) {
        return px >= x && px <= x + w && py >= y && py <= y + h;
    }

    private record CustomizeLayout(
            float cardX,
            float cardY,
            float cardW,
            float cardH,
            float innerX,
            float innerW,
            float dropH,
            float checkH,
            float swatchSize,
            float menuBtnH,
            float headerY,
            float dividerY,
            float bgLabelY,
            float bgBoxY,
            float langLabelY,
            float langBoxY,
            float themeLabelY,
            float themeBoxY,
            float adaptRowY,
            float accentLabelY,
            float swatchY,
            float menuBtnDividerY,
            float minecraftMenuBtnY
    ) {}

    private record Layout(
            boolean compact,
            boolean hasModMenu,
            float btnH,
            float greetingY,
            float row1X1,
            float row1X2,
            float row1Y,
            float row1W,
            float row2X1,
            float row2X2,
            float row2X3,
            float row2Y,
            float row2W,
            float row3X,
            float row3Y,
            float row3W
    ) {}
}
