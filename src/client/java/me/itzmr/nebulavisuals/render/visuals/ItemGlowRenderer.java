package me.itzmr.nebulavisuals.render.visuals;

import com.mojang.blaze3d.systems.RenderSystem;
import me.itzmr.nebulavisuals.config.ClientSettings;
import me.itzmr.nebulavisuals.module.ModuleManager;
import me.itzmr.nebulavisuals.module.visuals.ItemGlowModule;
import me.itzmr.nebulavisuals.render.engine2d.screen.ViewModelEditorScreen;
import me.itzmr.nebulavisuals.render.engine2d.shader.ShaderProgram;
import me.itzmr.nebulavisuals.render.engine2d.util.GlStateTracker;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.GlTexture;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL33;
import org.lwjgl.system.MemoryStack;

import java.nio.FloatBuffer;

/**
 * Рендерер контура предметов в руках от 1-го лица для {@link ItemGlowModule} и {@link ViewModelEditorScreen}:
 * <ul>
 *   <li>режим {@code Glow}: мягкое гауссово свечение вокруг границ предмета с аддитивным смешиванием;</li>
 *   <li>режим {@code Border}: чёткая сплошная ({@code Solid}) пиксельно-ровная контурная обводка;</li>
 *   <li>режим выделения в {@link ViewModelEditorScreen}: динамическое акцентное свечение наводимых/перетаскиваемых предметов;</li>
 *   <li>изоляция каждой руки по маске {@code prevMask} позволяет независимо красить левую и правую руку (режим {@code Item}).</li>
 * </ul>
 */
public final class ItemGlowRenderer {
    private static final GlStateTracker STATE_TRACKER = new GlStateTracker();

    private static ShaderProgram extractShader;
    private static ShaderProgram blurShader;
    private static ShaderProgram compositeShader;
    private static ShaderProgram borderShader;

    private static int quadVao = 0;
    private static int quadVbo = 0;
    private static int nearestSampler = 0;
    private static int linearSampler = 0;

    private static int prevMaskFbo = 0;
    private static int prevMaskTex = 0;
    private static int maskFbo = 0;
    private static int maskTex = 0;
    private static int pingFbo = 0;
    private static int pingTex = 0;
    private static int pongFbo = 0;
    private static int pongTex = 0;
    private static int mainDrawFbo = 0;
    private static int boundMainTexId = 0;

    private static int bufWidth = 0;
    private static int bufHeight = 0;
    private static boolean initialized = false;
    private static boolean initFailed = false;

    private static boolean hasPrevMask = false;

    private ItemGlowRenderer() {}

    public static void beginFirstPersonFrame() {
        hasPrevMask = false;
    }

    public static boolean isFirstPersonPipelineNeeded() {
        if (ViewModelEditorScreen.getActiveEditor() != null) {
            return true;
        }
        ItemGlowModule module = ModuleManager.getItemGlowModule();
        return module != null && module.isEnabled();
    }

    public static void recordExcludedMask(MinecraftClient client) {
        if (!isFirstPersonPipelineNeeded() || initFailed || !RenderSystem.isOnRenderThread()
                || client == null || client.getFramebuffer() == null || client.getWindow() == null) {
            return;
        }
        if (!(client.getFramebuffer().getDepthAttachment() instanceof GlTexture depthGlTex) || depthGlTex.isClosed()) {
            return;
        }
        int depthTex = depthGlTex.getGlId();
        int fbW = Math.max(1, client.getWindow().getFramebufferWidth());
        int fbH = Math.max(1, client.getWindow().getFramebufferHeight());
        if (depthTex <= 0) {
            return;
        }
        if (!initialized) {
            initGlResources();
        }
        if (initFailed || extractShader == null || quadVao == 0) {
            return;
        }

        STATE_TRACKER.push();
        try {
            ensureBufferSize(fbW, fbH);
            setupFullscreenState();
            snapshotDepthIntoPrevMask(depthTex, fbW, fbH);
        } finally {
            STATE_TRACKER.pop();
        }
    }

