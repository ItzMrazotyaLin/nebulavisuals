package me.itzmr.nebulavisuals.render.engine2d.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import me.itzmr.nebulavisuals.config.BindManager;
import me.itzmr.nebulavisuals.config.ClientSettings;
import me.itzmr.nebulavisuals.config.ConfigManager;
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
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.texture.GlTexture;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Отдельное центрированное окно управления биндами ({@code Binds} / {@code Бинды}),
 * открываемое по кнопке в правом верхнем углу меню паузы ({@code GameMenuScreen}).
 */
public class BindsScreen extends NebulaScreen {
    private static final float MAX_WIN_WIDTH = 580.0f;
    private static final float MAX_WIN_HEIGHT = 480.0f;
    private static final float WIN_RADIUS = 18.0f;
    private static final float PAD_X = 22.0f;
    private static final float PAD_TOP = 20.0f;
    private static final float PAD_BOTTOM = 18.0f;

    private static final int LIGHT_BLUR_PASSES = 1;
    private static final float LIGHT_BLUR_OFFSET = 0.9f;
    private static final int DEEP_BLUR_PASSES = 2;
    private static final float DEEP_BLUR_OFFSET = 2.8f;

    private static final float BIND_CARD_H = 84.0f;
    private static final float BIND_CARD_GAP = 10.0f;
    private static final int TEXT_WHITE = 0xFFFFFFFF;

    private enum BindDropdownKind {
        NONE,
        ACTION_TYPE,
        MODULE,
        STATE
    }

    private record DropdownEntry(String label) {}

    private record TriggerBoxBounds(float x, float y, float w, float h) {}

    private record DropdownOverlayBox(
            float x, float y, float w, float h,
            float itemH, float padY, boolean openUpward,
            List<DropdownEntry> entries
    ) {}

    private record BindCardLayout(
            float x, float y, float w, float h,
            float keyBtnX, float keyBtnY, float keyBtnW, float keyBtnH,
            float actionX, float actionY, float actionW, float actionH,
            float delX, float delY, float delSize,
            float row2Y, float row2H,
            float moduleX, float moduleW,
            float stateX, float stateW,
            float cmdX, float cmdW
    ) {}

    private record BindsLayout(
            float winX, float winY, float winW, float winH,
            float contentX, float contentW,
            float backBtnX, float backBtnY, float backBtnW, float backBtnH,
            float addBtnX, float addBtnY, float addBtnW, float addBtnH,
            float listY, float listH
    ) {}

    @Nullable
    private final Screen parentScreen;

    private final Animation openAnim = new Animation(0.22f, 0.0f, 1.0f, Easing.EASE_OUT_CUBIC);
    private boolean sessionOpened = false;
    private boolean closing = false;

    private float scrollOffset = 0.0f;
    private float targetScroll = 0.0f;
    private float maxScroll = 0.0f;

    private BindManager.BindEntry listeningBind = null;
    private BindManager.BindEntry focusedCommandBind = null;
    private BindManager.BindEntry openDropdownEntry = null;
    private BindDropdownKind openDropdownKind = BindDropdownKind.NONE;
    private BindManager.BindEntry lastDropdownEntry = null;
    private BindDropdownKind lastDropdownKind = BindDropdownKind.NONE;
    private float dropdownAnim = 0.0f;
    private float dropdownScroll = 0.0f;
    private float dropdownMaxScroll = 0.0f;

    private final Map<String, Float> dropdownRowHovers = new HashMap<>();

    private KawaseBlur frameBlur = null;
    private int frameBlurredTex = 0;
    private float frameBlurFade = 0.0f;

    public BindsScreen(@Nullable Screen parentScreen) {
        super(Text.literal("Binds"));
        this.parentScreen = parentScreen;
        this.enableBackgroundBlur = false;
    }

    @Override
    protected void onInit() {
        if (!sessionOpened) {
            sessionOpened = true;
            closing = false;
            openAnim.reset(0.0f, 1.0f);
            scrollOffset = 0.0f;
            targetScroll = 0.0f;
        }
    }

