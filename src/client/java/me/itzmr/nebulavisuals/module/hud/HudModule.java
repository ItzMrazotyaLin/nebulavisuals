package me.itzmr.nebulavisuals.module.hud;

import me.itzmr.nebulavisuals.config.ConfigManager;
import me.itzmr.nebulavisuals.module.Category;
import me.itzmr.nebulavisuals.module.VisualModule;
import net.minecraft.client.MinecraftClient;

/**
 * Базовый класс перетаскиваемого HUD-модуля Nebula Visuals.
 * Хранит нормализованные относительные координаты {@code relX / relY} в диапазоне {@code [0.0f .. 1.0f]}
 * для стабильной привязки к краям экрана при переключении разрешения и полноэкранного режима ({@code F11}).
 */
public abstract class HudModule extends VisualModule {
    public static final float MIN_HUD_SCALE = 0.5f;
    public static final float MAX_HUD_SCALE = 2.5f;

    private final float defaultRelX;
    private final float defaultRelY;
    private final float defaultScale;
    private float relX;
    private float relY;
    private float hudScale;

    private float lastRenderedX;
    private float lastRenderedY;
    private float lastWidth;
    private float lastHeight;
    private float lastCanvasW = -1.0f;
    private float lastCanvasH = -1.0f;

    protected HudModule(String name, String description, boolean defaultEnabled, float defaultRelX, float defaultRelY) {
        this(name, description, defaultEnabled, defaultRelX, defaultRelY, 1.0f);
    }

    protected HudModule(String name, String description, boolean defaultEnabled,
                        float defaultRelX, float defaultRelY, float defaultScale) {
        super(name, description, Category.HUD, defaultEnabled);
        this.defaultRelX = Math.clamp(defaultRelX, 0.0f, 1.0f);
        this.defaultRelY = Math.clamp(defaultRelY, 0.0f, 1.0f);
        this.defaultScale = Math.clamp(defaultScale, MIN_HUD_SCALE, MAX_HUD_SCALE);
        this.relX = this.defaultRelX;
        this.relY = this.defaultRelY;
        this.hudScale = this.defaultScale;
        this.lastRenderedX = 8.0f;
        this.lastRenderedY = 8.0f;
        this.lastWidth = 120.0f;
        this.lastHeight = 28.0f;
    }

    public float getDefaultHudScale() {
        return defaultScale;
    }

    public float getDefaultRelX() {
        return defaultRelX;
    }

    public float getDefaultRelY() {
        return defaultRelY;
    }

    public void resetHudToDefault() {
        setRelativePosition(defaultRelX, defaultRelY);
        setHudScale(defaultScale);
    }

    public float getRelX() {
        return relX;
    }

    public float getRelY() {
        return relY;
    }

    public void setRelativePosition(float relX, float relY) {
        float clampedX = Math.clamp(relX, 0.0f, 1.0f);
        float clampedY = Math.clamp(relY, 0.0f, 1.0f);
        if (Math.abs(this.relX - clampedX) > 1e-5f || Math.abs(this.relY - clampedY) > 1e-5f) {
            this.relX = clampedX;
            this.relY = clampedY;
            ConfigManager.markDirty();
        }
    }

    public void setPositionFromCanvas(float x, float y, float canvasW, float canvasH, float elementW, float elementH) {
        float spanX = Math.max(1.0f, canvasW - elementW);
        float spanY = Math.max(1.0f, canvasH - elementH);
        setRelativePosition(x / spanX, y / spanY);
    }

    public float resolveCanvasX(float canvasW, float elementW, float margin) {
        float maxX = Math.max(margin, canvasW - elementW - margin);
        float spanX = Math.max(0.0f, canvasW - elementW);
        return Math.clamp(relX * spanX, margin, maxX);
    }

    public float resolveCanvasY(float canvasH, float elementH, float margin) {
        float maxY = Math.max(margin, canvasH - elementH - margin);
        float spanY = Math.max(0.0f, canvasH - elementH);
        return Math.clamp(relY * spanY, margin, maxY);
    }

    public boolean checkViewportChanged(float canvasW, float canvasH) {
        boolean changed = lastCanvasW > 0.0f
                && (Math.abs(lastCanvasW - canvasW) > 0.5f || Math.abs(lastCanvasH - canvasH) > 0.5f);
        lastCanvasW = canvasW;
        lastCanvasH = canvasH;
        return changed;
    }

    public float getHudScale() {
        return hudScale;
    }

    public void setHudScale(float scale) {
        float clamped = Math.clamp(scale, MIN_HUD_SCALE, MAX_HUD_SCALE);
        if (Math.abs(this.hudScale - clamped) > 1e-4f) {
            this.hudScale = clamped;
            ConfigManager.markDirty();
        }
    }

    public void updateRenderedBounds(float x, float y, float width, float height) {
        this.lastRenderedX = x;
        this.lastRenderedY = y;
        this.lastWidth = width;
        this.lastHeight = height;
    }

    public float getLastRenderedX() {
        return lastRenderedX;
    }

    public float getLastRenderedY() {
        return lastRenderedY;
    }

    public float getLastWidth() {
        return lastWidth;
    }

    public float getLastHeight() {
        return lastHeight;
    }

    public void render(MinecraftClient mc) {
        if (mc == null || mc.player == null || mc.world == null) return;
    }

    public void tick(MinecraftClient mc) {
        if (mc == null || mc.player == null || mc.world == null) return;
    }

    public void resetState() {
        this.lastCanvasW = -1.0f;
        this.lastCanvasH = -1.0f;
    }
}
