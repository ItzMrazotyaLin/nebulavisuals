package me.itzmr.nebulavisuals.module.visuals;

import me.itzmr.nebulavisuals.config.ClientSettings;
import me.itzmr.nebulavisuals.module.BooleanSetting;
import me.itzmr.nebulavisuals.module.Category;
import me.itzmr.nebulavisuals.module.ColorSetting;
import me.itzmr.nebulavisuals.module.ModeSetting;
import me.itzmr.nebulavisuals.module.SliderSetting;
import me.itzmr.nebulavisuals.module.VisualModule;
import me.itzmr.nebulavisuals.render.visuals.ItemColorResolver;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.MathHelper;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Модуль {@code ItemGlow} (категория {@link Category#VISUALS}):
 * рисует мягкое внешнее свечение ({@code Glow}) или сплошную пиксельно-ровную обводку ({@code Border})
 * контура предметов в руках с поддержкой цвета клиента, динамического цвета предмета ({@code Item}) или палитры.
 */
public class ItemGlowModule extends VisualModule {
    public static final String STYLE_GLOW = "Glow";
    public static final String STYLE_BORDER = "Border";

    public static final String COLOR_ACCENT = "Accent";
    public static final String COLOR_ITEM = "Item";
    public static final String COLOR_CUSTOM = "Custom";

    public final ModeSetting style = new ModeSetting(
            "Style",
            "Outline rendering style (soft blurred Glow or crisp solid Border)",
            STYLE_GLOW,
            List.of(STYLE_GLOW, STYLE_BORDER)
    );
    public final ModeSetting colorMode = new ModeSetting(
            "Color Mode",
            "Use client Accent Color, dynamic dominant Item color, or Custom color",
            COLOR_ACCENT,
            List.of(COLOR_ACCENT, COLOR_ITEM, COLOR_CUSTOM)
    );
    public final ColorSetting customColor = new ColorSetting(
            "Glow Color",
            "Custom color for the held item glow outline",
            0xFF8B5CF6,
            false,
            () -> COLOR_CUSTOM.equals(colorMode.getValue())
    );
    public final SliderSetting glowIntensity = new SliderSetting(
            "Glow Intensity",
            "Brightness / opacity of the item contour",
            1.0, 0.2, 2.0, 0.05, "x"
    );
    public final SliderSetting glowRadius = new SliderSetting(
            "Glow Radius",
            "Spread radius or thickness of the item contour",
            2.5, 1.0, 5.0, 0.1, ""
    );
    public final BooleanSetting thirdPerson = new BooleanSetting(
            "Third Person",
            "Also apply contour glow to held items rendered in third-person view",
            false
    );

    public ItemGlowModule() {
        super(
                "ItemGlow",
                "Soft glow or solid border outline around held items without covering textures",
                Category.VISUALS,
                false
        );
        addSettings(style, colorMode, customColor, glowIntensity, glowRadius, thirdPerson);
    }

    public int resolveGlowArgb(@Nullable ItemStack stack) {
        String mode = colorMode.getValue();
        if (COLOR_ITEM.equals(mode)) {
            return ItemColorResolver.resolveDominantColor(stack);
        }
        if (COLOR_CUSTOM.equals(mode)) {
            if (customColor.isRainbow()) {
                float hue = (float) ((System.nanoTime() / 4_000_000_000.0) % 1.0);
                if (hue < 0.0f) hue += 1.0f;
                int a = (customColor.getAlpha() & 0xFF) << 24;
                return (a != 0 ? a : 0xFF000000) | (MathHelper.hsvToRgb(hue, 0.86f, 1.0f) & 0x00FFFFFF);
            }
            Integer val = customColor.getValue();
            return val != null ? val : 0xFF8B5CF6;
        }
        return ClientSettings.getAccentColor();
    }
}