    @Override
    public void resize(int width, int height) {
        super.resize(width, height);
        if (NebulaRenderEngine.isInitialized() && client != null && client.getWindow() != null) {
            KawaseBlur blur = NebulaRenderEngine.getBlur();
            if (blur != null && framebufferWidth > 0 && framebufferHeight > 0) {
                blur.ensureCapacity(framebufferWidth, framebufferHeight, DEEP_BLUR_PASSES);
            }
        }
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public void removed() {
        stopListeningBind();
        stopFocusCommandBind();
        closeDropdownImmediate();
        ConfigManager.markDirty();
        if (ConfigManager.isAutoSaveEnabled()) {
            ConfigManager.saveConfig(ConfigManager.getActiveConfigName());
        }
        super.removed();
    }

    private void stopListeningBind() {
        if (listeningBind != null) {
            listeningBind.setListening(false);
            listeningBind = null;
        }
    }

    private void stopFocusCommandBind() {
        if (focusedCommandBind != null) {
            focusedCommandBind.getCommandInput().setFocused(false);
            focusedCommandBind.syncCommandFromInput();
            focusedCommandBind = null;
        }
    }

    private void closeDropdown() {
        openDropdownEntry = null;
        openDropdownKind = BindDropdownKind.NONE;
    }

    private void closeDropdownImmediate() {
        openDropdownEntry = null;
        openDropdownKind = BindDropdownKind.NONE;
        lastDropdownEntry = null;
        lastDropdownKind = BindDropdownKind.NONE;
        dropdownAnim = 0.0f;
        dropdownScroll = 0.0f;
        dropdownMaxScroll = 0.0f;
    }

    public void startClosing() {
        if (closing) return;
        closing = true;
        stopListeningBind();
        stopFocusCommandBind();
        closeDropdownImmediate();
        openAnim.reset(openAnim.getValue(), 0.0f);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        if (!RenderSystem.isOnRenderThread() || client == null || client.getWindow() == null
                || this.width <= 0 || this.height <= 0
                || client.getWindow().getFramebufferWidth() <= 0
                || client.getWindow().getFramebufferHeight() <= 0) {
            return;
        }
        if (!NebulaRenderEngine.isInitialized()) {
            NebulaRenderEngine.init();
        }
        updateViewportMetrics();

        float dt = AnimationEngine.updateDelta();
        onTickAnimations(dt);

        float vMouseX = getCursorCanvasX(mouseX);
        float vMouseY = getCursorCanvasY(mouseY);

        RenderBatch2D batch = NebulaRenderEngine.getBatch();
        KawaseBlur blur = NebulaRenderEngine.getBlur();
        if (batch == null) {
            return;
        }

        float progress = Math.clamp(openAnim.getValue(), 0.0f, 1.0f);
        float scale = 0.95f + 0.05f * progress;

        float blurStrength = ClientSettings.getBlurStrength();
        float blurFade = blurStrength <= 0.01f ? 0.0f : Math.clamp(blurStrength / 0.25f, 0.0f, 1.0f);
        int deepBlurredTex = 0;
        int lightBlurredTex = 0;
        if (progress > 0.005f && blurFade > 0.001f && blur != null && client.getFramebuffer() != null) {
            int fbTexture = 0;
            if (client.getFramebuffer().getColorAttachment() instanceof GlTexture glTexture && !glTexture.isClosed()) {
                int candidate = glTexture.getGlId();
                if (candidate > 0 && GL11.glIsTexture(candidate)) {
                    fbTexture = candidate;
                }
            }
            if (fbTexture > 0) {
                float lightOff = Math.clamp(LIGHT_BLUR_OFFSET * blurStrength, 0.2f, 2.5f);
                float deepOff = Math.clamp(DEEP_BLUR_OFFSET * blurStrength, 0.35f, 5.5f);
                deepBlurredTex = blur.renderDualBlur(
                        fbTexture, framebufferWidth, framebufferHeight,
                        LIGHT_BLUR_PASSES, lightOff,
                        DEEP_BLUR_PASSES, deepOff
                );
                lightBlurredTex = blur.getLightTextureId();
                if (deepBlurredTex <= 0 || !GL11.glIsTexture(deepBlurredTex)) {
                    deepBlurredTex = 0;
                }
                if (lightBlurredTex <= 0 || !GL11.glIsTexture(lightBlurredTex)) {
                    lightBlurredTex = 0;
                }
            }
        }

        batch.begin(canvasWidth, canvasHeight, uiScale);
        try {
            if (progress > 0.005f) {
                if (lightBlurredTex != 0 && blurFade > 0.001f) {
                    float lightAlpha = progress * Math.min(1.0f, blurStrength) * blurFade;
                    batch.drawTexturedRect(
                            lightBlurredTex,
                            0.0f, 0.0f, canvasWidth, canvasHeight,
                            0.0f, 1.0f, 1.0f, 0.0f,
                            ColorUtil.argb((int) (185 * lightAlpha), 255, 255, 255)
                    );
                }
                float uiOpacity = ClientSettings.getUiOpacity();
                batch.drawRect(0.0f, 0.0f, canvasWidth, canvasHeight,
                        ThemeManager.worldOverlayBg(progress * Math.clamp(0.4f + 0.6f * blurFade * uiOpacity, 0.35f, 1.0f)));

                renderWindow(batch, blur, deepBlurredTex, blurFade, vMouseX, vMouseY, scale, progress);
            }
        } finally {
            batch.end();
        }
    }

    @Override
    protected void onRender(RenderBatch2D batch, float mouseX, float mouseY, float dt) {
    }

    @Override
    protected void onTickAnimations(float dt) {
        openAnim.update(dt);
        dropdownAnim = AnimationEngine.expLerp(dropdownAnim, openDropdownEntry != null ? 1.0f : 0.0f, 18.0f, dt);
        if (openDropdownEntry == null && dropdownAnim <= 0.01f) {
            lastDropdownEntry = null;
            lastDropdownKind = BindDropdownKind.NONE;
        }
        for (BindManager.BindEntry bind : BindManager.getBinds()) {
            bind.getCommandInput().tick(dt);
        }

        recomputeScrollBounds();
        scrollOffset = AnimationEngine.expLerp(scrollOffset, targetScroll, 14.0f, dt);
        clampScrollBounds();

        if (closing && (openAnim.isFinished() || openAnim.getValue() <= 0.005f)) {
            closing = false;
            sessionOpened = false;
            if (client != null) {
                client.setScreen(parentScreen);
            }
        }
    }

    private BindsLayout computeLayout() {
        float winW = Math.min(MAX_WIN_WIDTH, Math.max(320.0f, canvasWidth - 40.0f));
        float winH = Math.min(MAX_WIN_HEIGHT, Math.max(260.0f, canvasHeight - 40.0f));
        float winX = (canvasWidth - winW) * 0.5f;
        float winY = (canvasHeight - winH) * 0.5f;

        float contentX = winX + PAD_X;
        float contentW = winW - PAD_X * 2.0f;

        String backLabel = LocalizationManager.tr("binds.back");
        float backBtnW = Math.max(66.0f, FontRenderer.getWidth(backLabel, 11.5f) + 24.0f);
        float backBtnH = 28.0f;
        float backBtnX = contentX + contentW - backBtnW;
        float backBtnY = winY + PAD_TOP + 2.0f;

        String addLabel = LocalizationManager.tr("binds.add");
        float addBtnW = Math.max(108.0f, FontRenderer.getWidth(addLabel, 11.8f) + 38.0f);
        float addBtnH = 28.0f;
        float addBtnX = backBtnX - 8.0f - addBtnW;
        float addBtnY = backBtnY;

        float listY = winY + PAD_TOP + 54.0f;
        float listH = Math.max(60.0f, (winY + winH - PAD_BOTTOM) - listY);
        return new BindsLayout(
                winX, winY, winW, winH,
                contentX, contentW,
                backBtnX, backBtnY, backBtnW, backBtnH,
                addBtnX, addBtnY, addBtnW, addBtnH,
                listY, listH
        );
    }

    private BindCardLayout computeBindCardLayout(BindManager.BindEntry entry, float x, float y, float w) {
        float padX = 12.0f;
        float row1Y = y + 12.0f;
        float rowH = 24.0f;
        float delSize = 24.0f;
        float delX = x + w - padX - delSize;

        String keyText = "[ " + LocalizationManager.keyDisplay(entry.getKeyDisplayName()) + " ]";
        float keyLabelW = FontRenderer.getWidth(LocalizationManager.tr("binds.key"), 11.0f);
        float keyBtnX = x + padX + keyLabelW + 8.0f;
        float keyBtnW = Math.clamp(FontRenderer.getWidth(keyText, 11.0f) + 18.0f, 70.0f, 112.0f);

        float actionLabelW = FontRenderer.getWidth(LocalizationManager.tr("binds.action"), 11.0f);
        float actionAreaStart = keyBtnX + keyBtnW + 14.0f;
        float actionX = actionAreaStart + actionLabelW + 8.0f;
        float actionW = Math.max(104.0f, (delX - 10.0f) - actionX);

        float row2Y = y + 48.0f;
        float innerLeft = x + padX;
        float innerRight = x + w - padX;
        float innerW = innerRight - innerLeft;

        float modLabelW = FontRenderer.getWidth(LocalizationManager.tr("binds.module"), 11.0f);
        float stateLabelW = FontRenderer.getWidth(LocalizationManager.tr("binds.state"), 11.0f);
        float stateTriggerW = Math.clamp(innerW * 0.25f, 84.0f, 110.0f);
        float stateX = innerRight - stateTriggerW;
        float moduleX = innerLeft + modLabelW + 8.0f;
        float moduleRight = stateX - stateLabelW - 18.0f;
        float moduleW = Math.max(96.0f, moduleRight - moduleX);

        float cmdLabelW = FontRenderer.getWidth(LocalizationManager.tr("binds.command"), 11.0f);
        float cmdX = innerLeft + cmdLabelW + 8.0f;
        float cmdW = Math.max(120.0f, innerRight - cmdX);

        return new BindCardLayout(
                x, y, w, BIND_CARD_H,
                keyBtnX, row1Y, keyBtnW, rowH,
                actionX, row1Y, actionW, rowH,
                delX, row1Y, delSize,
                row2Y, rowH,
                moduleX, moduleW,
                stateX, stateTriggerW,
                cmdX, cmdW
        );
    }

    private void renderWindow(RenderBatch2D batch, KawaseBlur blur, int blurredTex, float blurFade,
                              float mouseX, float mouseY, float scale, float alpha) {
        this.frameBlur = blur;
        this.frameBlurredTex = blurredTex;
        this.frameBlurFade = blurFade;

        float cx = canvasWidth * 0.5f;
        float cy = canvasHeight * 0.5f;
        float mx = cx + (mouseX - cx) / scale;
        float my = cy + (mouseY - cy) / scale;

        BindsLayout L = computeLayout();
        float sx = scaleX(L.winX, cx, scale);
        float sy = scaleY(L.winY, cy, scale);
        float sw = L.winW * scale;
        float sh = L.winH * scale;
        float uiOpacity = ClientSettings.getUiOpacity();
        int accent = ClientSettings.getAccentColor();

        batch.drawShadow(sx, sy, sw, sh, WIN_RADIUS * scale, 24.0f * scale, ThemeManager.shadowColor(165, alpha));
        if (blur != null && blurredTex != 0 && blurFade > 0.001f) {
            blur.drawBlurredRect(
                    batch, blurredTex,
                    sx, sy, sw, sh, WIN_RADIUS * scale,
                    canvasWidth, canvasHeight,
                    ColorUtil.argb((int) (255.0f * alpha * blurFade), 255, 255, 255)
            );
        }
        batch.drawRoundedRectWithOutline(
                sx, sy, sw, sh,
                WIN_RADIUS * scale,
                ThemeManager.glassPanelBg(uiOpacity, alpha),
                1.0f * scale,
                ThemeManager.windowBorder(alpha)
        );

        // Заголовок с иконкой клавиатуры
        float iconCenterX = scaleX(L.contentX + 9.0f, cx, scale);
        float iconCenterY = scaleY(L.winY + PAD_TOP + 11.0f, cy, scale);
        IconAtlas.drawIcon(batch, IconAtlas.Icon.KEYBOARD, iconCenterX, iconCenterY, 17.0f * scale,
                ThemeManager.accentActiveText(accent, alpha));
        FontRenderer.drawText(
                batch,
                LocalizationManager.tr("binds.title"),
                scaleX(L.contentX + 24.0f, cx, scale),
                scaleY(L.winY + PAD_TOP, cy, scale),
                20.0f * scale,
                ThemeManager.textPrimary(alpha)
        );
        FontRenderer.drawText(
                batch,
                LocalizationManager.tr("binds.subtitle"),
                scaleX(L.contentX, cx, scale),
                scaleY(L.winY + PAD_TOP + 26.0f, cy, scale),
                11.0f * scale,
                ThemeManager.textMuted(alpha)
        );

        // Кнопка + Add Bind
        boolean addHovered = isInside(mx, my, L.addBtnX, L.addBtnY, L.addBtnW, L.addBtnH);
        int addBg = ColorUtil.withAlpha(accent, (addHovered ? 0.34f : 0.22f) * alpha);
        int addOutline = ColorUtil.withAlpha(accent, (addHovered ? 0.96f : 0.72f) * alpha);
        int addFg = ThemeManager.isLight() ? ThemeManager.accentForText(accent, alpha) : ColorUtil.withAlpha(TEXT_WHITE, alpha);
        batch.drawRoundedRectWithOutline(
                scaleX(L.addBtnX, cx, scale),
                scaleY(L.addBtnY, cy, scale),
                L.addBtnW * scale,
                L.addBtnH * scale,
                9.5f * scale,
                addBg,
                1.0f * scale,
                addOutline
        );
        IconAtlas.drawIcon(
                batch,
                IconAtlas.Icon.PLUS,
                scaleX(L.addBtnX + 15.0f, cx, scale),
                scaleY(L.addBtnY + L.addBtnH * 0.5f, cy, scale),
                12.0f * scale,
                addFg
        );
        String addLabel = LocalizationManager.tr("binds.add");
        float addTextY = L.addBtnY + (L.addBtnH - FontRenderer.getHeight(11.5f)) * 0.5f;
        FontRenderer.drawText(
                batch,
                addLabel,
                scaleX(L.addBtnX + 27.0f, cx, scale),
                scaleY(addTextY, cy, scale),
                11.5f * scale,
                addFg
        );

        // Кнопка Back
        boolean backHovered = isInside(mx, my, L.backBtnX, L.backBtnY, L.backBtnW, L.backBtnH);
        int backBg = ThemeManager.capsuleBg(true, backHovered ? 1.0f : 0.0f, alpha);
        int backOutline = ThemeManager.capsuleBorder(true, backHovered ? 1.0f : 0.0f, accent, alpha);
        batch.drawRoundedRectWithOutline(
                scaleX(L.backBtnX, cx, scale),
                scaleY(L.backBtnY, cy, scale),
                L.backBtnW * scale,
                L.backBtnH * scale,
                9.5f * scale,
                backBg,
                1.0f * scale,
                backOutline
        );
        String backLabel = LocalizationManager.tr("binds.back");
        float backTextY = L.backBtnY + (L.backBtnH - FontRenderer.getHeight(11.5f)) * 0.5f;
        FontRenderer.drawCenteredText(
                batch,
                backLabel,
                scaleX(L.backBtnX + L.backBtnW * 0.5f, cx, scale),
                scaleY(backTextY, cy, scale),
                11.5f * scale,
                ThemeManager.capsuleText(true, backHovered ? 1.0f : 0.0f, alpha)
        );

        // Список биндов
        List<BindManager.BindEntry> binds = BindManager.getBinds();
        float totalH = binds.size() * (BIND_CARD_H + BIND_CARD_GAP);
        maxScroll = Math.max(0.0f, totalH - L.listH);
        clampScrollBounds();

        float listBottom = L.listY + L.listH;
        batch.beginScissor(
                scaleX(L.contentX, cx, scale),
                scaleY(L.listY, cy, scale),
                L.contentW * scale,
                L.listH * scale,
                canvasWidth,
                canvasHeight
        );

        if (binds.isEmpty()) {
            FontRenderer.drawCenteredText(
                    batch,
                    LocalizationManager.tr("binds.empty_title"),
                    scaleX(L.contentX + L.contentW * 0.5f, cx, scale),
                    scaleY(L.listY + L.listH * 0.38f, cy, scale),
                    14.5f * scale,
                    ThemeManager.textSecondary(alpha)
            );
            FontRenderer.drawCenteredText(
                    batch,
                    LocalizationManager.tr("binds.empty_sub"),
                    scaleX(L.contentX + L.contentW * 0.5f, cx, scale),
                    scaleY(L.listY + L.listH * 0.38f + 22.0f, cy, scale),
                    11.5f * scale,
                    ThemeManager.textMuted(alpha)
            );
        } else {
            float curY = L.listY + scrollOffset;
            for (BindManager.BindEntry entry : binds) {
                if (curY + BIND_CARD_H >= L.listY && curY <= listBottom) {
                    renderBindCard(batch, entry, L.contentX, curY, L.contentW, cx, cy, scale, alpha, uiOpacity, accent, mx, my);
                }
                curY += BIND_CARD_H + BIND_CARD_GAP;
            }
        }

        BindManager.BindEntry dropEntry = openDropdownEntry != null
                ? openDropdownEntry
                : (dropdownAnim > 0.01f ? lastDropdownEntry : null);
        BindDropdownKind dropKind = openDropdownEntry != null
                ? openDropdownKind
                : lastDropdownKind;
        if (dropEntry != null && dropKind != BindDropdownKind.NONE && dropdownAnim > 0.01f) {
            renderDropdownOverlay(batch, dropEntry, dropKind, L, cx, cy, scale, alpha, mx, my);
        }

        batch.endScissor();

        if (maxScroll > 0.0f && totalH > 1.0f) {
            float barH = Math.max(24.0f, L.listH * (L.listH / totalH));
            float barY = L.listY + (-scrollOffset / maxScroll) * (L.listH - barH);
            batch.drawRoundedRect(
                    scaleX(L.contentX + L.contentW - 3.0f, cx, scale),
                    scaleY(barY, cy, scale),
                    3.0f * scale,
                    barH * scale,
                    1.5f * scale,
                    ColorUtil.withAlpha(accent, 0.57f * alpha)
            );
        }
    }

    private void renderBindCard(RenderBatch2D batch, BindManager.BindEntry entry,
                                float x, float y, float w,
                                float cx, float cy, float scale, float alpha,
                                float uiOpacity, int accent, float mx, float my) {
        BindCardLayout C = computeBindCardLayout(entry, x, y, w);
        boolean cardHovered = isInside(mx, my, C.x, C.y, C.w, C.h);
        boolean active = entry.isListening() || entry == focusedCommandBind || entry == openDropdownEntry;

        int cardBg = ThemeManager.moduleCardBg(cardHovered ? 1.0f : 0.0f, uiOpacity, alpha);
        int borderCol = active
                ? ColorUtil.withAlpha(accent, 0.72f * alpha)
                : (cardHovered ? ColorUtil.withAlpha(accent, 0.32f * alpha) : ThemeManager.subtleBorder(alpha));
        batch.drawRoundedRectWithOutline(
                scaleX(C.x, cx, scale),
                scaleY(C.y, cy, scale),
                C.w * scale,
                C.h * scale,
                14.0f * scale,
                cardBg,
                1.0f * scale,
                borderCol
        );

        float padX = 12.0f;
        float row1TextY = C.keyBtnY + (C.keyBtnH - FontRenderer.getHeight(11.0f)) * 0.5f;

        // 1. Key button
        FontRenderer.drawText(
                batch,
                LocalizationManager.tr("binds.key"),
                scaleX(C.x + padX, cx, scale),
                scaleY(row1TextY, cy, scale),
                11.0f * scale,
                ThemeManager.textMuted(alpha)
        );
        boolean keyHovered = isInside(mx, my, C.keyBtnX, C.keyBtnY, C.keyBtnW, C.keyBtnH);
        int keyFill = entry.isListening()
                ? ColorUtil.withAlpha(accent, (ThemeManager.isLight() ? 0.20f : 0.28f) * alpha)
                : ThemeManager.controlFill(keyHovered ? 1.0f : 0.0f, alpha);
        int keyOutline = entry.isListening()
                ? ColorUtil.withAlpha(accent, 0.95f * alpha)
                : (keyHovered ? ColorUtil.withAlpha(accent, 0.58f * alpha) : ThemeManager.subtleBorder(alpha));
        batch.drawRoundedRectWithOutline(
                scaleX(C.keyBtnX, cx, scale),
                scaleY(C.keyBtnY, cy, scale),
                C.keyBtnW * scale,
                C.keyBtnH * scale,
                6.5f * scale,
                keyFill,
                1.0f * scale,
                keyOutline
        );
        String keyText = "[ " + LocalizationManager.keyDisplay(entry.getKeyDisplayName()) + " ]";
        FontRenderer.drawCenteredText(
                batch,
                keyText,
                scaleX(C.keyBtnX + C.keyBtnW * 0.5f, cx, scale),
                scaleY(row1TextY, cy, scale),
                11.0f * scale,
                ThemeManager.textPrimary(alpha)
        );

        // 2. Action dropdown trigger
        float actionLabelW = FontRenderer.getWidth(LocalizationManager.tr("binds.action"), 11.0f);
        FontRenderer.drawText(
                batch,
                LocalizationManager.tr("binds.action"),
                scaleX(C.actionX - actionLabelW - 8.0f, cx, scale),
                scaleY(row1TextY, cy, scale),
                11.0f * scale,
                ThemeManager.textMuted(alpha)
        );
        boolean actionOpen = openDropdownEntry == entry && openDropdownKind == BindDropdownKind.ACTION_TYPE;
        boolean actionHovered = isInside(mx, my, C.actionX, C.actionY, C.actionW, C.actionH);
        renderDropdownTriggerBox(
                batch, C.actionX, C.actionY, C.actionW, C.actionH,
                entry.getActionType().getLocalizedLabel(),
                actionOpen, actionHovered,
                cx, cy, scale, alpha
        );

        // 3. Delete icon button
        boolean delHovered = isInside(mx, my, C.delX, C.delY, C.delSize, C.delSize);
        int delColor = ThemeManager.isLight() ? 0xFFDC2626 : 0xFFEF4444;
        float dx = scaleX(C.delX, cx, scale);
        float dy = scaleY(C.delY, cy, scale);
        int delBg = ColorUtil.withAlpha(delColor, (delHovered ? 0.22f : 0.10f) * alpha);
        int delOutline = ColorUtil.withAlpha(delColor, (delHovered ? 0.85f : 0.35f) * alpha);
        batch.drawRoundedRectWithOutline(dx, dy, C.delSize * scale, C.delSize * scale, 6.5f * scale, delBg, 1.0f * scale, delOutline);
        IconAtlas.drawIcon(batch, IconAtlas.Icon.DELETE,
                dx + C.delSize * 0.5f * scale, dy + C.delSize * 0.5f * scale,
                13.0f * scale, ColorUtil.withAlpha(delColor, (delHovered ? 1.0f : 0.85f) * alpha));

        // Row 2
        float row2TextY = C.row2Y + (C.row2H - FontRenderer.getHeight(11.0f)) * 0.5f;
        if (entry.getActionType() == BindManager.BindActionType.TOGGLE_MODULE) {
            FontRenderer.drawText(
                    batch,
                    LocalizationManager.tr("binds.module"),
                    scaleX(C.x + padX, cx, scale),
                    scaleY(row2TextY, cy, scale),
                    11.0f * scale,
                    ThemeManager.textMuted(alpha)
            );
            boolean modOpen = openDropdownEntry == entry && openDropdownKind == BindDropdownKind.MODULE;
            boolean modHovered = isInside(mx, my, C.moduleX, C.row2Y, C.moduleW, C.row2H);
            renderDropdownTriggerBox(
                    batch, C.moduleX, C.row2Y, C.moduleW, C.row2H,
                    entry.getModuleName(),
                    modOpen, modHovered,
                    cx, cy, scale, alpha
            );

            float stateLabelW = FontRenderer.getWidth(LocalizationManager.tr("binds.state"), 11.0f);
            FontRenderer.drawText(
                    batch,
                    LocalizationManager.tr("binds.state"),
                    scaleX(C.stateX - stateLabelW - 8.0f, cx, scale),
                    scaleY(row2TextY, cy, scale),
                    11.0f * scale,
                    ThemeManager.textMuted(alpha)
            );
            boolean stateOpen = openDropdownEntry == entry && openDropdownKind == BindDropdownKind.STATE;
            boolean stateHovered = isInside(mx, my, C.stateX, C.row2Y, C.stateW, C.row2H);
            renderDropdownTriggerBox(
                    batch, C.stateX, C.row2Y, C.stateW, C.row2H,
                    entry.getModuleState().label,
                    stateOpen, stateHovered,
                    cx, cy, scale, alpha
            );
        } else {
            FontRenderer.drawText(
                    batch,
                    LocalizationManager.tr("binds.command"),
                    scaleX(C.x + padX, cx, scale),
                    scaleY(row2TextY, cy, scale),
                    11.0f * scale,
                    ThemeManager.textMuted(alpha)
            );
            entry.getCommandInput().renderCompact(
                    batch,
                    C.cmdX, C.row2Y, C.cmdW, C.row2H,
                    LocalizationManager.tr("binds.command_placeholder"), false,
                    11.2f, 10.0f, 6.5f,
                    cx, cy, scale, alpha,
                    canvasWidth, canvasHeight, mx
            );
        }
    }

    private void renderDropdownTriggerBox(RenderBatch2D batch, float x, float y, float w, float h, String valueText,
                                          boolean isOpen, boolean hovered,
                                          float cx, float cy, float scale, float alpha) {
        int accent = ClientSettings.getAccentColor();
        float sx = scaleX(x, cx, scale);
        float sy = scaleY(y, cy, scale);
        float sw = w * scale;
        float sh = h * scale;
        float radius = 6.5f * scale;

        int fillCol = ThemeManager.controlFill(hovered || isOpen ? 1.0f : 0.0f, alpha);
        int borderCol = isOpen
                ? ColorUtil.withAlpha(accent, 0.90f * alpha)
                : (hovered ? ColorUtil.withAlpha(accent, 0.55f * alpha) : ThemeManager.subtleBorder(alpha));
        batch.drawRoundedRectWithOutline(sx, sy, sw, sh, radius, fillCol, 1.0f * scale, borderCol);

        float fontSize = 11.0f;
        float maxTextW = Math.max(20.0f, w - 26.0f);
        String label = valueText != null ? valueText : "";
        while (label.length() > 3 && FontRenderer.getWidth(label, fontSize) > maxTextW) {
            label = label.substring(0, label.length() - 4) + "...";
        }
        float textY = y + (h - FontRenderer.getHeight(fontSize)) * 0.5f;
        FontRenderer.drawText(
                batch,
                label,
                scaleX(x + 9.0f, cx, scale),
                scaleY(textY, cy, scale),
                fontSize * scale,
                ThemeManager.textPrimary(alpha)
        );

        IconAtlas.Icon chevron = isOpen ? IconAtlas.Icon.CHEVRON_UP : IconAtlas.Icon.CHEVRON_DOWN;
        IconAtlas.drawIcon(
                batch,
                chevron,
                scaleX(x + w - 12.0f, cx, scale),
                scaleY(y + h * 0.5f, cy, scale),
                11.0f * scale,
                ThemeManager.textSecondary(alpha)
        );
    }

    private TriggerBoxBounds findDropdownTriggerBounds(BindManager.BindEntry target, BindDropdownKind kind, BindsLayout L) {
        List<BindManager.BindEntry> binds = BindManager.getBinds();
        float curY = L.listY + scrollOffset;
        for (BindManager.BindEntry entry : binds) {
            if (entry == target) {
                BindCardLayout C = computeBindCardLayout(entry, L.contentX, curY, L.contentW);
                return switch (kind) {
                    case ACTION_TYPE -> new TriggerBoxBounds(C.actionX, C.actionY, C.actionW, C.actionH);
                    case MODULE -> new TriggerBoxBounds(C.moduleX, C.row2Y, C.moduleW, C.row2H);
                    case STATE -> new TriggerBoxBounds(C.stateX, C.row2Y, C.stateW, C.row2H);
                    default -> null;
                };
            }
            curY += BIND_CARD_H + BIND_CARD_GAP;
        }
        return null;
    }

    private List<DropdownEntry> buildDropdownEntries(BindDropdownKind kind) {
        List<DropdownEntry> entries = new ArrayList<>();
        switch (kind) {
            case ACTION_TYPE -> {
                for (BindManager.BindActionType t : BindManager.BindActionType.values()) {
                    entries.add(new DropdownEntry(t.getLocalizedLabel()));
                }
            }
            case MODULE -> {
                for (String modName : BindManager.getSortedModuleNames()) {
                    entries.add(new DropdownEntry(modName));
                }
            }
            case STATE -> {
                for (BindManager.BindModuleState s : BindManager.BindModuleState.values()) {
                    entries.add(new DropdownEntry(s.label));
                }
            }
            default -> {}
        }
        return entries;
    }

    private DropdownOverlayBox computeScrollableDropdownBox(TriggerBoxBounds trigger, BindsLayout L, List<DropdownEntry> entries) {
        float itemH = 26.0f;
        float padY = 4.0f;
        float contentW = trigger.w;
        float minX = L.contentX;
        float maxRight = L.contentX + L.contentW;
        if (trigger.x + contentW > maxRight) {
            contentW = Math.min(contentW, maxRight - minX);
        }
        float dropX = Math.max(minX, Math.min(trigger.x, maxRight - contentW));
        float fullH = entries.size() * itemH + padY * 2.0f;
        float maxBoxH = Math.max(90.0f, L.listH - 12.0f);
        float spaceBelow = (L.listY + L.listH) - (trigger.y + trigger.h + 4.0f);
        float spaceAbove = (trigger.y - 4.0f) - L.listY;
        boolean openUpward = spaceBelow < Math.min(fullH, maxBoxH) && spaceAbove > spaceBelow;
        float availH = openUpward ? Math.max(90.0f, spaceAbove) : Math.max(90.0f, spaceBelow);
        float clampedH = Math.min(maxBoxH, Math.min(fullH, availH));
        float dropY = openUpward ? (trigger.y - 4.0f - clampedH) : (trigger.y + trigger.h + 4.0f);
        dropdownMaxScroll = Math.max(0.0f, fullH - clampedH);
        dropdownScroll = Math.clamp(dropdownScroll, 0.0f, dropdownMaxScroll);
        return new DropdownOverlayBox(dropX, dropY, contentW, clampedH, itemH, padY, openUpward, entries);
    }

    private void renderDropdownOverlay(RenderBatch2D batch, BindManager.BindEntry entry, BindDropdownKind kind,
                                       BindsLayout L, float cx, float cy, float scale, float alpha, float mx, float my) {
        TriggerBoxBounds trigger = findDropdownTriggerBounds(entry, kind, L);
        if (trigger == null) {
            if (openDropdownEntry != null) {
                closeDropdown();
            }
            return;
        }
        List<DropdownEntry> entries = buildDropdownEntries(kind);
        DropdownOverlayBox box = computeScrollableDropdownBox(trigger, L, entries);

        float p = Math.clamp(dropdownAnim, 0.0f, 1.0f);
        float overlayAlpha = alpha * p;
        if (overlayAlpha <= 0.01f) {
            return;
        }

        float curH = Math.max(10.0f, box.h * (0.25f + 0.75f * p));
        float curY = box.openUpward ? (box.y + box.h - curH) : box.y;
        float sx = scaleX(box.x, cx, scale);
        float sy = scaleY(curY, cy, scale);
        float sw = box.w * scale;
        float sh = curH * scale;
        float radius = 9.0f * scale;
        int accent = ClientSettings.getAccentColor();
        float uiOpacity = ClientSettings.getUiOpacity();

        batch.drawShadow(sx, sy, sw, sh, radius, 14.0f * scale, ThemeManager.shadowColor(145, overlayAlpha));
        if (frameBlur != null && frameBlurredTex != 0 && frameBlurFade > 0.001f) {
            frameBlur.drawBlurredRect(
                    batch, frameBlurredTex,
                    sx, sy, sw, sh, radius,
                    canvasWidth, canvasHeight,
                    ColorUtil.argb((int) (255.0f * overlayAlpha * frameBlurFade), 255, 255, 255)
            );
        }
        batch.drawRoundedRectWithOutline(
                sx, sy, sw, sh, radius,
                ThemeManager.dropdownBg(uiOpacity, overlayAlpha),
                1.0f * scale,
                ThemeManager.dropdownBorder(overlayAlpha)
        );

        batch.beginScissor(sx + 1.0f, sy + 1.0f, Math.max(0.0f, sw - 2.0f), Math.max(0.0f, sh - 2.0f), canvasWidth, canvasHeight);

        String activeValue = switch (kind) {
            case ACTION_TYPE -> entry.getActionType().getLocalizedLabel();
            case MODULE -> entry.getModuleName();
            case STATE -> entry.getModuleState().label;
            default -> "";
        };

        float dt = AnimationEngine.getDeltaTime();
        float rowY = box.y + box.padY - dropdownScroll;
        String hoverKeyPrefix = "binds_scr_" + entry.getId() + "_" + kind.name();
        for (int i = 0; i < entries.size(); i++) {
            DropdownEntry item = entries.get(i);
            if (rowY + box.itemH >= box.y && rowY <= box.y + box.h) {
                float itemX = box.x + 4.0f;
                float itemW = box.w - (dropdownMaxScroll > 0.0f ? 12.0f : 8.0f);
                boolean selected = item.label.equals(activeValue);
                boolean hovered = p > 0.45f && isInside(mx, my, itemX, rowY, itemW, box.itemH);
                String key = hoverKeyPrefix + "_" + i;
                float hAnim = AnimationEngine.expLerp(dropdownRowHovers.getOrDefault(key, 0.0f), hovered ? 1.0f : 0.0f, 20.0f, dt);
                dropdownRowHovers.put(key, hAnim);

                if (selected || hAnim > 0.02f) {
                    int rowBg = selected
                            ? ColorUtil.withAlpha(accent, (0.22f + 0.08f * hAnim) * overlayAlpha)
                            : ThemeManager.dropdownRowHoverBg(hAnim, overlayAlpha);
                    batch.drawRoundedRect(
                            scaleX(itemX, cx, scale),
                            scaleY(rowY, cy, scale),
                            itemW * scale,
                            box.itemH * scale,
                            6.0f * scale,
                            rowBg
                    );
                }

                float fontSize = 11.0f;
                float textY = rowY + Math.max(1.0f, (box.itemH - FontRenderer.getHeight(fontSize)) * 0.5f);
                int textCol = selected
                        ? (ThemeManager.isLight() ? ThemeManager.accentForText(accent, overlayAlpha) : ThemeManager.textPrimary(overlayAlpha))
                        : ColorUtil.lerp(ThemeManager.textSecondary(overlayAlpha), ThemeManager.textPrimary(overlayAlpha), hAnim);
                FontRenderer.drawText(
                        batch,
                        item.label,
                        scaleX(itemX + 8.0f, cx, scale),
                        scaleY(textY, cy, scale),
                        fontSize * scale,
                        textCol
                );

                if (selected && IconAtlas.hasGlyph(IconAtlas.Icon.CHECK)) {
                    IconAtlas.drawIcon(
                            batch,
                            IconAtlas.Icon.CHECK,
                            scaleX(itemX + itemW - 11.0f, cx, scale),
                            scaleY(rowY + box.itemH * 0.5f, cy, scale),
                            10.5f * scale,
                            ThemeManager.accentForText(accent, overlayAlpha)
                    );
                }
            }
            rowY += box.itemH;
        }

        if (dropdownMaxScroll > 0.0f) {
            float totalDropH = entries.size() * box.itemH + box.padY * 2.0f;
            float barH = Math.max(18.0f, box.h * (box.h / Math.max(1.0f, totalDropH)));
            float barY = box.y + (dropdownScroll / dropdownMaxScroll) * (box.h - barH);
            batch.drawRoundedRect(
                    scaleX(box.x + box.w - 5.0f, cx, scale),
                    scaleY(barY, cy, scale),
                    2.5f * scale,
                    barH * scale,
                    1.25f * scale,
                    ColorUtil.withAlpha(accent, 0.55f * overlayAlpha)
            );
        }

        batch.endScissor();
    }

    @Override
    protected boolean onMouseClicked(float mouseX, float mouseY, int button) {
        if (closing || openAnim.getValue() < 0.2f) return false;
        updateViewportMetrics();

        float scale = 0.95f + 0.05f * Math.clamp(openAnim.getValue(), 0.0f, 1.0f);
        float cx = canvasWidth * 0.5f;
        float cy = canvasHeight * 0.5f;
        float mx = cx + (mouseX - cx) / scale;
        float my = cy + (mouseY - cy) / scale;

        BindManager.BindEntry justStoppedListening = null;
        if (listeningBind != null) {
            if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                listeningBind.bindMouse(button);
                stopListeningBind();
                return true;
            }
            justStoppedListening = listeningBind;
            stopListeningBind();
        }

        BindsLayout L = computeLayout();
        if (!isInside(mx, my, L.winX, L.winY, L.winW, L.winH)) {
            stopFocusCommandBind();
            closeDropdown();
            startClosing();
            return true;
        }

        // 0. Открытый выпадающий список
        if (openDropdownEntry != null && openDropdownKind != BindDropdownKind.NONE) {
            TriggerBoxBounds trigger = findDropdownTriggerBounds(openDropdownEntry, openDropdownKind, L);
            if (trigger != null && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                List<DropdownEntry> entries = buildDropdownEntries(openDropdownKind);
                DropdownOverlayBox box = computeScrollableDropdownBox(trigger, L, entries);
                if (isInside(mx, my, box.x, box.y, box.w, box.h)) {
                    float rowY = box.y + box.padY - dropdownScroll;
                    float itemX = box.x + 4.0f;
                    float itemW = box.w - (dropdownMaxScroll > 0.0f ? 12.0f : 8.0f);
                    for (DropdownEntry item : entries) {
                        if (isInside(mx, my, itemX, rowY, itemW, box.itemH)) {
                            switch (openDropdownKind) {
                                case ACTION_TYPE -> {
                                    BindManager.BindActionType nextType = item.label.equals(BindManager.BindActionType.SEND_COMMAND.getLocalizedLabel())
                                            ? BindManager.BindActionType.SEND_COMMAND
                                            : BindManager.BindActionType.TOGGLE_MODULE;
                                    openDropdownEntry.setActionType(nextType);
                                }
                                case MODULE -> openDropdownEntry.setModuleName(item.label);
                                case STATE -> openDropdownEntry.setModuleState(BindManager.BindModuleState.fromRaw(item.label));
                                default -> {}
                            }
                            closeDropdown();
                            return true;
                        }
                        rowY += box.itemH;
                    }
                    return true;
                }
            }
            closeDropdown();
            return true;
        }

        // 1. Кнопки шапки
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && isInside(mx, my, L.backBtnX, L.backBtnY, L.backBtnW, L.backBtnH)) {
            startClosing();
            return true;
        }
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && isInside(mx, my, L.addBtnX, L.addBtnY, L.addBtnW, L.addBtnH)) {
            stopFocusCommandBind();
            BindManager.addBind();
            return true;
        }

        if (!isInside(mx, my, L.contentX, L.listY, L.contentW, L.listH)) {
            stopFocusCommandBind();
            return true;
        }

        // 2. Карточки биндов
        List<BindManager.BindEntry> binds = BindManager.getBinds();
        float curY = L.listY + scrollOffset;
        for (BindManager.BindEntry entry : binds) {
            if (my >= curY && my <= curY + BIND_CARD_H) {
                BindCardLayout C = computeBindCardLayout(entry, L.contentX, curY, L.contentW);

                if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && isInside(mx, my, C.delX, C.delY, C.delSize, C.delSize)) {
                    if (focusedCommandBind == entry) {
                        focusedCommandBind = null;
                    }
                    if (listeningBind == entry) {
                        stopListeningBind();
                    }
                    BindManager.removeBind(entry);
                    return true;
                }

                if (isInside(mx, my, C.keyBtnX - 4.0f, C.keyBtnY - 2.0f, C.keyBtnW + 8.0f, C.keyBtnH + 4.0f)) {
                    stopFocusCommandBind();
                    if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && entry != justStoppedListening) {
                        listeningBind = entry;
                        entry.setListening(true);
                    } else if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
                        entry.unbind();
                        stopListeningBind();
                    }
                    return true;
                }

                if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && isInside(mx, my, C.actionX, C.actionY, C.actionW, C.actionH)) {
                    stopFocusCommandBind();
                    toggleDropdown(entry, BindDropdownKind.ACTION_TYPE);
                    return true;
                }

                if (entry.getActionType() == BindManager.BindActionType.TOGGLE_MODULE) {
                    if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && isInside(mx, my, C.moduleX, C.row2Y, C.moduleW, C.row2H)) {
                        stopFocusCommandBind();
                        toggleDropdown(entry, BindDropdownKind.MODULE);
                        return true;
                    }
                    if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && isInside(mx, my, C.stateX, C.row2Y, C.stateW, C.row2H)) {
                        stopFocusCommandBind();
                        toggleDropdown(entry, BindDropdownKind.STATE);
                        return true;
                    }
                } else if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                    if (entry.getCommandInput().mouseClicked(mx, my, C.cmdX, C.row2Y, C.cmdW, C.row2H)) {
                        if (focusedCommandBind != null && focusedCommandBind != entry) {
                            focusedCommandBind.getCommandInput().setFocused(false);
                            focusedCommandBind.syncCommandFromInput();
                        }
                        focusedCommandBind = entry;
                        return true;
                    }
                }

                stopFocusCommandBind();
                return true;
            }
            curY += BIND_CARD_H + BIND_CARD_GAP;
        }

        stopFocusCommandBind();
        return true;
    }

    private void toggleDropdown(BindManager.BindEntry entry, BindDropdownKind kind) {
        if (openDropdownEntry == entry && openDropdownKind == kind) {
            closeDropdown();
            return;
        }
        openDropdownEntry = entry;
        openDropdownKind = kind;
        lastDropdownEntry = entry;
        lastDropdownKind = kind;
        dropdownScroll = 0.0f;
        dropdownMaxScroll = 0.0f;
    }

    @Override
    protected boolean onMouseDragged(float mouseX, float mouseY, int button, double deltaX, double deltaY) {
        return button == 0 && focusedCommandBind != null && focusedCommandBind.getCommandInput().isFocused();
    }

    @Override
    protected boolean onMouseReleased(float mouseX, float mouseY, int button) {
        if (focusedCommandBind != null) {
            focusedCommandBind.getCommandInput().mouseReleased();
        }
        return false;
    }

    @Override
    protected boolean onMouseScrolled(float mouseX, float mouseY, double horizontalAmount, double verticalAmount) {
        if (closing) return false;
        if (openDropdownEntry != null && openDropdownKind != BindDropdownKind.NONE && dropdownMaxScroll > 0.0f) {
            float scale = 0.95f + 0.05f * Math.clamp(openAnim.getValue(), 0.0f, 1.0f);
            float cx = canvasWidth * 0.5f;
            float cy = canvasHeight * 0.5f;
            float mx = cx + (mouseX - cx) / scale;
            float my = cy + (mouseY - cy) / scale;
            BindsLayout L = computeLayout();
            TriggerBoxBounds trigger = findDropdownTriggerBounds(openDropdownEntry, openDropdownKind, L);
            if (trigger != null) {
                DropdownOverlayBox box = computeScrollableDropdownBox(trigger, L, buildDropdownEntries(openDropdownKind));
                if (isInside(mx, my, box.x, box.y, box.w, box.h)) {
                    dropdownScroll = Math.clamp(dropdownScroll - (float) verticalAmount * 28.0f, 0.0f, dropdownMaxScroll);
                    return true;
                }
            }
        }
        if (maxScroll <= 0.0f) {
            return false;
        }
        if (openDropdownEntry != null) {
            closeDropdown();
        }
        targetScroll = Math.clamp(targetScroll + (float) verticalAmount * 45.0f, -maxScroll, 0.0f);
        return true;
    }

    @Override
    protected boolean onKeyPressed(int keyCode, int scanCode, int modifiers) {
        if (listeningBind != null) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE || keyCode == GLFW.GLFW_KEY_DELETE) {
                listeningBind.unbind();
            } else if (keyCode != GLFW.GLFW_KEY_UNKNOWN) {
                listeningBind.bindKey(keyCode);
            }
            stopListeningBind();
            return true;
        }

        if (focusedCommandBind != null && focusedCommandBind.getCommandInput().isFocused()) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE || keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
                stopFocusCommandBind();
                return true;
            }
            if (focusedCommandBind.getCommandInput().keyPressed(keyCode, modifiers, client)) {
                focusedCommandBind.syncCommandFromInput();
                return true;
            }
            if (keyCode != GLFW.GLFW_KEY_RIGHT_SHIFT) {
                return true;
            }
        }

        if (keyCode == GLFW.GLFW_KEY_ESCAPE && openDropdownEntry != null) {
            closeDropdown();
            return true;
        }

        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            startClosing();
            return true;
        }
        return false;
    }

    @Override
    protected boolean onCharTyped(char chr, int modifiers) {
        if (focusedCommandBind != null && focusedCommandBind.getCommandInput().isFocused()) {
            if (focusedCommandBind.getCommandInput().charTyped(chr, modifiers)) {
                focusedCommandBind.syncCommandFromInput();
                return true;
            }
            return false;
        }
        return false;
    }

    private void recomputeScrollBounds() {
        BindsLayout L = computeLayout();
        float totalH = BindManager.getBinds().size() * (BIND_CARD_H + BIND_CARD_GAP);
        maxScroll = Math.max(0.0f, totalH - L.listH);
        clampScrollBounds();
    }

    private void clampScrollBounds() {
        targetScroll = Math.clamp(targetScroll, -maxScroll, 0.0f);
        scrollOffset = Math.clamp(scrollOffset, -maxScroll, 0.0f);
    }

    private static float scaleX(float x, float cx, float scale) {
        return cx + (x - cx) * scale;
    }

    private static float scaleY(float y, float cy, float scale) {
        return cy + (y - cy) * scale;
    }

    private static boolean isInside(float px, float py, float x, float y, float w, float h) {
        return px >= x && px <= x + w && py >= y && py <= y + h;
    }
}
