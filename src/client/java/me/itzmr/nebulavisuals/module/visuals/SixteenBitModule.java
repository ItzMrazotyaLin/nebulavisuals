package me.itzmr.nebulavisuals.module.visuals;

import me.itzmr.nebulavisuals.module.BooleanSetting;
import me.itzmr.nebulavisuals.module.Category;
import me.itzmr.nebulavisuals.module.VisualModule;

/**
 * Фановый модуль {@code 16-bit} (категория {@link Category#FUN}):
 * ретро-режим Windows 3.0 / 3.1 с 16-цветной VGA-палитрой, матрицей дизеринга Байера 4x4,
 * лёгким снижением разрешения и опциональной эмуляцией лагов старого ПК (8–14 FPS).
 */
public class SixteenBitModule extends VisualModule {
    public final BooleanSetting lagSimulation = new BooleanSetting(
            "Lag Simulation",
            "Simulate choppy 1992 PC framerate (~8-14 FPS with random micro-freezes)",
            true
    );

    public SixteenBitModule() {
        super(
                "16-bit",
                "Windows 3.1 16-color VGA dithering shader with optional 1992 PC lag simulation",
                Category.FUN,
                false
        );
        addSettings(lagSimulation);
    }
}
