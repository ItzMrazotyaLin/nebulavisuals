package me.itzmr.nebulavisuals.module.visuals;

import me.itzmr.nebulavisuals.config.ClientSettings;
import me.itzmr.nebulavisuals.module.Category;
import me.itzmr.nebulavisuals.module.ColorSetting;
import me.itzmr.nebulavisuals.module.ModeSetting;
import me.itzmr.nebulavisuals.module.ModuleManager;
import me.itzmr.nebulavisuals.module.VisualModule;
import me.itzmr.nebulavisuals.module.optimization.AnimationsCullingModule;
import net.minecraft.util.math.MathHelper;
import org.joml.Vector4f;

import java.util.List;

/**
 * Модуль {@code CustomEnchant} (категория {@link Category#VISUALS}):
 * позволяет кастомизировать цвет перелива (блика) зачарований на броне, предметах в руках и в инвентаре,
 * корректно интегрируясь с {@link AnimationsCullingModule}.
 */
public class CustomEnchantModule extends VisualModule {
    public static final String COLOR_MODE_ACCENT = "Accent";
    public static final String COLOR_MODE_CUSTOM = "Custom";
    public static final String COLOR_MODE_RAINBOW = "Rainbow";

    public final ModeSetting colorMode = new ModeSetting(
            "Color Mode",
            "Selects how enchantment glint color is determined",
            COLOR_MODE_ACCENT,
            List.of(COLOR_MODE_ACCENT, COLOR_MODE_CUSTOM, COLOR_MODE_RAINBOW)
    );
    public final ColorSetting enchantColor = new ColorSetting(
            "Enchant Color",
            "Custom color applied to enchantment glint",
            0xFF9355FF,
            false,
            () -> COLOR_MODE_CUSTOM.equals(colorMode.getValue())
    );

    public CustomEnchantModule() {
        super("CustomEnchant", "Customizes enchantment glint color on armor, held items, and inventory items", Category.VISUALS, false);
        addSettings(colorMode, enchantColor);
    }

    public static boolean shouldOverrideGlint() {
        CustomEnchantModule module = ModuleManager.getCustomEnchantModule();
        if (module == null || !module.isEnabled()) {
            return false;
        }
        AnimationsCullingModule culling = ModuleManager.getAnimationsCullingModule();
        return culling == null || !culling.shouldDisableEnchantGlint();
    }

    public static int getActiveGlintRgb() {
        CustomEnchantModule module = ModuleManager.getCustomEnchantModule();
        if (module == null) {
            return ClientSettings.getAccentColor() & 0x00FFFFFF;
        }
        String selected = module.colorMode.getValue();
        if (COLOR_MODE_RAINBOW.equals(selected) || (COLOR_MODE_CUSTOM.equals(selected) && module.enchantColor.isRainbow())) {
            float hue = (float) ((System.nanoTime() / 4_000_000_000.0) % 1.0);
            if (hue < 0.0f) hue += 1.0f;
            return MathHelper.hsvToRgb(hue, 0.86f, 1.0f) & 0x00FFFFFF;
        }
        if (COLOR_MODE_CUSTOM.equals(selected)) {
            return module.enchantColor.getValue() & 0x00FFFFFF;
        }
        return ClientSettings.getAccentColor() & 0x00FFFFFF;
    }

    public static Vector4f createGlintColorModulator(float alpha) {
        int rgb = getActiveGlintRgb();
        float r = ((rgb >> 16) & 0xFF) / 255.0f;
        float g = ((rgb >> 8) & 0xFF) / 255.0f;
        float b = (rgb & 0xFF) / 255.0f;
        return new Vector4f(r, g, b, alpha);
    }
}
