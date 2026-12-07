package me.itzmr.nebulavisuals.render.engine2d;

/**
 * Доступ к немедленному сбросу очереди команд рендера рук в {@code GameRenderer}.
 */
public interface GameRendererAccess {
    void nebulavisuals$flushHandCommands();
}
