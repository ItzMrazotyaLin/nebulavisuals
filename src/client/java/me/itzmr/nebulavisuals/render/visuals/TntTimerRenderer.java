package me.itzmr.nebulavisuals.render.visuals;

import me.itzmr.nebulavisuals.module.ModuleManager;
import me.itzmr.nebulavisuals.module.utilities.TntTimerModule;
import me.itzmr.nebulavisuals.render.engine2d.NebulaRenderEngine;
import me.itzmr.nebulavisuals.render.engine2d.batch.RenderBatch2D;
import me.itzmr.nebulavisuals.render.engine2d.font.FontRenderer;
import me.itzmr.nebulavisuals.render.engine2d.screen.NebulaScreen;
import me.itzmr.nebulavisuals.render.engine2d.util.ColorUtil;
import me.itzmr.nebulavisuals.render.engine3d.Camera3D;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.TntEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;

/**
 * Рендерер бейджей обратного отсчёта над зажжёнными {@link TntEntity} для {@link TntTimerModule}.
 * Использует реальное значение {@code tnt.getFuse()} напрямую с сервера (поддерживает любое кастомное время взрыва).
 */
public final class TntTimerRenderer {
    private static final double MAX_RENDER_DIST_SQ = 72.0 * 72.0;
    private static final Map<Integer, Integer> INITIAL_FUSES = new HashMap<>();
    private static final float[] SCREEN_POS = new float[2];
    private static int pruneTick = 0;

    private TntTimerRenderer() {}

    public static void resetState() {
        INITIAL_FUSES.clear();
        pruneTick = 0;
    }

    public static void renderOverlays(MinecraftClient client) {
        if (client == null || client.world == null || client.player == null || client.getWindow() == null) {
            INITIAL_FUSES.clear();
            return;
        }
        TntTimerModule module = ModuleManager.getTntTimerModule();
        if (module == null || !module.isEnabled() || client.options.hudHidden || client.currentScreen != null) {
            if (module == null || !module.isEnabled()) {
                INITIAL_FUSES.clear();
            }
            return;
        }
        if (!Camera3D.hasCapturedMatrices() || !NebulaRenderEngine.isInitialized() || !FontRenderer.hasDefaultFont()) {
            return;
        }

        int fbW = Math.max(1, client.getWindow().getFramebufferWidth());
        int fbH = Math.max(1, client.getWindow().getFramebufferHeight());
        float uiScale = NebulaScreen.computeHudBaseScale(fbW, fbH);
        float canvasW = fbW / uiScale;
        float canvasH = fbH / uiScale;
        float tickProgress = Camera3D.getTickProgress();

        RenderBatch2D batch = NebulaRenderEngine.getBatch();
        boolean batchStarted = false;

        pruneTick++;
        if ((pruneTick & 63) == 0 && !INITIAL_FUSES.isEmpty()) {
            Iterator<Integer> it = INITIAL_FUSES.keySet().iterator();
            while (it.hasNext()) {
                if (client.world.getEntityById(it.next()) == null) {
                    it.remove();
                }
            }
        }

        try {
            for (Entity entity : client.world.getEntities()) {
                if (!(entity instanceof TntEntity tnt) || !tnt.isAlive()) {
                    continue;
                }
                if (tnt.squaredDistanceTo(client.player) > MAX_RENDER_DIST_SQ) {
                    continue;
                }

                int fuseTicks = Math.max(0, tnt.getFuse());
                int maxFuse = INITIAL_FUSES.compute(tnt.getId(), (id, prev) ->
                        prev == null ? Math.max(fuseTicks, 20) : Math.max(prev, fuseTicks));

                float exactTicks = Math.max(0.0f, fuseTicks - tickProgress);
                float seconds = exactTicks / 20.0f;
                float ratio = maxFuse > 0 ? MathHelper.clamp(exactTicks / maxFuse, 0.0f, 1.0f) : 0.0f;

                Vec3d pos = tnt.getLerpedPos(tickProgress);
                double anchorY = pos.y + tnt.getHeight() + 0.36;
                if (!Camera3D.worldToScreen(pos.x, anchorY, pos.z, canvasW, canvasH, SCREEN_POS)) {
                    continue;
                }
                float sx = SCREEN_POS[0];
                float sy = SCREEN_POS[1];
                if (sx < -60.0f || sx > canvasW + 60.0f || sy < -60.0f || sy > canvasH + 60.0f) {
                    continue;
                }

                if (!batchStarted) {
                    batch.begin(canvasW, canvasH, uiScale);
                    batchStarted = true;
                }

                int badgeColor = resolveFuseColor(ratio, seconds);
                String text = String.format(Locale.ROOT, "%.1fs", seconds);
                float fontSize = 11.0f;
                float textW = FontRenderer.getWidth(text, fontSize);
                float textH = FontRenderer.getHeight(fontSize);
                float pillW = textW + 14.0f;
                float pillH = textH + 8.0f;
                float px = sx - pillW * 0.5f;
                float py = sy - pillH * 0.5f;

                int bg = ColorUtil.argb(195, 14, 16, 22);
                int border = ColorUtil.withAlpha(badgeColor, 0.88f);
                batch.drawShadow(px, py, pillW, pillH, 6.0f, 6.0f, 0x55000000);
                batch.drawRoundedRectWithOutline(px, py, pillW, pillH, 6.0f, bg, 1.0f, border);
                FontRenderer.drawCenteredText(batch, text, sx, py + (pillH - textH) * 0.5f, fontSize, badgeColor);
            }
        } finally {
            if (batchStarted) {
                batch.end();
            }
        }
    }

    private static int resolveFuseColor(float ratio, float seconds) {
        int green = 0xFF4ADE80;
        int yellow = 0xFFFACC15;
        int red = 0xFFF87171;
        // Комбинируем долю оставшегося запала и абсолютный порог перед взрывом
        float urgency = Math.min(ratio, MathHelper.clamp(seconds / 4.0f, 0.0f, 1.0f));
        if (urgency >= 0.5f) {
            return ColorUtil.lerp(yellow, green, (urgency - 0.5f) * 2.0f);
        }
        return ColorUtil.lerp(red, yellow, urgency * 2.0f);
    }
}
