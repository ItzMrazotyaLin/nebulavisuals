package me.itzmr.nebulavisuals.render.engine2d.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import me.itzmr.nebulavisuals.config.ClientSettings;
import me.itzmr.nebulavisuals.config.ConfigManager;
import me.itzmr.nebulavisuals.config.LocalizationManager;
import me.itzmr.nebulavisuals.config.ThemeManager;
import me.itzmr.nebulavisuals.module.ModuleManager;
import me.itzmr.nebulavisuals.module.visuals.ViewModelModule;
import me.itzmr.nebulavisuals.render.engine2d.NebulaRenderEngine;
import me.itzmr.nebulavisuals.render.engine2d.animation.Animation;
import me.itzmr.nebulavisuals.render.engine2d.animation.AnimationEngine;
import me.itzmr.nebulavisuals.render.engine2d.animation.Easing;
import me.itzmr.nebulavisuals.render.engine2d.batch.RenderBatch2D;
import me.itzmr.nebulavisuals.render.engine2d.blur.KawaseBlur;
import me.itzmr.nebulavisuals.render.engine2d.font.FontRenderer;
import me.itzmr.nebulavisuals.render.engine2d.util.ColorUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.client.texture.GlTexture;
import net.minecraft.text.Text;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL11;

import java.util.Locale;

/**
 * Интерактивный визуальный редактор положения и масштаба обеих рук для {@link ViewModelModule}:
 * <ul>
 *   <li>Вычисляет точный 2D {@code Bounding Box} по вершинам модели каждого предмета (+6 px отступ);</li>
 *   <li>При наведении или перетаскивании плавно (~150–200 мс) проявляет и затухает
 *       акцентную {@code Border}-обводку вокруг предмета без внешних рамок и точек;</li>
 *   <li>ЛКМ по предмету перемещает его по X/Y с жёстким ограничением по своей половине экрана,
 *       а угловые слайдеры {@code Left Hand Size} / {@code Right Hand Size} (и колёсико мыши) меняют масштаб.</li>
 * </ul>
 */
public class ViewModelEditorScreen extends NebulaScreen {
    private static final float BOX_PADDING = 6.0f;
    private static final float HALF_SCREEN_MARGIN = 2.0f;

    private static final float SIDE_MARGIN = 20.0f;
    private static final float SLIDER_CARD_BOTTOM_OFFSET = 64.0f;
    private static final float SLIDER_CARD_H = 44.0f;
    private static final float TOOLBAR_BOTTOM_OFFSET = 52.0f;

    private static final float CARD_RADIUS = 12.0f;
    private static final float PANEL_RADIUS = 14.0f;
    private static final float BTN_HEIGHT = 28.0f;
    private static final float MODAL_WIDTH = 340.0f;
    private static final float MODAL_HEIGHT = 128.0f;
    private static final float HOVER_FADE_SPEED = 18.0f;

    private static final Matrix4f CAPTURED_PROJ = new Matrix4f();
    private static final Matrix4f TMP_MVP = new Matrix4f();
    private static final Vector4f TMP_VEC = new Vector4f();
    private static boolean hasCapturedProj = false;

    @Nullable
    private static ViewModelEditorScreen activeEditor = null;

    @Nullable
    private final Screen parentScreen;

    private final Animation openAnim = new Animation(0.20f, 0.0f, 1.0f, Easing.EASE_OUT_CUBIC);
    private boolean sessionOpened = false;
    private boolean closing = false;
    @Nullable
    private Screen exitTargetScreen = null;

    private float initMainX, initMainY, initMainScale;
    private float initOffX, initOffY, initOffScale;

    private float workMainX, workMainY, workMainScale;
    private float workOffX, workOffY, workOffScale;

    private final HandScreenFrame mainFrame = new HandScreenFrame();
    private final HandScreenFrame offFrame = new HandScreenFrame();

    private float lastCursorCanvasX = -9999.0f;
    private float lastCursorCanvasY = -9999.0f;

    private float leftHoverAlpha = 0.0f;
    private float rightHoverAlpha = 0.0f;
    private float leftSliderAnim = 0.5f;
    private float rightSliderAnim = 0.5f;

    @Nullable
    private Hand activeDragHand = null;
    private float lastDragMouseX = 0.0f;
    private float lastDragMouseY = 0.0f;

    @Nullable
    private Arm activeSliderArm = null;

    private boolean confirmExitOpen = false;
    private float confirmModalAnim = 0.0f;

    private static final class HandScreenFrame {
        boolean valid = false;
        Arm visualArm = Arm.RIGHT;
        float minX, minY, maxX, maxY;
        float anchorX, anchorY;
        float pxPerUnitX = 320.0f;
        float pxPerUnitY = -320.0f;

        boolean isHit(float px, float py) {
            return valid && px >= minX && px <= maxX && py >= minY && py <= maxY;
        }
    }

    private record BottomLayout(
            float leftCardX, float leftCardY, float cardW, float cardH,
            float rightCardX, float rightCardY,
            float barX, float barY, float barW, float barH,
            float cancelX, float resetX, float saveX,
            float btnY, float btnW, float btnH
    ) {}

    public ViewModelEditorScreen(@Nullable Screen parentScreen) {
        super(Text.literal("ViewModel Editor"));
        this.parentScreen = parentScreen;
        this.enableBackgroundBlur = false;
    }

