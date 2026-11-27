package me.itzmr.nebulavisuals.module.visuals;

import me.itzmr.nebulavisuals.module.BooleanSetting;
import me.itzmr.nebulavisuals.module.Category;
import me.itzmr.nebulavisuals.module.ModeSetting;
import me.itzmr.nebulavisuals.module.VisualModule;

import java.util.List;

/**
 * Модуль {@code KillEffects} (категория {@link Category#VISUALS}):
 * объединяет анимированные 3D-эффекты на модели погибшего игрока или моба
 * ({@code Fall & Fade}, {@code Ragdoll Launch}, {@code Ascension}, {@code Shatter / Shrink})
 * и классические 3D-эффекты ({@code Lightning}, {@code Particles Burst}, {@code Soul Rise},
 * {@code Helix Vortex}, {@code Shockwave Nova}).
 */
public class KillEffectsModule extends VisualModule {
    public static final String MODE_FALL_FADE = "Fall & Fade";
    public static final String MODE_RAGDOLL_LAUNCH = "Ragdoll Launch";
    public static final String MODE_ASCENSION = "Ascension";
    public static final String MODE_SHATTER_SHRINK = "Shatter / Shrink";

    public static final String MODE_LIGHTNING = "Lightning";
    public static final String MODE_PARTICLES_BURST = "Particles Burst";
    public static final String MODE_SOUL_RISE = "Soul Rise";
    public static final String MODE_HELIX_VORTEX = "Helix Vortex";
    public static final String MODE_SHOCKWAVE_NOVA = "Shockwave Nova";

    public final ModeSetting mode = new ModeSetting(
            "Mode",
            "3D death visual effect style",
            MODE_FALL_FADE,
            List.of(
                    MODE_FALL_FADE,
                    MODE_RAGDOLL_LAUNCH,
                    MODE_ASCENSION,
                    MODE_SHATTER_SHRINK,
                    MODE_LIGHTNING,
                    MODE_PARTICLES_BURST,
                    MODE_SOUL_RISE,
                    MODE_HELIX_VORTEX,
                    MODE_SHOCKWAVE_NOVA
            )
    );
    public final BooleanSetting onlyPlayers = new BooleanSetting(
            "Only Players",
            "Trigger kill effects only when players die",
            false
    );

    public KillEffectsModule() {
        super("KillEffects", "Spawns animated 3D death visuals on dying entities", Category.VISUALS, false);
        addSettings(mode, onlyPlayers);
    }
}
