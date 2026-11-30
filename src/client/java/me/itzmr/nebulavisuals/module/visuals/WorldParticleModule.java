package me.itzmr.nebulavisuals.module.visuals;

import me.itzmr.nebulavisuals.module.Category;
import me.itzmr.nebulavisuals.module.ModeSetting;
import me.itzmr.nebulavisuals.module.SliderSetting;
import me.itzmr.nebulavisuals.module.VisualModule;

import java.util.List;

/**
 * Модуль {@code WorldParticle} (категория {@link Category#VISUALS}):
 * создаёт атмосферные 3D-частицы в воздухе строго в радиусе до 60 блоков вокруг игрока.
 */
public class WorldParticleModule extends VisualModule {
    public static final String TYPE_FIREFLIES = "Fireflies";
    public static final String TYPE_SNOWFLAKES = "Snowflakes";
    public static final String TYPE_STARS = "Stars";
    public static final String TYPE_SPARKS = "Sparks";
    public static final String TYPE_PETALS = "Petals";

    public static final String COLOR_ACCENT = "Accent";
    public static final String COLOR_RAINBOW = "Rainbow";

    public final ModeSetting particleType = new ModeSetting(
            "Particle Type",
            "Type of ambient 3D particles floating around the player",
            TYPE_FIREFLIES,
            List.of(TYPE_FIREFLIES, TYPE_SNOWFLAKES, TYPE_STARS, TYPE_SPARKS, TYPE_PETALS)
    );
    public final ModeSetting colorMode = new ModeSetting(
            "Color Mode",
            "Choose between global accent color or vibrant HSV rainbow",
            COLOR_ACCENT,
            List.of(COLOR_ACCENT, COLOR_RAINBOW)
    );
    public final SliderSetting amount = new SliderSetting(
            "Amount",
            "Maximum active atmospheric particles around you",
            180.0, 50.0, 1500.0, 10.0, ""
    );
    public final SliderSetting size = new SliderSetting(
            "Size",
            "Scale multiplier of spawned atmospheric 3D particles",
            1.0, 0.5, 2.0, 0.05, "x"
    );

    public WorldParticleModule() {
        super("WorldParticle", "Spawns atmospheric 3D particles in the air around the player", Category.VISUALS, false);
        addSettings(particleType, colorMode, amount, size);
    }
}
