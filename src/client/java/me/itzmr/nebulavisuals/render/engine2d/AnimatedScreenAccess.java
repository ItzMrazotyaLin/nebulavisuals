package me.itzmr.nebulavisuals.render.engine2d;

/**
 * Доступ к состоянию анимации открытия и закрытия экрана из {@code ScreenMixin}.
 */
public interface AnimatedScreenAccess {
    boolean nebulavisuals$isScaleActive();

    float nebulavisuals$getScale();

    float nebulavisuals$getEasedAlpha();

    boolean nebulavisuals$isClosing();

    boolean nebulavisuals$isForceClosing();

    boolean nebulavisuals$canAnimateClose();

    void nebulavisuals$startClosing();

    void nebulavisuals$abortClosing();
}