    @Nullable
    public static ViewModelEditorScreen getActiveEditor() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client != null && client.currentScreen instanceof ViewModelEditorScreen screen && !screen.closing) {
            return screen;
        }
        return activeEditor != null && !activeEditor.closing ? activeEditor : null;
    }

    public static void captureHandProjectionMatrix(Matrix4f proj) {
        if (proj != null) {
            CAPTURED_PROJ.set(proj);
            hasCapturedProj = true;
        }
    }

    public static void beginFrameCapture() {
        ViewModelEditorScreen editor = getActiveEditor();
        if (editor != null) {
            editor.mainFrame.valid = false;
            editor.offFrame.valid = false;
        }
    }

    public static void captureHandTranslationAxis(Hand hand, Arm visualArm, Matrix4f unrotatedModelView) {
        ViewModelEditorScreen editor = getActiveEditor();
        if (editor == null || !hasCapturedProj || unrotatedModelView == null) {
            return;
        }
        editor.updateViewportMetrics();
        float cw = Math.max(64.0f, editor.canvasWidth);
        float ch = Math.max(64.0f, editor.canvasHeight);

        TMP_MVP.set(CAPTURED_PROJ).mul(unrotatedModelView);
        HandScreenFrame frame = hand == Hand.MAIN_HAND ? editor.mainFrame : editor.offFrame;
        frame.visualArm = visualArm;

        float[] anchor = projectPoint(0.0f, 0.0f, 0.0f, cw, ch);
        if (anchor == null) {
            return;
        }
        frame.anchorX = safeClamp(anchor[0], 0.0f, cw);
        frame.anchorY = safeClamp(anchor[1], 0.0f, ch);

        float[] stepX = projectPoint(0.08f, 0.0f, 0.0f, cw, ch);
        if (stepX != null && Math.abs(stepX[0] - anchor[0]) > 1.0f && Float.isFinite(stepX[0])) {
            frame.pxPerUnitX = safeClamp((stepX[0] - anchor[0]) / 0.08f, -1800.0f, 1800.0f);
            if (Math.abs(frame.pxPerUnitX) < 35.0f) {
                frame.pxPerUnitX = 320.0f;
            }
        } else {
            frame.pxPerUnitX = 320.0f;
        }

        float[] stepY = projectPoint(0.0f, 0.08f, 0.0f, cw, ch);
        if (stepY != null && Math.abs(stepY[1] - anchor[1]) > 1.0f && Float.isFinite(stepY[1])) {
            frame.pxPerUnitY = safeClamp((stepY[1] - anchor[1]) / 0.08f, -1800.0f, 1800.0f);
            if (Math.abs(frame.pxPerUnitY) < 35.0f) {
                frame.pxPerUnitY = -320.0f;
            }
        } else {
            frame.pxPerUnitY = -320.0f;
        }
    }

    public static void captureHandModelBounds(Hand hand, Arm visualArm, ItemRenderState itemState, Matrix4f modelViewMatrix) {
        ViewModelEditorScreen editor = getActiveEditor();
        if (editor == null || !hasCapturedProj || itemState == null || modelViewMatrix == null) {
            return;
        }
        editor.updateViewportMetrics();
        float cw = Math.max(64.0f, editor.canvasWidth);
        float ch = Math.max(64.0f, editor.canvasHeight);

        TMP_MVP.set(CAPTURED_PROJ).mul(modelViewMatrix);
        HandScreenFrame frame = hand == Hand.MAIN_HAND ? editor.mainFrame : editor.offFrame;
        frame.visualArm = visualArm;

        final float[] bounds = {
                Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY,
                Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY
        };
        final int[] count = {0};

        // Проецируем реальные 3D-вершины модели предмета (после локальных трансформаций FIRST_PERSON_HAND)
        itemState.load(v -> {
            float[] p = projectPoint(v.x(), v.y(), v.z(), cw, ch);
            if (p != null) {
                if (p[0] < bounds[0]) bounds[0] = p[0];
                if (p[1] < bounds[1]) bounds[1] = p[1];
                if (p[0] > bounds[2]) bounds[2] = p[0];
                if (p[1] > bounds[3]) bounds[3] = p[1];
                count[0]++;
            }
        });

        // Запасной путь для спец-моделей (например, щит или трезубец без статических вершин)
        if (count[0] == 0) {
            Box modelBox = itemState.getModelBoundingBox();
            double bx0 = modelBox != null ? modelBox.minX : -0.18;
            double by0 = modelBox != null ? modelBox.minY : -0.18;
            double bz0 = modelBox != null ? modelBox.minZ : -0.18;
            double bx1 = modelBox != null ? modelBox.maxX : 0.18;
            double by1 = modelBox != null ? modelBox.maxY : 0.18;
            double bz1 = modelBox != null ? modelBox.maxZ : 0.18;
            for (int ix = 0; ix < 2; ix++) {
                for (int iy = 0; iy < 2; iy++) {
                    for (int iz = 0; iz < 2; iz++) {
                        float[] p = projectPoint(
                                (float) (ix == 0 ? bx0 : bx1),
                                (float) (iy == 0 ? by0 : by1),
                                (float) (iz == 0 ? bz0 : bz1),
                                cw, ch
                        );
                        if (p != null) {
                            if (p[0] < bounds[0]) bounds[0] = p[0];
                            if (p[1] < bounds[1]) bounds[1] = p[1];
                            if (p[0] > bounds[2]) bounds[2] = p[0];
                            if (p[1] > bounds[3]) bounds[3] = p[1];
                            count[0]++;
                        }
                    }
                }
            }
        }

        if (count[0] == 0 || !Float.isFinite(bounds[0]) || !Float.isFinite(bounds[2])
                || !Float.isFinite(bounds[1]) || !Float.isFinite(bounds[3])) {
            frame.valid = false;
            return;
        }

        float rawMinX = bounds[0] - BOX_PADDING;
        float rawMinY = bounds[1] - BOX_PADDING;
        float rawMaxX = bounds[2] + BOX_PADDING;
        float rawMaxY = bounds[3] + BOX_PADDING;

        float clampedMinX = safeClamp(rawMinX, 0.0f, Math.max(0.0f, cw - 24.0f));
        float clampedMinY = safeClamp(rawMinY, 0.0f, Math.max(0.0f, ch - 24.0f));
        float clampedMaxX = safeClamp(rawMaxX, Math.min(cw, clampedMinX + 16.0f), cw);
        float clampedMaxY = safeClamp(rawMaxY, Math.min(ch, clampedMinY + 16.0f), ch);

        frame.minX = clampedMinX;
        frame.minY = clampedMinY;
        frame.maxX = Math.max(clampedMinX + 12.0f, clampedMaxX);
        frame.maxY = Math.max(clampedMinY + 12.0f, clampedMaxY);
        frame.valid = true;
    }

    @Nullable
    private static float[] projectPoint(float lx, float ly, float lz, float canvasW, float canvasH) {
        TMP_VEC.set(lx, ly, lz, 1.0f).mul(TMP_MVP);
        if (!Float.isFinite(TMP_VEC.w) || TMP_VEC.w <= 0.05f) {
            return null;
        }
        float invW = 1.0f / TMP_VEC.w;
        float ndcX = TMP_VEC.x * invW;
        float ndcY = TMP_VEC.y * invW;
        if (!Float.isFinite(ndcX) || !Float.isFinite(ndcY)) {
            return null;
        }
        float sx = safeClamp((ndcX * 0.5f + 0.5f) * canvasW, -canvasW, canvasW * 2.0f);
        float sy = safeClamp((0.5f - ndcY * 0.5f) * canvasH, -canvasH, canvasH * 2.0f);
        return new float[]{sx, sy};
    }

    private static float safeClamp(float value, float min, float max) {
        float lo = Math.min(min, max);
        float hi = Math.max(min, max);
        if (!Float.isFinite(value)) {
            return (lo + hi) * 0.5f;
        }
        return MathHelper.clamp(value, lo, hi);
    }

    private Arm getMainArm() {
        return (client != null && client.options != null) ? client.options.getMainArm().getValue() : Arm.RIGHT;
    }

    private Hand getHandForArm(Arm arm) {
        return arm == getMainArm() ? Hand.MAIN_HAND : Hand.OFF_HAND;
    }

    private Arm getArmForHand(Hand hand) {
        Arm main = getMainArm();
        return hand == Hand.MAIN_HAND ? main : main.getOpposite();
    }

    private float getArmScale(Arm arm) {
        return getHandForArm(arm) == Hand.MAIN_HAND ? getEffectiveMainScale() : getEffectiveOffScale();
    }

    private void setArmScale(Arm arm, float scale) {
        float clamped = safeClamp(scale, ViewModelModule.MIN_SCALE, ViewModelModule.MAX_SCALE);
        if (getHandForArm(arm) == Hand.MAIN_HAND) {
            workMainScale = clamped;
        } else {
            workOffScale = clamped;
        }
    }

    private static float normalizeScale(float scale) {
        float span = Math.max(0.001f, ViewModelModule.MAX_SCALE - ViewModelModule.MIN_SCALE);
        return safeClamp((scale - ViewModelModule.MIN_SCALE) / span, 0.0f, 1.0f);
    }

    private boolean isCursorOverUi(float px, float py) {
        HeaderLayout H = computeHeaderLayout();
        if (isInside(px, py, H.x, H.y, H.w, H.h)) {
            return true;
        }
        BottomLayout L = computeBottomLayout();
        return isInside(px, py, L.leftCardX, L.leftCardY, L.cardW, L.cardH)
                || isInside(px, py, L.rightCardX, L.rightCardY, L.cardW, L.cardH)
                || isInside(px, py, L.barX, L.barY, L.barW, L.barH);
    }

    public boolean isHandHovered(Hand hand) {
        if (closing || confirmExitOpen || activeSliderArm != null || activeDragHand != null) {
            return false;
        }
        if (isCursorOverUi(lastCursorCanvasX, lastCursorCanvasY)) {
            return false;
        }
        HandScreenFrame frame = hand == Hand.MAIN_HAND ? mainFrame : offFrame;
        return frame.isHit(lastCursorCanvasX, lastCursorCanvasY);
    }

    public boolean isHandDragging(Hand hand) {
        return !closing && !confirmExitOpen && activeDragHand == hand;
    }

    public float getHandHoverAlpha(Hand hand) {
        if (closing || confirmExitOpen) {
            return 0.0f;
        }
        float screenAlpha = safeClamp(openAnim.getValue(), 0.0f, 1.0f);
        float raw = getArmForHand(hand) == Arm.LEFT ? leftHoverAlpha : rightHoverAlpha;
        return safeClamp(raw * screenAlpha, 0.0f, 1.0f);
    }

    public float getEffectiveMainX() {
        return safeClamp(workMainX, ViewModelModule.MIN_OFFSET_X, ViewModelModule.MAX_OFFSET_X);
    }

    public float getEffectiveMainY() {
        return safeClamp(workMainY, ViewModelModule.MIN_OFFSET_Y, ViewModelModule.MAX_OFFSET_Y);
    }

    public float getEffectiveMainScale() {
        return safeClamp(workMainScale, ViewModelModule.MIN_SCALE, ViewModelModule.MAX_SCALE);
    }

    public float getEffectiveOffX() {
        return safeClamp(workOffX, ViewModelModule.MIN_OFFSET_X, ViewModelModule.MAX_OFFSET_X);
    }

    public float getEffectiveOffY() {
        return safeClamp(workOffY, ViewModelModule.MIN_OFFSET_Y, ViewModelModule.MAX_OFFSET_Y);
    }

    public float getEffectiveOffScale() {
        return safeClamp(workOffScale, ViewModelModule.MIN_SCALE, ViewModelModule.MAX_SCALE);
    }

    @Override
    protected void onInit() {
        activeEditor = this;
        if (!sessionOpened) {
            sessionOpened = true;
            closing = false;
            confirmExitOpen = false;
            confirmModalAnim = 0.0f;
            activeDragHand = null;
            activeSliderArm = null;
            leftHoverAlpha = 0.0f;
            rightHoverAlpha = 0.0f;
            mainFrame.valid = false;
            offFrame.valid = false;
            openAnim.reset(0.0f, 1.0f);

            ViewModelModule vm = ModuleManager.getViewModelModule();
            if (vm != null) {
                initMainX = vm.getMainHandX();
                initMainY = vm.getMainHandY();
                initMainScale = vm.getMainHandScale();
                initOffX = vm.getOffHandX();
                initOffY = vm.getOffHandY();
                initOffScale = vm.getOffHandScale();
            } else {
                initMainX = initMainY = 0.0f;
                initOffX = initOffY = 0.0f;
                initMainScale = initOffScale = 1.0f;
            }
            workMainX = initMainX;
            workMainY = initMainY;
            workMainScale = initMainScale;
            workOffX = initOffX;
            workOffY = initOffY;
            workOffScale = initOffScale;

            leftSliderAnim = normalizeScale(getArmScale(Arm.LEFT));
            rightSliderAnim = normalizeScale(getArmScale(Arm.RIGHT));
        }
    }

    @Override
    public void removed() {
        if (activeEditor == this) {
            activeEditor = null;
        }
        activeDragHand = null;
        activeSliderArm = null;
        leftHoverAlpha = 0.0f;
        rightHoverAlpha = 0.0f;
        super.removed();
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    private boolean hasUnsavedChanges() {
        return Math.abs(workMainX - initMainX) > 1e-3f
                || Math.abs(workMainY - initMainY) > 1e-3f
                || Math.abs(workMainScale - initMainScale) > 1e-3f
                || Math.abs(workOffX - initOffX) > 1e-3f
                || Math.abs(workOffY - initOffY) > 1e-3f
                || Math.abs(workOffScale - initOffScale) > 1e-3f;
    }

    private void triggerSaveAndClose() {
        ViewModelModule vm = ModuleManager.getViewModelModule();
        if (vm != null) {
            vm.setMainHandTransform(getEffectiveMainX(), getEffectiveMainY(), getEffectiveMainScale());
            vm.setOffHandTransform(getEffectiveOffX(), getEffectiveOffY(), getEffectiveOffScale());
            ConfigManager.markDirty();
            if (ConfigManager.isAutoSaveEnabled()) {
                ConfigManager.saveConfig(ConfigManager.getActiveConfigName());
            }
        }
        closeWithTarget(parentScreen);
    }

    private void triggerReset() {
        workMainX = 0.0f;
        workMainY = 0.0f;
        workMainScale = 1.0f;
        workOffX = 0.0f;
        workOffY = 0.0f;
        workOffScale = 1.0f;
    }

    private void triggerCancel() {
        if (confirmExitOpen) {
            confirmExitOpen = false;
            return;
        }
        if (hasUnsavedChanges()) {
            activeDragHand = null;
            activeSliderArm = null;
            confirmExitOpen = true;
            return;
        }
        closeWithTarget(parentScreen);
    }

    private void closeWithTarget(@Nullable Screen target) {
        if (closing) return;
        closing = true;
        exitTargetScreen = target;
        confirmExitOpen = false;
        activeDragHand = null;
        activeSliderArm = null;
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

        float vMouseX = getCursorCanvasX(mouseX);
        float vMouseY = getCursorCanvasY(mouseY);
        this.lastCursorCanvasX = vMouseX;
        this.lastCursorCanvasY = vMouseY;

        float dt = AnimationEngine.updateDelta();
        onTickAnimations(dt);

        RenderBatch2D batch = NebulaRenderEngine.getBatch();
        KawaseBlur blur = NebulaRenderEngine.getBlur();
        if (batch == null) {
            return;
        }

        float alpha = safeClamp(openAnim.getValue(), 0.0f, 1.0f);
        float blurStrength = ClientSettings.getBlurStrength();
        float blurFade = blurStrength <= 0.01f ? 0.0f : safeClamp(blurStrength / 0.25f, 0.0f, 1.0f);
        int blurredTex = 0;
        if (alpha > 0.01f && blurFade > 0.001f && blur != null && client.getFramebuffer() != null
                && client.getFramebuffer().getColorAttachment() instanceof GlTexture glTex
                && !glTex.isClosed()) {
            int fbTex = glTex.getGlId();
            if (fbTex > 0 && GL11.glIsTexture(fbTex)) {
                blurredTex = blur.renderBlur(fbTex, framebufferWidth, framebufferHeight, 2,
                        safeClamp(2.0f * blurStrength, 0.25f, 4.0f));
            }
        }

        batch.begin(canvasWidth, canvasHeight, uiScale);
        try {
            if (alpha > 0.01f) {
                float uiOpacity = ClientSettings.getUiOpacity();
                batch.drawRect(
                        0.0f, 0.0f, canvasWidth, canvasHeight,
                        ThemeManager.worldOverlayBg(alpha * Math.clamp(0.4f + 0.6f * blurFade * uiOpacity, 0.35f, 1.0f))
                );

                renderHeaderTitle(batch, blur, blurredTex, blurFade, alpha);
                renderDragCenterGuide(batch, alpha);

                BottomLayout layout = computeBottomLayout();
                renderCornerSizeCard(
                        batch, blur, blurredTex, blurFade,
                        Arm.LEFT, "Left Hand Size",
                        layout.leftCardX, layout.leftCardY, layout.cardW, layout.cardH,
                        vMouseX, vMouseY, alpha
                );
                renderCornerSizeCard(
                        batch, blur, blurredTex, blurFade,
                        Arm.RIGHT, "Right Hand Size",
                        layout.rightCardX, layout.rightCardY, layout.cardW, layout.cardH,
                        vMouseX, vMouseY, alpha
                );
                renderBottomToolbar(batch, blur, blurredTex, blurFade, layout, vMouseX, vMouseY, alpha);

                if (confirmExitOpen || confirmModalAnim > 0.01f) {
                    renderUnsavedModal(batch, blur, blurredTex, blurFade, vMouseX, vMouseY, alpha * confirmModalAnim);
                }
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
        confirmModalAnim = AnimationEngine.expLerp(confirmModalAnim, confirmExitOpen ? 1.0f : 0.0f, 18.0f, dt);

        Hand leftHand = getHandForArm(Arm.LEFT);
        Hand rightHand = getHandForArm(Arm.RIGHT);
        float leftTarget = (isHandDragging(leftHand) || isHandHovered(leftHand)) ? 1.0f : 0.0f;
        float rightTarget = (isHandDragging(rightHand) || isHandHovered(rightHand)) ? 1.0f : 0.0f;

        leftHoverAlpha = AnimationEngine.expLerp(leftHoverAlpha, leftTarget, HOVER_FADE_SPEED, dt);
        rightHoverAlpha = AnimationEngine.expLerp(rightHoverAlpha, rightTarget, HOVER_FADE_SPEED, dt);
        if (Math.abs(leftHoverAlpha - leftTarget) < 0.002f) {
            leftHoverAlpha = leftTarget;
        }
        if (Math.abs(rightHoverAlpha - rightTarget) < 0.002f) {
            rightHoverAlpha = rightTarget;
        }

        float leftNorm = normalizeScale(getArmScale(Arm.LEFT));
        float rightNorm = normalizeScale(getArmScale(Arm.RIGHT));
        leftSliderAnim = AnimationEngine.expLerp(leftSliderAnim, leftNorm, 24.0f, dt);
        rightSliderAnim = AnimationEngine.expLerp(rightSliderAnim, rightNorm, 24.0f, dt);

        if (closing && (openAnim.isFinished() || openAnim.getValue() <= 0.005f)) {
            closing = false;
            if (activeEditor == this) {
                activeEditor = null;
            }
            if (client != null) {
                client.setScreen(exitTargetScreen);
            }
        }
    }

    private record HeaderLayout(float x, float y, float w, float h, float radius, float fontSize) {}

    private HeaderLayout computeHeaderLayout() {
        String title = "ViewModel Editor";
        float fontSize = 16.5f;
        float padX = 16.0f;
        float padY = 7.0f;
        float textW = FontRenderer.getWidth(title, fontSize);
        float textH = FontRenderer.getHeight(fontSize);
        float w = Math.max(120.0f, textW + padX * 2.0f);
        float h = Math.max(28.0f, textH + padY * 2.0f);
        float x = (canvasWidth - w) * 0.5f;
        float y = 17.0f;
        return new HeaderLayout(x, y, w, h, h * 0.5f, fontSize);
    }

    private void renderHeaderTitle(RenderBatch2D batch, @Nullable KawaseBlur blur, int blurredTex, float blurFade, float alpha) {
        String title = "ViewModel Editor";
        HeaderLayout H = computeHeaderLayout();
        float uiOpacity = ClientSettings.getUiOpacity();

        batch.drawShadow(H.x, H.y, H.w, H.h, H.radius, 14.0f, ThemeManager.shadowColor(135, alpha));
        if (blur != null && blurredTex != 0 && blurFade > 0.001f) {
            blur.drawBlurredRect(
                    batch, blurredTex,
                    H.x, H.y, H.w, H.h, H.radius,
                    canvasWidth, canvasHeight,
                    ColorUtil.argb((int) (255.0f * alpha * blurFade), 255, 255, 255)
            );
        }
        batch.drawRoundedRectWithOutline(
                H.x, H.y, H.w, H.h, H.radius,
                ThemeManager.glassPanelBg(uiOpacity, alpha), 1.0f, ThemeManager.windowBorder(alpha)
        );

        float centerX = H.x + H.w * 0.5f;
        float textY = H.y + (H.h - FontRenderer.getHeight(H.fontSize)) * 0.5f;
        FontRenderer.drawCenteredText(batch, title, centerX, textY + 1.0f, H.fontSize, ThemeManager.shadowColor(135, alpha));
        FontRenderer.drawCenteredText(batch, title, centerX, textY, H.fontSize, ThemeManager.textPrimary(alpha));
    }

    private void renderDragCenterGuide(RenderBatch2D batch, float alpha) {
        if (activeDragHand == null) {
            return;
        }
        int accent = ClientSettings.getAccentColor();
        HeaderLayout H = computeHeaderLayout();
        float midX = canvasWidth * 0.5f;
        float dashH = 10.0f;
        float gap = 6.0f;
        float startY = H.y + H.h + 10.0f;
        float endY = Math.max(startY + 20.0f, canvasHeight - SLIDER_CARD_BOTTOM_OFFSET - 14.0f);
        int lineCol = ColorUtil.withAlpha(accent, 0.45f * alpha);
        for (float y = startY; y < endY; y += dashH + gap) {
            batch.drawRect(midX - 0.5f, y, 1.0f, Math.min(dashH, endY - y), lineCol);
        }
    }

    private BottomLayout computeBottomLayout() {
        float maxSafeCardW = Math.max(120.0f, (canvasWidth - 320.0f) * 0.5f);
        float cardW = Math.min(204.0f, maxSafeCardW);
        float cardH = SLIDER_CARD_H;
        float cardY = Math.max(64.0f, canvasHeight - SLIDER_CARD_BOTTOM_OFFSET);
        float leftCardX = SIDE_MARGIN;
        float rightCardX = Math.max(leftCardX + cardW + 12.0f, canvasWidth - cardW - SIDE_MARGIN);

        float availCenterW = Math.max(180.0f, rightCardX - (leftCardX + cardW) - 24.0f);
        float padX = 6.0f;
        float padY = 6.0f;
        float gap = 6.0f;
        float btnW = Math.min(92.0f, Math.max(58.0f, (availCenterW - padX * 2.0f - gap * 2.0f) / 3.0f));
        float btnH = BTN_HEIGHT;
        float barW = padX * 2.0f + btnW * 3.0f + gap * 2.0f;
        float barH = btnH + padY * 2.0f;
        float barX = (canvasWidth - barW) * 0.5f;
        float barY = Math.max(64.0f, canvasHeight - TOOLBAR_BOTTOM_OFFSET);
        float btnY = barY + padY;
        float cancelX = barX + padX;
        float resetX = cancelX + btnW + gap;
        float saveX = resetX + btnW + gap;
        return new BottomLayout(
                leftCardX, cardY, cardW, cardH,
                rightCardX, cardY,
                barX, barY, barW, barH,
                cancelX, resetX, saveX,
                btnY, btnW, btnH
        );
    }

    private void renderCornerSizeCard(RenderBatch2D batch, @Nullable KawaseBlur blur, int blurredTex, float blurFade,
                                      Arm arm, String label, float x, float y, float w, float h,
                                      float mx, float my, float alpha) {
        float uiOpacity = ClientSettings.getUiOpacity();
        int accent = ClientSettings.getAccentColor();
        boolean dragging = activeSliderArm == arm;
        boolean hovered = !confirmExitOpen && isInside(mx, my, x, y, w, h);

        batch.drawShadow(x, y, w, h, CARD_RADIUS, 16.0f, ThemeManager.shadowColor(135, alpha));
        if (blur != null && blurredTex != 0 && blurFade > 0.001f) {
            blur.drawBlurredRect(
                    batch, blurredTex,
                    x, y, w, h, CARD_RADIUS,
                    canvasWidth, canvasHeight,
                    ColorUtil.argb((int) (255.0f * alpha * blurFade), 255, 255, 255)
            );
        }

        int borderCol = dragging
                ? ColorUtil.withAlpha(accent, 0.85f * alpha)
                : (hovered ? ColorUtil.withAlpha(accent, 0.45f * alpha) : ThemeManager.windowBorder(alpha));
        batch.drawRoundedRectWithOutline(
                x, y, w, h, CARD_RADIUS,
                ThemeManager.glassPanelBg(uiOpacity, alpha), 1.0f, borderCol
        );

        float padX = 11.0f;
        float labelFontSize = 11.2f;
        FontRenderer.drawText(
                batch,
                label,
                x + padX,
                y + 7.5f,
                labelFontSize,
                ThemeManager.textSecondary(alpha)
        );

        float scaleVal = getArmScale(arm);
        String valText = String.format(Locale.ROOT, "%.2fx", scaleVal);
        float valW = FontRenderer.getWidth(valText, labelFontSize);
        int valCol = dragging ? ThemeManager.accentForText(accent, alpha) : ThemeManager.textMuted(alpha);
        FontRenderer.drawText(
                batch,
                valText,
                x + w - padX - valW,
                y + 7.5f,
                labelFontSize,
                valCol
        );

        float trackX = x + padX;
        float trackY = y + 29.0f;
        float trackW = Math.max(24.0f, w - padX * 2.0f);
        float trackH = 4.0f;
        batch.drawRoundedRect(trackX, trackY, trackW, trackH, 2.0f, ThemeManager.trackBg(alpha));

        float fillNorm = safeClamp(arm == Arm.LEFT ? leftSliderAnim : rightSliderAnim, 0.0f, 1.0f);
        float fillW = Math.max(trackH, trackW * fillNorm);
        batch.drawRoundedRect(trackX, trackY, fillW, trackH, 2.0f, ColorUtil.withAlpha(accent, alpha));

        float thumbRadius = dragging || hovered ? 5.2f : 4.8f;
        float thumbX = trackX + trackW * fillNorm;
        int knobOutline = ThemeManager.isLight()
                ? ColorUtil.withAlpha(accent, 0.80f * alpha)
                : ColorUtil.argb((int) (45 * alpha), 0, 0, 0);
        batch.drawRoundedRectWithOutline(
                thumbX - thumbRadius,
                trackY + 2.0f - thumbRadius,
                thumbRadius * 2.0f,
                thumbRadius * 2.0f,
                thumbRadius,
                ThemeManager.knobColor(alpha),
                1.0f,
                knobOutline
        );
    }

    private void renderBottomToolbar(RenderBatch2D batch, @Nullable KawaseBlur blur, int blurredTex, float blurFade,
                                     BottomLayout L, float mx, float my, float alpha) {
        float uiOpacity = ClientSettings.getUiOpacity();
        int accent = ClientSettings.getAccentColor();

        batch.drawShadow(L.barX, L.barY, L.barW, L.barH, PANEL_RADIUS, 16.0f, ThemeManager.shadowColor(135, alpha));
        if (blur != null && blurredTex != 0 && blurFade > 0.001f) {
            blur.drawBlurredRect(
                    batch, blurredTex,
                    L.barX, L.barY, L.barW, L.barH, PANEL_RADIUS,
                    canvasWidth, canvasHeight,
                    ColorUtil.argb((int) (255.0f * alpha * blurFade), 255, 255, 255)
            );
        }
        batch.drawRoundedRectWithOutline(
                L.barX, L.barY, L.barW, L.barH, PANEL_RADIUS,
                ThemeManager.glassPanelBg(uiOpacity, alpha), 1.0f, ThemeManager.windowBorder(alpha)
        );

        renderToolbarBtn(batch, L.cancelX, L.btnY, L.btnW, L.btnH,
                LocalizationManager.tr("viewmodel.editor.cancel"), false, false, mx, my, alpha, accent);
        renderToolbarBtn(batch, L.resetX, L.btnY, L.btnW, L.btnH,
                LocalizationManager.tr("viewmodel.editor.reset"), false, false, mx, my, alpha, accent);
        renderToolbarBtn(batch, L.saveX, L.btnY, L.btnW, L.btnH,
                LocalizationManager.tr("viewmodel.editor.save"), true, hasUnsavedChanges(), mx, my, alpha, accent);
    }

    private void renderToolbarBtn(RenderBatch2D batch, float x, float y, float w, float h, String label,
                                  boolean primary, boolean highlighted, float mx, float my, float alpha, int accent) {
        boolean hovered = !confirmExitOpen && isInside(mx, my, x, y, w, h);
        int bg = primary
                ? ColorUtil.withAlpha(accent, (hovered ? 0.36f : (highlighted ? 0.28f : 0.20f)) * alpha)
                : ThemeManager.capsuleBg(true, hovered ? 1.0f : 0.0f, alpha);
        int border = primary
                ? ColorUtil.withAlpha(accent, (hovered ? 0.96f : 0.72f) * alpha)
                : ThemeManager.capsuleBorder(true, hovered ? 1.0f : 0.0f, accent, alpha);
        int textCol = primary
                ? (ThemeManager.isLight() ? ThemeManager.accentForText(accent, alpha) : ColorUtil.withAlpha(0xFFFFFFFF, alpha))
                : ThemeManager.capsuleText(true, hovered ? 1.0f : 0.0f, alpha);

        batch.drawRoundedRectWithOutline(x, y, w, h, h * 0.5f, bg, 1.0f, border);
        float fontSize = 11.5f;
        if (FontRenderer.getWidth(label, fontSize) > w - 10.0f) {
            fontSize = Math.max(9.2f, fontSize * ((w - 10.0f) / Math.max(1.0f, FontRenderer.getWidth(label, fontSize))));
        }
        FontRenderer.drawCenteredText(
                batch,
                label,
                x + w * 0.5f,
                y + (h - FontRenderer.getHeight(fontSize)) * 0.5f,
                fontSize,
                textCol
        );
    }

    private void renderUnsavedModal(RenderBatch2D batch, @Nullable KawaseBlur blur, int blurredTex, float blurFade,
                                    float mx, float my, float alpha) {
        if (alpha <= 0.01f) return;
        float uiOpacity = ClientSettings.getUiOpacity();
        int accent = ClientSettings.getAccentColor();

        batch.drawRect(0.0f, 0.0f, canvasWidth, canvasHeight, ColorUtil.argb((int) (115.0f * alpha), 6, 8, 14));

        float bx = (canvasWidth - MODAL_WIDTH) * 0.5f;
        float by = (canvasHeight - MODAL_HEIGHT) * 0.5f;
        float radius = 14.0f;

        batch.drawShadow(bx, by, MODAL_WIDTH, MODAL_HEIGHT, radius, 20.0f, ThemeManager.shadowColor(165, alpha));
        if (blur != null && blurredTex != 0 && blurFade > 0.001f) {
            blur.drawBlurredRect(
                    batch, blurredTex,
                    bx, by, MODAL_WIDTH, MODAL_HEIGHT, radius,
                    canvasWidth, canvasHeight,
                    ColorUtil.argb((int) (255.0f * alpha * blurFade), 255, 255, 255)
            );
        }
        batch.drawRoundedRectWithOutline(
                bx, by, MODAL_WIDTH, MODAL_HEIGHT, radius,
                ThemeManager.modalBg(uiOpacity, alpha), 1.0f, ThemeManager.windowBorder(alpha)
        );

        String prompt = LocalizationManager.tr("viewmodel.editor.unsaved_prompt");
        float msgSize = 11.8f;
        float maxTextW = MODAL_WIDTH - 32.0f;
        if (FontRenderer.getWidth(prompt, msgSize) > maxTextW) {
            msgSize = Math.max(9.5f, msgSize * (maxTextW / Math.max(1.0f, FontRenderer.getWidth(prompt, msgSize))));
        }
        FontRenderer.drawCenteredText(
                batch,
                prompt,
                bx + MODAL_WIDTH * 0.5f,
                by + 28.0f,
                msgSize,
                ThemeManager.textPrimary(alpha)
        );

        float btnW = 116.0f;
        float btnH = 28.0f;
        float gap = 14.0f;
        float yesX = bx + (MODAL_WIDTH - (btnW * 2.0f + gap)) * 0.5f;
        float cancelX = yesX + btnW + gap;
        float btnY = by + MODAL_HEIGHT - 44.0f;

        boolean yesHover = isInside(mx, my, yesX, btnY, btnW, btnH);
        boolean noHover = isInside(mx, my, cancelX, btnY, btnW, btnH);

        int dangerCol = ThemeManager.isLight() ? 0xFFDC2626 : 0xFFEF4444;
        batch.drawRoundedRectWithOutline(
                yesX, btnY, btnW, btnH, btnH * 0.5f,
                ColorUtil.withAlpha(dangerCol, (yesHover ? 0.34f : 0.20f) * alpha),
                1.0f,
                ColorUtil.withAlpha(dangerCol, (yesHover ? 0.96f : 0.72f) * alpha)
        );
        FontRenderer.drawCenteredText(
                batch,
                LocalizationManager.tr("viewmodel.editor.confirm_yes"),
                yesX + btnW * 0.5f,
                btnY + (btnH - FontRenderer.getHeight(11.5f)) * 0.5f,
                11.5f,
                ThemeManager.isLight() ? dangerCol : ColorUtil.withAlpha(0xFFFFFFFF, alpha)
        );

        batch.drawRoundedRectWithOutline(
                cancelX, btnY, btnW, btnH, btnH * 0.5f,
                ThemeManager.capsuleBg(true, noHover ? 1.0f : 0.0f, alpha),
                1.0f,
                ThemeManager.capsuleBorder(true, noHover ? 1.0f : 0.0f, accent, alpha)
        );
        FontRenderer.drawCenteredText(
                batch,
                LocalizationManager.tr("viewmodel.editor.confirm_no"),
                cancelX + btnW * 0.5f,
                btnY + (btnH - FontRenderer.getHeight(11.5f)) * 0.5f,
                11.5f,
                ThemeManager.capsuleText(true, noHover ? 1.0f : 0.0f, alpha)
        );
    }

    private void updateSliderFromMouse(Arm arm, float mouseX, float cardX, float cardW) {
        float trackX = cardX + 11.0f;
        float trackW = Math.max(24.0f, cardW - 22.0f);
        float norm = safeClamp((mouseX - trackX) / trackW, 0.0f, 1.0f);
        float scale = ViewModelModule.MIN_SCALE + norm * (ViewModelModule.MAX_SCALE - ViewModelModule.MIN_SCALE);
        setArmScale(arm, scale);
    }

    @Override
    protected boolean onMouseClicked(float mouseX, float mouseY, int button) {
        this.lastCursorCanvasX = mouseX;
        this.lastCursorCanvasY = mouseY;
        if (closing || button != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            return false;
        }
        updateViewportMetrics();

        if (confirmExitOpen) {
            float bx = (canvasWidth - MODAL_WIDTH) * 0.5f;
            float by = (canvasHeight - MODAL_HEIGHT) * 0.5f;
            float btnW = 116.0f;
            float btnH = 28.0f;
            float gap = 14.0f;
            float yesX = bx + (MODAL_WIDTH - (btnW * 2.0f + gap)) * 0.5f;
            float cancelX = yesX + btnW + gap;
            float btnY = by + MODAL_HEIGHT - 44.0f;

            if (isInside(mouseX, mouseY, yesX, btnY, btnW, btnH)) {
                closeWithTarget(parentScreen);
                return true;
            }
            if (isInside(mouseX, mouseY, cancelX, btnY, btnW, btnH) || !isInside(mouseX, mouseY, bx, by, MODAL_WIDTH, MODAL_HEIGHT)) {
                confirmExitOpen = false;
                return true;
            }
            return true;
        }

        // 0. Верхняя плашка заголовка
        HeaderLayout H = computeHeaderLayout();
        if (isInside(mouseX, mouseY, H.x, H.y, H.w, H.h)) {
            return true;
        }

        // 1. Нижняя панель кнопок (Cancel / Reset / Save)
        BottomLayout L = computeBottomLayout();
        if (isInside(mouseX, mouseY, L.cancelX, L.btnY, L.btnW, L.btnH)) {
            triggerCancel();
            return true;
        }
        if (isInside(mouseX, mouseY, L.resetX, L.btnY, L.btnW, L.btnH)) {
            triggerReset();
            return true;
        }
        if (isInside(mouseX, mouseY, L.saveX, L.btnY, L.btnW, L.btnH)) {
            triggerSaveAndClose();
            return true;
        }
        if (isInside(mouseX, mouseY, L.barX, L.barY, L.barW, L.barH)) {
            return true;
        }

        // 2. Угловые ползунки масштаба рук (Left Hand Size / Right Hand Size)
        if (isInside(mouseX, mouseY, L.leftCardX, L.leftCardY, L.cardW, L.cardH)) {
            activeSliderArm = Arm.LEFT;
            updateSliderFromMouse(Arm.LEFT, mouseX, L.leftCardX, L.cardW);
            return true;
        }
        if (isInside(mouseX, mouseY, L.rightCardX, L.rightCardY, L.cardW, L.cardH)) {
            activeSliderArm = Arm.RIGHT;
            updateSliderFromMouse(Arm.RIGHT, mouseX, L.rightCardX, L.cardW);
            return true;
        }

        // 3. Перемещение предмета зажатием ЛКМ строго в его Bounding Box
        if (mainFrame.isHit(mouseX, mouseY)) {
            startMove(Hand.MAIN_HAND, mouseX, mouseY);
            return true;
        }
        if (offFrame.isHit(mouseX, mouseY)) {
            startMove(Hand.OFF_HAND, mouseX, mouseY);
            return true;
        }

        return true;
    }

    private void startMove(Hand hand, float mx, float my) {
        activeDragHand = hand;
        lastDragMouseX = mx;
        lastDragMouseY = my;
    }

    @Override
    protected boolean onMouseDragged(float mouseX, float mouseY, int button, double deltaX, double deltaY) {
        this.lastCursorCanvasX = mouseX;
        this.lastCursorCanvasY = mouseY;
        if (closing || confirmExitOpen || button != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            return false;
        }

        if (activeSliderArm != null) {
            BottomLayout L = computeBottomLayout();
            if (activeSliderArm == Arm.LEFT) {
                updateSliderFromMouse(Arm.LEFT, mouseX, L.leftCardX, L.cardW);
            } else {
                updateSliderFromMouse(Arm.RIGHT, mouseX, L.rightCardX, L.cardW);
            }
            return true;
        }

        if (activeDragHand == null) {
            return false;
        }

        float dxCanvas = mouseX - lastDragMouseX;
        float dyCanvas = mouseY - lastDragMouseY;
        lastDragMouseX = mouseX;
        lastDragMouseY = mouseY;

        HandScreenFrame frame = activeDragHand == Hand.MAIN_HAND ? mainFrame : offFrame;
        if (!frame.valid) {
            return true;
        }

        // Жёсткое внутреннее ограничение по половинам экрана + свободный ход до внешнего края окна
        float midX = canvasWidth * 0.5f;
        float centerX = (frame.minX + frame.maxX) * 0.5f;
        float outerEdgeMargin = 18.0f;
        float allowedDxCanvas = dxCanvas;
        if (frame.visualArm == Arm.RIGHT) {
            if (dxCanvas < 0.0f) {
                if (frame.minX <= midX + HALF_SCREEN_MARGIN) {
                    allowedDxCanvas = 0.0f;
                } else {
                    allowedDxCanvas = Math.max(dxCanvas, (midX + HALF_SCREEN_MARGIN) - frame.minX);
                }
            } else if (dxCanvas > 0.0f && centerX >= canvasWidth - outerEdgeMargin) {
                allowedDxCanvas = 0.0f;
            }
        } else {
            if (dxCanvas > 0.0f) {
                if (frame.maxX >= midX - HALF_SCREEN_MARGIN) {
                    allowedDxCanvas = 0.0f;
                } else {
                    allowedDxCanvas = Math.min(dxCanvas, (midX - HALF_SCREEN_MARGIN) - frame.maxX);
                }
            } else if (dxCanvas < 0.0f && centerX <= outerEdgeMargin) {
                allowedDxCanvas = 0.0f;
            }
        }

        float safeMaxY = Math.max(64.0f, canvasHeight - 24.0f);
        float clampedTargetAnchorY = safeClamp(frame.anchorY + dyCanvas, 56.0f, safeMaxY);
        float allowedDyCanvas = clampedTargetAnchorY - frame.anchorY;

        float pxX = Math.abs(frame.pxPerUnitX) > 25.0f ? frame.pxPerUnitX : 320.0f;
        float pxY = Math.abs(frame.pxPerUnitY) > 25.0f ? frame.pxPerUnitY : -320.0f;

        float side = frame.visualArm == Arm.RIGHT ? 1.0f : -1.0f;
        float dWorldX = (allowedDxCanvas / pxX) * side;
        float dWorldY = allowedDyCanvas / pxY;
        if (!Float.isFinite(dWorldX)) dWorldX = 0.0f;
        if (!Float.isFinite(dWorldY)) dWorldY = 0.0f;

        if (activeDragHand == Hand.MAIN_HAND) {
            workMainX = safeClamp(workMainX + dWorldX, ViewModelModule.MIN_OFFSET_X, ViewModelModule.MAX_OFFSET_X);
            workMainY = safeClamp(workMainY + dWorldY, ViewModelModule.MIN_OFFSET_Y, ViewModelModule.MAX_OFFSET_Y);
        } else {
            workOffX = safeClamp(workOffX + dWorldX, ViewModelModule.MIN_OFFSET_X, ViewModelModule.MAX_OFFSET_X);
            workOffY = safeClamp(workOffY + dWorldY, ViewModelModule.MIN_OFFSET_Y, ViewModelModule.MAX_OFFSET_Y);
        }
        return true;
    }

    @Override
    protected boolean onMouseReleased(float mouseX, float mouseY, int button) {
        this.lastCursorCanvasX = mouseX;
        this.lastCursorCanvasY = mouseY;
        boolean handled = false;
        if (activeSliderArm != null) {
            activeSliderArm = null;
            handled = true;
        }
        if (activeDragHand != null) {
            activeDragHand = null;
            handled = true;
        }
        return handled;
    }

    @Override
    protected boolean onMouseScrolled(float mouseX, float mouseY, double horizontalAmount, double verticalAmount) {
        this.lastCursorCanvasX = mouseX;
        this.lastCursorCanvasY = mouseY;
        if (closing || confirmExitOpen || isCursorOverUi(mouseX, mouseY)) {
            return true;
        }
        float deltaScale = (float) verticalAmount * 0.05f;
        if (mainFrame.isHit(mouseX, mouseY)) {
            workMainScale = safeClamp(workMainScale + deltaScale, ViewModelModule.MIN_SCALE, ViewModelModule.MAX_SCALE);
            return true;
        }
        if (offFrame.isHit(mouseX, mouseY)) {
            workOffScale = safeClamp(workOffScale + deltaScale, ViewModelModule.MIN_SCALE, ViewModelModule.MAX_SCALE);
            return true;
        }
        return false;
    }

    @Override
    protected boolean onKeyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            triggerCancel();
            return true;
        }
        return false;
    }

    private static boolean isInside(float px, float py, float x, float y, float w, float h) {
        return px >= x && px <= x + w && py >= y && py <= y + h;
    }
}
