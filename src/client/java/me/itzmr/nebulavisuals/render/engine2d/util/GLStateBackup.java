package me.itzmr.nebulavisuals.render.engine2d.util;

/**
 * Строгий RAII-хранитель состояния OpenGL 3.3+ ({@code GL_FRAMEBUFFER_BINDING},
 * {@code GL_VERTEX_ARRAY_BINDING}, {@code GL_ARRAY_BUFFER_BINDING},
 * {@code GL_ELEMENT_ARRAY_BUFFER_BINDING}, {@code GL_CURRENT_PROGRAM}, {@code GL_ACTIVE_TEXTURE},
 * PBO и sampler/viewport-состояний) для безопасной изоляции кастомного рендера UI и блюра.
 */
public final class GLStateBackup extends GlStateTracker implements AutoCloseable {
    private boolean pushed = false;

    @Override
    public void push() {
        super.push();
        pushed = true;
    }

    @Override
    public void pop() {
        if (!pushed) {
            return;
        }
        pushed = false;
        super.pop();
    }

    @Override
    public void close() {
        pop();
    }
}
