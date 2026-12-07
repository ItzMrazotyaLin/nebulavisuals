package me.itzmr.nebulavisuals.render.engine2d.screen;

import me.itzmr.nebulavisuals.config.ClientSettings;
import me.itzmr.nebulavisuals.config.ThemeManager;
import me.itzmr.nebulavisuals.render.engine2d.batch.RenderBatch2D;
import me.itzmr.nebulavisuals.render.engine2d.font.FontRenderer;
import me.itzmr.nebulavisuals.render.engine2d.util.ColorUtil;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.glfw.GLFW;

/**
 * Переиспользуемое капсульное текстовое поле для 2D-экранов Nebula Visuals
 * (поддержка выделения мышью, Ctrl+A/C/X/V, горизонтального скроллинга и произвольного текста).
 */
public final class NebulaTextInput {
    private final int maxLength;
    private final StringBuilder text = new StringBuilder();
    private int cursorIndex = 0;
    private int selectionAnchor = 0;
    private boolean focused = false;
    private boolean draggingSelection = false;
    private float caretTimer = 0.0f;
    private long lastClickMs = 0L;
    private int clickStreak = 0;
    private float lastRenderTextSize = 12.2f;
    private float lastRenderPadX = 14.0f;

    public NebulaTextInput(int maxLength) {
        this.maxLength = Math.max(1, maxLength);
    }

    public String getText() {
        return text.toString();
    }

    public void setText(String value) {
        text.setLength(0);
        if (value != null && !value.isEmpty()) {
            String trimmed = value.length() > maxLength ? value.substring(0, maxLength) : value;
            text.append(trimmed);
        }
        cursorIndex = text.length();
        selectionAnchor = cursorIndex;
        caretTimer = 0.0f;
    }

    public void setFocused(boolean focused) {
        this.focused = focused;
        if (!focused) {
            draggingSelection = false;
        } else {
            caretTimer = 0.0f;
        }
    }

    public boolean isFocused() {
        return focused;
    }

    public void tick(float dt) {
        caretTimer += dt;
    }

    public void render(RenderBatch2D batch,
                       float x, float y, float w, float h,
                       String placeholder, boolean errorFlash,
                       float cx, float cy, float scale, float alpha,
                       float canvasW, float canvasH, float mouseX) {
        renderCompact(batch, x, y, w, h, placeholder, errorFlash, 12.2f, 14.0f, h * 0.5f,
                cx, cy, scale, alpha, canvasW, canvasH, mouseX);
    }

