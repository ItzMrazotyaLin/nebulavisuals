package me.itzmr.nebulavisuals.module.utilities;

import me.itzmr.nebulavisuals.module.BooleanSetting;
import me.itzmr.nebulavisuals.module.Category;
import me.itzmr.nebulavisuals.module.ModeSetting;
import me.itzmr.nebulavisuals.module.VisualModule;

import java.util.List;

/**
 * Модуль NoRender (категория Utilities): отключает мешающие оверлеи экрана, визуальные эффекты и тряску в портале.
 */
public class NoRenderModule extends VisualModule {
    public static final String PORTAL_OFF = "Off";
    public static final String PORTAL_NO_SHAKE = "No Shake";
    public static final String PORTAL_FULL = "Full";

    public final BooleanSetting noFireOverlay = new BooleanSetting(
            "No Fire Overlay",
            "Hide blinding first-person fire overlay while burning",
            true
    );
    public final BooleanSetting noTotemAnimation = new BooleanSetting(
            "No Totem Animation",
            "Hide 3D floating totem animation on pop (keeps sound and particles)",
            true
    );
    public final BooleanSetting noHurtCam = new BooleanSetting(
            "No Hurt Cam",
            "Disable camera shake tilt when taking damage",
            true
    );
    public final BooleanSetting noPumpkinVignette = new BooleanSetting(
            "No Pumpkin & Vignette",
            "Hide pumpkin blur and dark vignette screen overlays",
            true
    );
    public final BooleanSetting noEffects = new BooleanSetting(
            "No Effects",
            "Disable nausea camera wobble, blindness/darkness fog, and slowness FOV zoom",
            false
    );
    public final BooleanSetting noSprintFov = new BooleanSetting(
            "No Sprint FOV",
            "Block dynamic FOV widening from sprinting or speed boost",
            false
    );
    public final ModeSetting noPortalEffects = new ModeSetting(
            "No Portal Effects",
            "Control Nether portal camera distortion and purple screen overlay",
            PORTAL_OFF,
            List.of(PORTAL_OFF, PORTAL_NO_SHAKE, PORTAL_FULL)
    );

    public NoRenderModule() {
        super(
                "NoRender",
                "Disable obstructing screen overlays, negative effects, and portal wobble",
                Category.UTILITIES,
                false
        );
        addSettings(noFireOverlay, noTotemAnimation, noHurtCam, noPumpkinVignette, noEffects, noSprintFov, noPortalEffects);
    }

    public boolean shouldCancelFire() {
        return isEnabled() && Boolean.TRUE.equals(noFireOverlay.getValue());
    }

    public boolean shouldCancelTotem() {
        return isEnabled() && Boolean.TRUE.equals(noTotemAnimation.getValue());
    }

    public boolean shouldCancelHurtCam() {
        return isEnabled() && Boolean.TRUE.equals(noHurtCam.getValue());
    }

    public boolean shouldCancelOverlays() {
        return isEnabled() && Boolean.TRUE.equals(noPumpkinVignette.getValue());
    }

    public boolean shouldCancelEffects() {
        return isEnabled() && Boolean.TRUE.equals(noEffects.getValue());
    }

    public boolean shouldCancelSprintFov() {
        return isEnabled() && Boolean.TRUE.equals(noSprintFov.getValue());
    }

    public boolean shouldCancelPortalShake() {
        if (!isEnabled()) {
            return false;
        }
        String mode = noPortalEffects.getValue();
        return PORTAL_NO_SHAKE.equals(mode) || PORTAL_FULL.equals(mode);
    }

    public boolean shouldCancelPortalOverlay() {
        return isEnabled() && PORTAL_FULL.equals(noPortalEffects.getValue());
    }
}
