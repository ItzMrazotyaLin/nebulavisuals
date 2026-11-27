package me.itzmr.nebulavisuals.render.engine2d.util;

import me.itzmr.nebulavisuals.render.engine2d.batch.RenderBatch2D;
import me.itzmr.nebulavisuals.render.engine2d.font.MsdfFont;
import me.itzmr.nebulavisuals.render.engine2d.font.MsdfGlyph;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL21;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;

/**
 * Атлас векторных иконок Nebula Visuals на базе MSDF-атласа {@code assets/nebulavisuals/png/icons.png} + {@code icons.json}.
 * Поддерживает точное геометрическое центрирование, плавный поворот и программный fallback {@code 128x64} (тайлы 64x64).
 */
public final class IconAtlas {
    public enum Icon {
        PLUS(0xE145, 0),        // 57669: add / create
        MINUS(0xE15B, 1),       // 57691: remove
        SAVE(0xE161, 0),        // 57697: save / overwrite
        VISIBILITY(0xE8F4, 0),  // 59636: visibility (Visuals)
        HUD(0xE3B4, 0),         // 58292: center_focus_strong (HUD)
        PALETTE(0xE40A, 0),     // 58378: palette (Utilities)
        FUN(0xEA65, 0),         // procedural cosmic sparkle (Fun)
        SETTINGS(0xE8B8, 0),    // 59576: settings (Settings)
        BOLT(0xE3E7, 0),        // 58343: bolt (Optimization)
        FOLDER(0xE2C7, 0),      // 58055: folder (Configs)
        REFRESH(0xE5D5, 0),     // 58837: refresh
        RESET(0xE8B3, 0),       // 59571: reset to defaults
        DELETE(0xE872, 1),      // 59506: delete
        RENAME(0xE3C9, 0),      // 58313: edit / rename
        LOAD(0xE2C4, 0),        // 58052: download / load
        INFO(0xE88E, 0),        // 59534: info (About)
        PERSON(0xE7FD, 0),      // 59389: person (Singleplayer)
        GROUP(0xE7EF, 0),       // 59375: group (Multiplayer)
        ACCOUNT_CIRCLE(0xE853, 0), // 59475: account_circle (Accounts)
        EXIT(0xE879, 1),        // 59513: exit_to_app (Exit)
        APPS(0xE5C3, 0),        // 58819: apps (Mods)
        CHECK(0xE5CA, 0),       // 58826
        CLOSE(0xE5CD, 1),       // 58829
        CHEVRON_UP(0xE5CE, 1),  // 58830
        CHEVRON_DOWN(0xE5CF, 0);// 58831

        final int unicode;
        final int fallbackTileX;

        Icon(int unicode, int fallbackTileX) {
            this.unicode = unicode;
            this.fallbackTileX = fallbackTileX;
        }
    }

    private static final String FONTS_ICONS_JSON = "/assets/nebulavisuals/fonts/icons.json";
    private static final String FONTS_ICONS_PNG = "/assets/nebulavisuals/fonts/icons.png";
    private static final String PNG_ICONS_JSON = "/assets/nebulavisuals/png/icons.json";
    private static final String PNG_ICONS_PNG = "/assets/nebulavisuals/png/icons.png";

    private static MsdfFont msdfIcons;
    private static int fallbackTexId = 0;
    private static int funTexId = 0;
    private static boolean initialized = false;

    private IconAtlas() {}

    public static synchronized void init() {
        if (initialized) return;
        initialized = true;
        try {
            if (IconAtlas.class.getResource(FONTS_ICONS_JSON) != null
                    && IconAtlas.class.getResource(FONTS_ICONS_PNG) != null) {
                msdfIcons = new MsdfFont(FONTS_ICONS_JSON, FONTS_ICONS_PNG);
            } else {
                msdfIcons = new MsdfFont(PNG_ICONS_JSON, PNG_ICONS_PNG);
            }
        } catch (Exception e) {
            System.err.println("[NebulaVisuals] WARN: Failed to load MSDF icons atlas (" + PNG_ICONS_PNG + "), generating fallback 128x64 RGBA texture: " + e.getMessage());
            createFallbackAtlas();
        }
        createFunTexture();
    }

    public static boolean hasGlyph(Icon icon) {
        if (!initialized) init();
        if (icon == null) return false;
        if (icon == Icon.FUN) return true;
        return msdfIcons != null && msdfIcons.getGlyph(icon.unicode) != null;
    }