    public void renderCompact(RenderBatch2D batch,
                              float x, float y, float w, float h,
                              String placeholder, boolean errorFlash,
                              float textSize, float padX, float radius,
                              float cx, float cy, float scale, float alpha,
                              float canvasW, float canvasH, float mouseX) {
        this.lastRenderTextSize = textSize;
        this.lastRenderPadX = padX;
        if (draggingSelection) {
            cursorIndex = findCharIndexAtMouse(x, w, mouseX);
            caretTimer = 0.0f;
        }

        int accent = NebulaUiHelper.getMenuAccent();
        float uiOpacity = ClientSettings.getUiOpacity();
        int borderColor = errorFlash
                ? ColorUtil.withAlpha(0xFFEF4444, 0.85f * alpha)
                : (focused
                        ? ColorUtil.withAlpha(accent, 0.82f * alpha)
                        : ThemeManager.subtleBorder(alpha));

        float rad = radius * scale;
        batch.drawRoundedRectWithOutline(
                scaleCoord(x, cx, scale), scaleCoord(y, cy, scale),
                w * scale, h * scale, rad,
                ThemeManager.inputBg(uiOpacity, alpha),
                1.0f * scale, borderColor
        );

        float clipX = x + padX;
        float clipW = Math.max(14.0f, w - padX * 2.0f);
        float textY = y + (h - FontRenderer.getHeight(textSize)) * 0.5f;

        String raw = text.toString();
        float cursorOffset = FontRenderer.getWidth(raw.substring(0, Math.min(cursorIndex, raw.length())), textSize);
        float scrollX = Math.max(0.0f, cursorOffset - (clipW - 6.0f));
        float drawTextX = clipX - scrollX;
        float vPad = Math.min(4.0f, h * 0.18f);

        batch.beginScissor(
                scaleCoord(clipX - 2.0f, cx, scale),
                scaleCoord(y + 2.0f, cy, scale),
                (clipW + 4.0f) * scale,
                Math.max(4.0f, h - 4.0f) * scale,
                canvasW, canvasH
        );

        if (raw.isEmpty()) {
            if (placeholder != null && !placeholder.isEmpty()) {
                FontRenderer.drawText(
                        batch, placeholder,
                        scaleCoord(clipX, cx, scale), scaleCoord(textY, cy, scale),
                        textSize * scale,
                        ThemeManager.textMuted(0.75f * alpha)
                );
            }
        } else {
            if (focused && hasSelection()) {
                int s0 = Math.min(cursorIndex, selectionAnchor);
                int s1 = Math.max(cursorIndex, selectionAnchor);
                float sx0 = drawTextX + FontRenderer.getWidth(raw.substring(0, s0), textSize);
                float sx1 = drawTextX + FontRenderer.getWidth(raw.substring(0, s1), textSize);
                batch.drawRoundedRect(
                        scaleCoord(sx0, cx, scale),
                        scaleCoord(y + vPad, cy, scale),
                        Math.max(2.0f, sx1 - sx0) * scale,
                        Math.max(4.0f, h - vPad * 2.0f) * scale,
                        3.0f * scale,
                        ColorUtil.withAlpha(accent, 0.35f * alpha)
                );
            }
            FontRenderer.drawText(
                    batch, raw,
                    scaleCoord(drawTextX, cx, scale), scaleCoord(textY, cy, scale),
                    textSize * scale,
                    ThemeManager.textPrimary(alpha)
            );
        }

        if (focused && (caretTimer % 1.0f) < 0.55f) {
            float caretX = drawTextX + cursorOffset;
            batch.drawRect(
                    scaleCoord(caretX, cx, scale),
                    scaleCoord(y + vPad, cy, scale),
                    1.3f * scale,
                    Math.max(4.0f, h - vPad * 2.0f) * scale,
                    ColorUtil.withAlpha(accent, 0.95f * alpha)
            );
        }

        batch.endScissor();
    }

    public boolean mouseClicked(float mouseX, float mouseY, float x, float y, float w, float h) {
        boolean inside = mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h;
        if (!inside) {
            focused = false;
            draggingSelection = false;
            return false;
        }
        focused = true;
        caretTimer = 0.0f;

        long now = System.currentTimeMillis();
        clickStreak = (now - lastClickMs < 350L) ? (clickStreak + 1) : 1;
        lastClickMs = now;

        if (clickStreak >= 2 && !text.isEmpty()) {
            selectionAnchor = 0;
            cursorIndex = text.length();
            draggingSelection = false;
        } else {
            int idx = findCharIndexAtMouse(x, w, mouseX);
            cursorIndex = idx;
            selectionAnchor = idx;
            draggingSelection = true;
        }
        return true;
    }

    public void mouseReleased() {
        draggingSelection = false;
    }

