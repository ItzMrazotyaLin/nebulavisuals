package me.itzmr.nebulavisuals.module.visuals;

import me.itzmr.nebulavisuals.module.ActionSetting;
import me.itzmr.nebulavisuals.module.BooleanSetting;
import me.itzmr.nebulavisuals.module.Category;
import me.itzmr.nebulavisuals.module.VisualModule;
import me.itzmr.nebulavisuals.render.engine2d.screen.ViewModelEditorScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.MathHelper;

/**
 * Модуль {@code ViewModel} (категория {@link Category#VISUALS}):
 * визуальная настройка позиции и масштаба обеих рук от первого лица через {@link ViewModelEditorScreen}
 * и переключение зеркалирования рук ({@code Swap Hands}).
 */
public class ViewModelModule extends VisualModule {
    public static final float MIN_OFFSET_X = -1.35f;
    public static final float MAX_OFFSET_X = 1.35f;
    public static final float MIN_OFFSET_Y = -0.75f;
    public static final float MAX_OFFSET_Y = 0.75f;
    public static final float MIN_SCALE = 0.45f;
    public static final float MAX_SCALE = 1.65f;

    public final ActionSetting editor = new ActionSetting(
            "Editor",
            "Open visual interactive editor for first-person hand positions and scales",
            "Open Editor",
            () -> {
                MinecraftClient client = MinecraftClient.getInstance();
                if (client != null) {
                    client.setScreen(new ViewModelEditorScreen(client.currentScreen));
                }
            }
    );
    public final BooleanSetting swapHands = new BooleanSetting(
            "Swap Hands",
            "Visually swap right and left hands on the screen",
            false
    );

    // Скрытые от UI слайдеров параметры смещения и масштаба рук (редактируются через ViewModelEditorScreen и сохраняются в JSON)
    private double mainHandX = 0.0;
    private double mainHandY = 0.0;
    private double mainHandScale = 1.0;

    private double offHandX = 0.0;
    private double offHandY = 0.0;
    private double offHandScale = 1.0;

    public ViewModelModule() {
        super("ViewModel", "Customize first-person hand position, swap, and visual editor", Category.VISUALS, false);
        addSettings(editor, swapHands);
    }

    public static float sanitizeClamp(double value, float min, float max, float fallback) {
        if (!Double.isFinite(value)) {
            return fallback;
        }
        return MathHelper.clamp((float) value, min, max);
    }

    public float getMainHandX() {
        return sanitizeClamp(mainHandX, MIN_OFFSET_X, MAX_OFFSET_X, 0.0f);
    }

    public float getMainHandY() {
        return sanitizeClamp(mainHandY, MIN_OFFSET_Y, MAX_OFFSET_Y, 0.0f);
    }

    public float getMainHandScale() {
        return sanitizeClamp(mainHandScale, MIN_SCALE, MAX_SCALE, 1.0f);
    }

    public float getOffHandX() {
        return sanitizeClamp(offHandX, MIN_OFFSET_X, MAX_OFFSET_X, 0.0f);
    }

    public float getOffHandY() {
        return sanitizeClamp(offHandY, MIN_OFFSET_Y, MAX_OFFSET_Y, 0.0f);
    }

    public float getOffHandScale() {
        return sanitizeClamp(offHandScale, MIN_SCALE, MAX_SCALE, 1.0f);
    }

    public void setMainHandTransform(double x, double y, double scale) {
        this.mainHandX = sanitizeClamp(x, MIN_OFFSET_X, MAX_OFFSET_X, 0.0f);
        this.mainHandY = sanitizeClamp(y, MIN_OFFSET_Y, MAX_OFFSET_Y, 0.0f);
        this.mainHandScale = sanitizeClamp(scale, MIN_SCALE, MAX_SCALE, 1.0f);
    }

    public void setOffHandTransform(double x, double y, double scale) {
        this.offHandX = sanitizeClamp(x, MIN_OFFSET_X, MAX_OFFSET_X, 0.0f);
        this.offHandY = sanitizeClamp(y, MIN_OFFSET_Y, MAX_OFFSET_Y, 0.0f);
        this.offHandScale = sanitizeClamp(scale, MIN_SCALE, MAX_SCALE, 1.0f);
    }

    public void resetTransformsToDefault() {
        this.mainHandX = 0.0;
        this.mainHandY = 0.0;
        this.mainHandScale = 1.0;
        this.offHandX = 0.0;
        this.offHandY = 0.0;
        this.offHandScale = 1.0;
    }

    @Override
    public void resetToDefault() {
        super.resetToDefault();
        resetTransformsToDefault();
    }
}