    public static void renderHandContour(MinecraftClient client, Hand hand, @Nullable ItemStack stack) {
        if (initFailed || !isFirstPersonPipelineNeeded() || !RenderSystem.isOnRenderThread()
                || client == null || client.getWindow() == null || client.getFramebuffer() == null) {
            return;
        }
        if (stack == null || stack.isEmpty()) {
            return;
        }

        ViewModelEditorScreen editor = ViewModelEditorScreen.getActiveEditor();
        ItemGlowModule module = ModuleManager.getItemGlowModule();
        if (editor == null && (module == null || !module.isEnabled())) {
            return;
        }

        if (!(client.getFramebuffer().getColorAttachment() instanceof GlTexture colorGlTex)
                || colorGlTex.isClosed()
                || !(client.getFramebuffer().getDepthAttachment() instanceof GlTexture depthGlTex)
                || depthGlTex.isClosed()) {
            return;
        }

        int mainColorTex = colorGlTex.getGlId();
        int depthTex = depthGlTex.getGlId();
        int texW = colorGlTex.getWidth(0);
        int texH = colorGlTex.getHeight(0);
        int fbW = texW > 0 ? texW : client.getWindow().getFramebufferWidth();
        int fbH = texH > 0 ? texH : client.getWindow().getFramebufferHeight();
        if (mainColorTex <= 0 || depthTex <= 0 || fbW <= 0 || fbH <= 0
                || !GL11.glIsTexture(mainColorTex) || !GL11.glIsTexture(depthTex)) {
            return;
        }

        if (!initialized) {
            initGlResources();
        }
        if (initFailed || extractShader == null || blurShader == null || compositeShader == null
                || borderShader == null || quadVao == 0) {
            return;
        }

        int argb;
        boolean solidBorder;
        float intensity;
        float radius;
        float editorHoverAlpha = 1.0f;

        if (editor != null) {
            // В редакторе ViewModelEditorScreen Border-обводка плавно появляется и затухает по leftHoverAlpha / rightHoverAlpha
            editorHoverAlpha = editor.getHandHoverAlpha(hand);
            if (editorHoverAlpha <= 0.01f) {
                if (hasPrevMask) {
                    STATE_TRACKER.push();
                    try {
                        ensureBufferSize(fbW, fbH);
                        setupFullscreenState();
                        snapshotDepthIntoPrevMask(depthTex, fbW, fbH);
                    } finally {
                        STATE_TRACKER.pop();
                    }
                } else {
                    recordExcludedMask(client);
                }
                return;
            }
            argb = ClientSettings.getAccentColor();
            solidBorder = true;
            intensity = 1.0f;
            radius = editor.isHandDragging(hand) ? 2.5f : 2.0f;
        } else {
            argb = module.resolveGlowArgb(stack);
            solidBorder = ItemGlowModule.STYLE_BORDER.equals(module.style.getValue());
            intensity = Math.clamp(module.glowIntensity.getValue().floatValue(), 0.2f, 2.0f);
            radius = Math.clamp(module.glowRadius.getValue().floatValue(), 1.0f, 5.0f);
        }

        float a = ((argb >>> 24) & 0xFF) / 255.0f;
        float r = ((argb >>> 16) & 0xFF) / 255.0f;
        float g = ((argb >>> 8) & 0xFF) / 255.0f;
        float b = (argb & 0xFF) / 255.0f;
        if (a <= 0.01f) {
            a = 1.0f;
        }
        if (editor != null) {
            a *= editorHoverAlpha;
        }

        float resScale = Math.max(0.75f, fbH / 720.0f);

        STATE_TRACKER.push();
        GL13.glActiveTexture(GL13.GL_TEXTURE1);
        int prevSampler1 = GL11.glGetInteger(GL33.GL_SAMPLER_BINDING);
        int prevTex1 = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        try {
            boolean resized = ensureBufferSize(fbW, fbH);
            setupFullscreenState();

            if (resized || boundMainTexId != mainColorTex) {
                GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, mainDrawFbo);
                GL30.glFramebufferTexture2D(GL30.GL_DRAW_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, mainColorTex, 0);
                boundMainTexId = mainColorTex;
            } else {
                GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, mainDrawFbo);
            }
            if (GL30.glCheckFramebufferStatus(GL30.GL_DRAW_FRAMEBUFFER) != GL30.GL_FRAMEBUFFER_COMPLETE) {
                boundMainTexId = 0;
                return;
            }