    public boolean keyPressed(int keyCode, int modifiers, MinecraftClient client) {
        if (!focused) return false;
        boolean ctrl = (modifiers & GLFW.GLFW_MOD_CONTROL) != 0;
        boolean shift = (modifiers & GLFW.GLFW_MOD_SHIFT) != 0;

        if (ctrl) {
            if (keyCode == GLFW.GLFW_KEY_A) {
                selectionAnchor = 0;
                cursorIndex = text.length();
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_C) {
                if (hasSelection() && client != null && client.keyboard != null) {
                    int s0 = Math.min(cursorIndex, selectionAnchor);
                    int s1 = Math.max(cursorIndex, selectionAnchor);
                    client.keyboard.setClipboard(text.substring(s0, s1));
                }
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_X) {
                if (hasSelection() && client != null && client.keyboard != null) {
                    int s0 = Math.min(cursorIndex, selectionAnchor);
                    int s1 = Math.max(cursorIndex, selectionAnchor);
                    client.keyboard.setClipboard(text.substring(s0, s1));
                    deleteSelection();
                }
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_V) {
                if (client != null && client.keyboard != null) {
                    String clip = client.keyboard.getClipboard();
                    if (clip != null && !clip.isEmpty()) {
                        insertText(clip);
                    }
                }
                return true;
            }
        }

        switch (keyCode) {
            case GLFW.GLFW_KEY_BACKSPACE -> {
                if (hasSelection()) {
                    deleteSelection();
                } else if (cursorIndex > 0) {
                    if (ctrl) {
                        text.delete(0, cursorIndex);
                        cursorIndex = 0;
                        selectionAnchor = 0;
                    } else {
                        text.deleteCharAt(cursorIndex - 1);
                        cursorIndex--;
                        selectionAnchor = cursorIndex;
                    }
                }
                caretTimer = 0.0f;
                return true;
            }
            case GLFW.GLFW_KEY_DELETE -> {
                if (hasSelection()) {
                    deleteSelection();
                } else if (cursorIndex < text.length()) {
                    text.deleteCharAt(cursorIndex);
                }
                caretTimer = 0.0f;
                return true;
            }
            case GLFW.GLFW_KEY_LEFT -> {
                if (hasSelection() && !shift) {
                    cursorIndex = Math.min(cursorIndex, selectionAnchor);
                    selectionAnchor = cursorIndex;
                } else {
                    cursorIndex = Math.max(0, cursorIndex - 1);
                    if (!shift) selectionAnchor = cursorIndex;
                }
                caretTimer = 0.0f;
                return true;
            }
            case GLFW.GLFW_KEY_RIGHT -> {
                if (hasSelection() && !shift) {
                    cursorIndex = Math.max(cursorIndex, selectionAnchor);
                    selectionAnchor = cursorIndex;
                } else {
                    cursorIndex = Math.min(text.length(), cursorIndex + 1);
                    if (!shift) selectionAnchor = cursorIndex;
                }
                caretTimer = 0.0f;
                return true;
            }
            case GLFW.GLFW_KEY_HOME -> {
                cursorIndex = 0;
                if (!shift) selectionAnchor = cursorIndex;
                caretTimer = 0.0f;
                return true;
            }
            case GLFW.GLFW_KEY_END -> {
                cursorIndex = text.length();
                if (!shift) selectionAnchor = cursorIndex;
                caretTimer = 0.0f;
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    public boolean charTyped(char chr, int modifiers) {
        if (!focused || (modifiers & GLFW.GLFW_MOD_CONTROL) != 0) return false;
        if (chr < 32 || chr == 127) return false;
        insertText(String.valueOf(chr));
        return true;
    }

    private void insertText(String raw) {
        StringBuilder clean = new StringBuilder();
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c >= 32 && c != 127) {
                clean.append(c);
            }
        }
        if (clean.isEmpty()) return;
        if (hasSelection()) {
            deleteSelection();
        }
        int rem = maxLength - text.length();
        if (rem <= 0) return;
        String toInsert = clean.length() > rem ? clean.substring(0, rem) : clean.toString();
        text.insert(cursorIndex, toInsert);
        cursorIndex += toInsert.length();
        selectionAnchor = cursorIndex;
        caretTimer = 0.0f;
    }

    private boolean hasSelection() {
        return cursorIndex != selectionAnchor;
    }

    private void deleteSelection() {
        if (!hasSelection()) return;
        int s0 = Math.min(cursorIndex, selectionAnchor);
        int s1 = Math.max(cursorIndex, selectionAnchor);
        text.delete(s0, s1);
        cursorIndex = s0;
        selectionAnchor = s0;
    }

    private int findCharIndexAtMouse(float fieldX, float fieldW, float mouseX) {
        float textSize = this.lastRenderTextSize;
        float padX = this.lastRenderPadX;
        float clipX = fieldX + padX;
        float clipW = Math.max(14.0f, fieldW - padX * 2.0f);
        String raw = text.toString();
        float cursorOffset = FontRenderer.getWidth(raw.substring(0, Math.min(cursorIndex, raw.length())), textSize);
        float scrollX = Math.max(0.0f, cursorOffset - (clipW - 6.0f));
        float relX = mouseX - (clipX - scrollX);
        if (relX <= 0.0f || raw.isEmpty()) return 0;
        float prevW = 0.0f;
        for (int i = 1; i <= raw.length(); i++) {
            float w = FontRenderer.getWidth(raw.substring(0, i), textSize);
            if (relX < (prevW + w) * 0.5f) {
                return i - 1;
            }
            prevW = w;
        }
        return raw.length();
    }

    private static float scaleCoord(float coord, float center, float scale) {
        return center + (coord - center) * scale;
    }
}