    /**
     * Рисует иконку строго по центру (centerX, centerY) с поддержкой угла поворота (в радианах).
     */
    public static void drawIcon(RenderBatch2D batch, Icon icon, float centerX, float centerY, float size, float angleRad, int argbColor) {
        if (!initialized) init();
        if (icon == null || batch == null) return;

        if (icon == Icon.FUN) {
            if (funTexId == 0) {
                createFunTexture();
            }
            if (funTexId != 0) {
                float half = size * 0.5f;
                if (angleRad == 0.0f) {
                    batch.drawTexturedRect(funTexId, centerX - half, centerY - half, size, size, 0.0f, 0.0f, 1.0f, 1.0f, argbColor);
                } else {
                    batch.drawRotatedTexturedRect(funTexId, centerX, centerY, size, size, (float) Math.toDegrees(angleRad), 0.0f, 0.0f, 1.0f, 1.0f, argbColor);
                }
                return;
            }
        }

        if (msdfIcons != null) {
            MsdfGlyph g = msdfIcons.getGlyph(icon.unicode);
            if (g != null && g.hasPlaneBounds() && g.hasAtlasBounds()) {
                float pw = Math.max(0.001f, g.planeRight() - g.planeLeft());
                float ph = Math.max(0.001f, g.planeTop() - g.planeBottom());
                float maxDim = Math.max(pw, ph);
                float halfW = (pw / maxDim) * size * 0.5f;
                float halfH = (ph / maxDim) * size * 0.5f;

                int aw = msdfIcons.getAtlasWidth();
                int ah = msdfIcons.getAtlasHeight();
                float u0 = g.atlasLeft() / aw;
                float u1 = g.atlasRight() / aw;
                float v0;
                float v1;
                if (msdfIcons.isYOriginBottom()) {
                    v0 = (ah - g.atlasTop()) / (float) ah;
                    v1 = (ah - g.atlasBottom()) / (float) ah;
                } else {
                    v0 = g.atlasTop() / (float) ah;
                    v1 = g.atlasBottom() / (float) ah;
                }

                float cos = angleRad == 0.0f ? 1.0f : (float) Math.cos(angleRad);
                float sin = angleRad == 0.0f ? 0.0f : (float) Math.sin(angleRad);

                float tlX = centerX + (-halfW * cos - (-halfH) * sin);
                float tlY = centerY + (-halfW * sin + (-halfH) * cos);
                float blX = centerX + (-halfW * cos - halfH * sin);
                float blY = centerY + (-halfW * sin + halfH * cos);
                float brX = centerX + (halfW * cos - halfH * sin);
                float brY = centerY + (halfW * sin + halfH * cos);
                float trX = centerX + (halfW * cos - (-halfH) * sin);
                float trY = centerY + (halfW * sin + (-halfH) * cos);

                batch.setMsdfPxRange(msdfIcons.getDistanceRange());
                batch.drawMsdfQuad(
                        msdfIcons.getTextureId(),
                        tlX, tlY, blX, blY, brX, brY, trX, trY,
                        u0, v0, u1, v1,
                        msdfIcons.getDistanceRange(),
                        argbColor
                );
                return;
            }
        }

        if (fallbackTexId == 0) {
            createFallbackAtlas();
        }
        if (fallbackTexId != 0) {
            float u0 = icon.fallbackTileX * 0.5f;
            float u1 = u0 + 0.5f;
            float half = size * 0.5f;
            batch.drawTexturedRect(fallbackTexId, centerX - half, centerY - half, size, size, u0, 0.0f, u1, 1.0f, argbColor);
        }
    }

    public static void drawIcon(RenderBatch2D batch, Icon icon, float centerX, float centerY, float size, int argbColor) {
        drawIcon(batch, icon, centerX, centerY, size, 0.0f, argbColor);
    }

    private static void createFallbackAtlas() {
        if (fallbackTexId != 0) return;
        int w = 128;
        int h = 64;
        ByteBuffer buf = MemoryUtil.memAlloc(w * h * 4);
        try {
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int tileX = x / 64;
                    int lx = x % 64;
                    int ly = y;
                    float dx = Math.abs(lx - 31.5f);
                    float dy = Math.abs(ly - 31.5f);

                    boolean horizBar = dx <= 16.0f && dy <= 3.0f;
                    boolean vertBar = tileX == 0 && dy <= 16.0f && dx <= 3.0f;
                    byte a = (horizBar || vertBar) ? (byte) 255 : (byte) 0;
                    buf.put((byte) 255).put((byte) 255).put((byte) 255).put(a);
                }
            }
            buf.flip();