            // 1. Выделяем силуэт ТОЛЬКО текущей руки/предмета (исключая предыдущую руку и пустую руку)
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, maskFbo);
            GL11.glViewport(0, 0, fbW, fbH);
            extractShader.bind();
            extractShader.setUniform1i("uDepthTex", 0);
            extractShader.setUniform1i("uPrevMaskTex", 1);
            extractShader.setUniform1i("uHasPrevMask", hasPrevMask ? 1 : 0);

            GL13.glActiveTexture(GL13.GL_TEXTURE0);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, depthTex);
            GL33.glBindSampler(0, nearestSampler);

            GL13.glActiveTexture(GL13.GL_TEXTURE1);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, hasPrevMask ? prevMaskTex : depthTex);
            GL33.glBindSampler(1, nearestSampler);

            GL30.glBindVertexArray(quadVao);
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 6);

            if (solidBorder) {
                // 2A. Режим Border: сплошная пиксельно-ровная обводка без размытия и градиента
                GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, mainDrawFbo);
                GL11.glViewport(0, 0, fbW, fbH);
                GL11.glEnable(GL11.GL_BLEND);
                GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);

                borderShader.bind();
                borderShader.setUniform1i("uMaskTex", 0);
                borderShader.setUniform2f("uTexelSize", 1.0f / fbW, 1.0f / fbH);
                borderShader.setUniform1f("uRadiusPx", Math.clamp(radius * resScale, 1.0f, 10.0f));
                borderShader.setUniform4f("uColor", r, g, b, a);
                borderShader.setUniform1f("uIntensity", intensity);

                GL13.glActiveTexture(GL13.GL_TEXTURE0);
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, maskTex);
                GL33.glBindSampler(0, nearestSampler);

                GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 6);
            } else {
                // 2B. Режим Glow: многопроходный сепарабельный блюр + аддитивный контур вокруг предмета
                float stepX = (radius * resScale) / fbW;
                float stepY = (radius * resScale) / fbH;

                blurShader.bind();
                blurShader.setUniform1i("uTex", 0);
                GL13.glActiveTexture(GL13.GL_TEXTURE0);
                GL33.glBindSampler(0, linearSampler);

                runBlurPass(maskTex, pingFbo, stepX * 0.55f, 0.0f);
                runBlurPass(pingTex, pongFbo, 0.0f, stepY * 0.55f);
                runBlurPass(pongTex, pingFbo, stepX, 0.0f);
                runBlurPass(pingTex, pongFbo, 0.0f, stepY);

                GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, mainDrawFbo);
                GL11.glViewport(0, 0, fbW, fbH);
                GL11.glEnable(GL11.GL_BLEND);
                GL11.glBlendFunc(GL11.GL_ONE, GL11.GL_ONE);

                compositeShader.bind();
                compositeShader.setUniform1i("uMaskTex", 0);
                compositeShader.setUniform1i("uGlowTex", 1);
                compositeShader.setUniform4f("uColor", r, g, b, a);
                compositeShader.setUniform1f("uIntensity", intensity);

                GL13.glActiveTexture(GL13.GL_TEXTURE0);
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, maskTex);
                GL33.glBindSampler(0, nearestSampler);

                GL13.glActiveTexture(GL13.GL_TEXTURE1);
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, pongTex);
                GL33.glBindSampler(1, linearSampler);

                GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 6);
            }

            // 3. Сохраняем накопленную маску глубины перед рендером следующей руки
            GL11.glDisable(GL11.GL_BLEND);
            snapshotDepthIntoPrevMask(depthTex, fbW, fbH);
            GL30.glBindVertexArray(0);
        } finally {
            GL13.glActiveTexture(GL13.GL_TEXTURE1);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex1);
            GL33.glBindSampler(1, prevSampler1);
            STATE_TRACKER.pop();
        }
    }

    private static void snapshotDepthIntoPrevMask(int depthTex, int fbW, int fbH) {
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, prevMaskFbo);
        GL11.glViewport(0, 0, fbW, fbH);

        extractShader.bind();
        extractShader.setUniform1i("uDepthTex", 0);
        extractShader.setUniform1i("uPrevMaskTex", 1);
        extractShader.setUniform1i("uHasPrevMask", 0);

        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, depthTex);
        GL33.glBindSampler(0, nearestSampler);

        GL30.glBindVertexArray(quadVao);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 6);
        hasPrevMask = true;
    }

    private static void runBlurPass(int sourceTex, int targetFbo, float dirX, float dirY) {
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, targetFbo);
        blurShader.setUniform2f("uDirection", dirX, dirY);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, sourceTex);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 6);
    }

    private static void setupFullscreenState() {
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        GL11.glDisable(GL11.GL_STENCIL_TEST);
        GL11.glDisable(GL11.GL_COLOR_LOGIC_OP);
        GL11.glDepthMask(false);
        GL11.glColorMask(true, true, true, true);
    }

    private static void initGlResources() {
        initialized = true;
        try {
            extractShader = ShaderProgram.fromResources(
                    "/assets/nebulavisuals/shaders/item_glow_quad.vsh",
                    "/assets/nebulavisuals/shaders/item_glow_extract.fsh"
            );
            blurShader = ShaderProgram.fromResources(
                    "/assets/nebulavisuals/shaders/item_glow_quad.vsh",
                    "/assets/nebulavisuals/shaders/item_glow_blur.fsh"
            );
            compositeShader = ShaderProgram.fromResources(
                    "/assets/nebulavisuals/shaders/item_glow_quad.vsh",
                    "/assets/nebulavisuals/shaders/item_glow_composite.fsh"
            );
            borderShader = ShaderProgram.fromResources(
                    "/assets/nebulavisuals/shaders/item_glow_quad.vsh",
                    "/assets/nebulavisuals/shaders/item_glow_border.fsh"
            );
        } catch (Throwable t) {
            initFailed = true;
            return;
        }

        nearestSampler = GL33.glGenSamplers();
        GL33.glSamplerParameteri(nearestSampler, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL33.glSamplerParameteri(nearestSampler, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GL33.glSamplerParameteri(nearestSampler, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL33.glSamplerParameteri(nearestSampler, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);

        linearSampler = GL33.glGenSamplers();
        GL33.glSamplerParameteri(linearSampler, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL33.glSamplerParameteri(linearSampler, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL33.glSamplerParameteri(linearSampler, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL33.glSamplerParameteri(linearSampler, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);

        quadVao = GL30.glGenVertexArrays();
        quadVbo = GL15.glGenBuffers();
        GL30.glBindVertexArray(quadVao);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, quadVbo);

        float[] quad = {
                -1.0f, -1.0f, 0.0f, 0.0f,
                 1.0f, -1.0f, 1.0f, 0.0f,
                 1.0f,  1.0f, 1.0f, 1.0f,
                -1.0f, -1.0f, 0.0f, 0.0f,
                 1.0f,  1.0f, 1.0f, 1.0f,
                -1.0f,  1.0f, 0.0f, 1.0f
        };
        try (MemoryStack stack = MemoryStack.stackPush()) {
            FloatBuffer fb = stack.floats(quad);
            GL15.glBufferData(GL15.GL_ARRAY_BUFFER, fb, GL15.GL_STATIC_DRAW);
        }
        GL20.glEnableVertexAttribArray(0);
        GL20.glVertexAttribPointer(0, 2, GL11.GL_FLOAT, false, 16, 0);
        GL20.glEnableVertexAttribArray(1);
        GL20.glVertexAttribPointer(1, 2, GL11.GL_FLOAT, false, 16, 8);
        GL30.glBindVertexArray(0);

        prevMaskFbo = GL30.glGenFramebuffers();
        maskFbo = GL30.glGenFramebuffers();
        pingFbo = GL30.glGenFramebuffers();
        pongFbo = GL30.glGenFramebuffers();
        mainDrawFbo = GL30.glGenFramebuffers();
    }

    private static boolean ensureBufferSize(int width, int height) {
        if (bufWidth == width && bufHeight == height
                && prevMaskTex != 0 && maskTex != 0 && pingTex != 0 && pongTex != 0) {
            return false;
        }
        bufWidth = width;
        bufHeight = height;

        prevMaskTex = rebuildColorFbo(prevMaskFbo, prevMaskTex, width, height);
        maskTex = rebuildColorFbo(maskFbo, maskTex, width, height);
        pingTex = rebuildColorFbo(pingFbo, pingTex, width, height);
        pongTex = rebuildColorFbo(pongFbo, pongTex, width, height);
        return true;
    }

    private static int rebuildColorFbo(int fbo, int oldTex, int width, int height) {
        if (oldTex != 0) {
            GL11.glDeleteTextures(oldTex);
        }
        int tex = GL11.glGenTextures();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, tex);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, width, height, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, 0L);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);

        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbo);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, tex, 0);
        return tex;
    }
}
