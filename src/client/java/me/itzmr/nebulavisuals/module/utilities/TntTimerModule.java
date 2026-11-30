package me.itzmr.nebulavisuals.module.utilities;

import me.itzmr.nebulavisuals.module.Category;
import me.itzmr.nebulavisuals.module.VisualModule;

/**
 * Модуль {@code TNT Timer} (категория {@link Category#UTILITIES}):
 * отображает полупрозрачную плашку обратного отсчёта в секундах над каждым зажжённым {@code TntEntity}
 * напрямую на основе серверного {@code getFuse()}, корректно работая с любым кастомным временем взрыва.
 */
public class TntTimerModule extends VisualModule {
    public TntTimerModule() {
        super(
                "TNT Timer",
                "Show live countdown timer badges above primed TNT entities",
                Category.UTILITIES,
                false
        );
    }
}