            int prevActiveTex = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
            GL13.glActiveTexture(GL13.GL_TEXTURE0);
            int prevTex2D = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            int prevPbo = GL11.glGetInteger(GL21.GL_PIXEL_UNPACK_BUFFER_BINDING);
            int prevUnpackAlign = GL11.glGetInteger(GL11.GL_UNPACK_ALIGNMENT);
            int prevUnpackRowLen = GL11.glGetInteger(GL11.GL_UNPACK_ROW_LENGTH);
            int prevUnpackSkipPx = GL11.glGetInteger(GL11.GL_UNPACK_SKIP_PIXELS);
            int prevUnpackSkipRows = GL11.glGetInteger(GL11.GL_UNPACK_SKIP_ROWS);

            try {
                GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, 0);
                GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 4);
                GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, 0);
                GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, 0);
                GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, 0);

                fallbackTexId = GL11.glGenTextures();
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, fallbackTexId);
                GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, w, h, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buf);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_BASE_LEVEL, 0);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, 0);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
            } finally {
                GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, prevUnpackAlign);
                GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, prevUnpackRowLen);
                GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, prevUnpackSkipPx);
                GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, prevUnpackSkipRows);
                GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, prevPbo);
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex2D);
                GL13.glActiveTexture(prevActiveTex);
            }
        } finally {
            MemoryUtil.memFree(buf);
        }
    }

    private static void createFunTexture() {
        if (funTexId != 0) return;
        int s = 64;
        ByteBuffer buf = MemoryUtil.memAlloc(s * s * 4);
        try {
            for (int y = 0; y < s; y++) {
                for (int x = 0; x < s; x++) {
                    // Главная 4-лучевая звезда-искра (astroid) + малая искра в правом верхнем углу
                    double dx1 = Math.abs(x + 0.5 - 27.0) / 21.0;
                    double dy1 = Math.abs(y + 0.5 - 35.0) / 21.0;
                    double d1 = Math.pow(dx1, 0.58) + Math.pow(dy1, 0.58);
                    double a1 = Math.clamp((1.0 - d1) * 5.2, 0.0, 1.0);

                    double dx2 = Math.abs(x + 0.5 - 49.0) / 9.5;
                    double dy2 = Math.abs(y + 0.5 - 15.0) / 9.5;
                    double d2 = Math.pow(dx2, 0.58) + Math.pow(dy2, 0.58);
                    double a2 = Math.clamp((1.0 - d2) * 3.8, 0.0, 1.0);

                    double a = Math.max(a1, a2);
                    byte alphaByte = (byte) Math.clamp(Math.round(a * 255.0), 0, 255);
                    buf.put((byte) 255).put((byte) 255).put((byte) 255).put(alphaByte);
                }
            }
            buf.flip();

            int prevActiveTex = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
            GL13.glActiveTexture(GL13.GL_TEXTURE0);
            int prevTex2D = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            int prevPbo = GL11.glGetInteger(GL21.GL_PIXEL_UNPACK_BUFFER_BINDING);
            int prevUnpackAlign = GL11.glGetInteger(GL11.GL_UNPACK_ALIGNMENT);
            int prevUnpackRowLen = GL11.glGetInteger(GL11.GL_UNPACK_ROW_LENGTH);
            int prevUnpackSkipPx = GL11.glGetInteger(GL11.GL_UNPACK_SKIP_PIXELS);
            int prevUnpackSkipRows = GL11.glGetInteger(GL11.GL_UNPACK_SKIP_ROWS);

            try {
                GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, 0);
                GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 4);
                GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, 0);
                GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, 0);
                GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, 0);

                funTexId = GL11.glGenTextures();
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, funTexId);
                GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, s, s, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buf);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_BASE_LEVEL, 0);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, 0);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
            } finally {
                GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, prevUnpackAlign);
                GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, prevUnpackRowLen);
                GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, prevUnpackSkipPx);
                GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, prevUnpackSkipRows);
                GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, prevPbo);
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex2D);
                GL13.glActiveTexture(prevActiveTex);
            }
        } finally {
            MemoryUtil.memFree(buf);
        }
    }

    public static synchronized void cleanup() {
        if (msdfIcons != null) {
            msdfIcons.close();
            msdfIcons = null;
        }
        if (fallbackTexId != 0) {
            GL11.glDeleteTextures(fallbackTexId);
            fallbackTexId = 0;
        }
        if (funTexId != 0) {
            GL11.glDeleteTextures(funTexId);
            funTexId = 0;
        }
        initialized = false;
    }
}
