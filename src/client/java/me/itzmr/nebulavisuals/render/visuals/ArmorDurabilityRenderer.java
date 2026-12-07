package me.itzmr.nebulavisuals.render.visuals;

import me.itzmr.nebulavisuals.module.ModuleManager;
import me.itzmr.nebulavisuals.module.visuals.ArmorDurabilityModule;
import me.itzmr.nebulavisuals.render.engine2d.NebulaRenderEngine;
import me.itzmr.nebulavisuals.render.engine2d.batch.RenderBatch2D;
import me.itzmr.nebulavisuals.render.engine2d.font.FontRenderer;
import me.itzmr.nebulavisuals.render.engine2d.screen.NebulaScreen;
import me.itzmr.nebulavisuals.render.engine2d.screen.ViewModelEditorScreen;
import me.itzmr.nebulavisuals.render.engine2d.util.ColorUtil;
import me.itzmr.nebulavisuals.render.engine3d.Camera3D;
import me.itzmr.nebulavisuals.render.hud.TargetHudRenderer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Рендерер модуля {@link ArmorDurabilityModule}:
 * проецирует крупную, контрастно обведённую прочность надетых элементов брони
 * ТОЛЬКО на активной боевой цели ({@code On Armor} или {@code Beside Player}).
 */
public final class ArmorDurabilityRenderer {
    private static final double MAX_DIST_SQ = 64.0 * 64.0;
    private static final long COMBAT_TRACKER_TIMEOUT_NS = 12_000_000_000L; // 12 секунд боя
    private static final float FONT_SCALE_MULTIPLIER = 1.45f;

    private static final EquipmentSlot[] SLOTS = {
            EquipmentSlot.HEAD,
            EquipmentSlot.CHEST,
            EquipmentSlot.LEGS,
            EquipmentSlot.FEET
    };
    private static final float[] SLOT_HEIGHT_FRACTIONS = {
            0.88f, // Head / шлем
            0.63f, // Chest / нагрудник
            0.35f, // Legs / поножи
            0.11f  // Feet / ботинки
    };

    private static final float[] SCREEN_XY = new float[2];
    private static final Matrix4f INV_VIEW = new Matrix4f();
    private static final Vector3f CAM_RIGHT = new Vector3f();
    private static final Vector3f CAM_FORWARD = new Vector3f();

    private ArmorDurabilityRenderer() {}

    public static void renderOverlays(MinecraftClient client) {
        if (client == null || client.world == null || client.player == null || client.getWindow() == null) {
            return;
        }
        ArmorDurabilityModule module = ModuleManager.getArmorDurabilityModule();
        if (module == null || !module.isEnabled() || client.options.hudHidden) {
            return;
        }
        if (client.currentScreen instanceof ViewModelEditorScreen) {
            return;
        }
        if (client.currentScreen != null && !(client.currentScreen instanceof ChatScreen)) {
            return;
        }
        if (!Camera3D.hasCapturedMatrices() || !Camera3D.isValidFrame()
                || !NebulaRenderEngine.isInitialized() || !FontRenderer.hasDefaultFont()) {
            return;
        }

        PlayerEntity combatTarget = TargetHudRenderer.resolveExtendedCombatTarget(client, COMBAT_TRACKER_TIMEOUT_NS);
        if (combatTarget == null || combatTarget == client.player || !combatTarget.isAlive() || combatTarget.isSpectator()) {
            return;
        }

        float tickProgress = Camera3D.getTickProgress();
        Vec3d pos = combatTarget.getLerpedPos(tickProgress);
        double camX = Camera3D.getCamX();
        double camY = Camera3D.getCamY();
        double camZ = Camera3D.getCamZ();
        double dx = pos.x - camX;
        double dy = pos.y - camY;
        double dz = pos.z - camZ;
        double distSq = dx * dx + dy * dy + dz * dz;
        if (distSq > MAX_DIST_SQ) {
            return;
        }

        int fbW = Math.max(1, client.getWindow().getFramebufferWidth());
        int fbH = Math.max(1, client.getWindow().getFramebufferHeight());
        float uiScale = NebulaScreen.computeHudBaseScale(fbW, fbH);
        float canvasW = fbW / uiScale;
        float canvasH = fbH / uiScale;

        boolean usePercent = ArmorDurabilityModule.DISPLAY_PERCENT.equals(module.displayMode.getValue());
        boolean besidePlayer = ArmorDurabilityModule.POS_BESIDE_PLAYER.equals(module.position.getValue());
        boolean colorCoded = Boolean.TRUE.equals(module.colorCoding.getValue());

        Camera3D.getCapturedViewMatrix().invert(INV_VIEW);
        CAM_RIGHT.set(1.0f, 0.0f, 0.0f).mulDirection(INV_VIEW).normalize();
        CAM_FORWARD.set(0.0f, 0.0f, -1.0f).mulDirection(INV_VIEW).normalize();

        float dist = (float) Math.sqrt(distSq);
        float entityH = Math.max(0.9f, combatTarget.getHeight());
        float halfW = Math.max(0.32f, combatTarget.getWidth() * 0.55f);

        float lastScreenY = Float.NEGATIVE_INFINITY;
        float minRowGap = besidePlayer ? 22.0f : 16.5f;

        RenderBatch2D batch = NebulaRenderEngine.getBatch();
        boolean batchStarted = false;

        try {
            for (int i = 0; i < SLOTS.length; i++) {
                ItemStack stack = combatTarget.getEquippedStack(SLOTS[i]);
                if (stack == null || stack.isEmpty() || !stack.isDamageable()) {
                    continue;
                }
                int maxDmg = stack.getMaxDamage();
                if (maxDmg <= 0) {
                    continue;
                }
                int remaining = Math.max(0, maxDmg - stack.getDamage());
                float frac = MathHelper.clamp((float) remaining / (float) maxDmg, 0.0f, 1.0f);

                String text = usePercent
                        ? Math.round(frac * 100.0f) + "%"
                        : Integer.toString(remaining);
                int textColor = resolveDurabilityColor(frac, colorCoded);

                double worldY = pos.y + entityH * SLOT_HEIGHT_FRACTIONS[i];
                double anchorX;
                double anchorZ;
                if (besidePlayer) {
                    anchorX = pos.x + CAM_RIGHT.x * (halfW + 0.18);
                    anchorZ = pos.z + CAM_RIGHT.z * (halfW + 0.18);
                } else {
                    anchorX = pos.x - CAM_FORWARD.x * 0.22;
                    anchorZ = pos.z - CAM_FORWARD.z * 0.22;
                }

                if (!Camera3D.worldToScreen(anchorX, worldY, anchorZ, canvasW, canvasH, SCREEN_XY)) {
                    continue;
                }

                float sx = SCREEN_XY[0];
                float sy = SCREEN_XY[1];
                if (sx < -80.0f || sx > canvasW + 80.0f || sy < -80.0f || sy > canvasH + 80.0f) {
                    continue;
                }
                if (lastScreenY != Float.NEGATIVE_INFINITY && sy < lastScreenY + minRowGap) {
                    sy = lastScreenY + minRowGap;
                }
                lastScreenY = sy;

                if (!batchStarted) {
                    batch.begin(canvasW, canvasH, uiScale);
                    batchStarted = true;
                }

                if (besidePlayer) {
                    float fontSize = Math.clamp((12.2f - dist * 0.06f) * FONT_SCALE_MULTIPLIER, 12.6f, 16.8f);
                    float textW = FontRenderer.getWidth(text, fontSize);
                    float textH = FontRenderer.getHeight(fontSize);
                    float pillW = textW + 13.0f;
                    float pillH = textH + 7.0f;
                    float px = sx;
                    float py = sy - pillH * 0.5f;

                    int bg = ColorUtil.argb(196, 12, 14, 20);
                    int border = ColorUtil.withAlpha(textColor, colorCoded ? 0.85f : 0.55f);
                    batch.drawShadow(px, py, pillW, pillH, 5.5f, 5.0f, 0x55000000);
                    batch.drawRoundedRectWithOutline(px, py, pillW, pillH, 5.5f, bg, 1.0f, border);
                    float ty = py + (pillH - textH) * 0.5f;
                    FontRenderer.drawCenteredText(batch, text, px + pillW * 0.5f + 0.8f, ty + 0.8f, fontSize, 0xCC04060A);
                    FontRenderer.drawCenteredText(batch, text, px + pillW * 0.5f, ty, fontSize, textColor);
                } else {
                    // Увеличенный в 1.45x шрифт с чёткой тёмной обводкой + тенью на фоне любой брони
                    float fontSize = Math.clamp((15.5f * FONT_SCALE_MULTIPLIER) / Math.max(0.85f, dist * 0.14f), 11.9f, 21.0f);
                    float textH = FontRenderer.getHeight(fontSize);
                    float drawY = sy - textH * 0.5f;
                    int outlineCol = 0xE6040509;
                    float off = Math.max(0.85f, fontSize * 0.065f);
                    FontRenderer.drawCenteredText(batch, text, sx - off, drawY, fontSize, outlineCol);
                    FontRenderer.drawCenteredText(batch, text, sx + off, drawY, fontSize, outlineCol);
                    FontRenderer.drawCenteredText(batch, text, sx, drawY - off, fontSize, outlineCol);
                    FontRenderer.drawCenteredText(batch, text, sx, drawY + off, fontSize, outlineCol);
                    FontRenderer.drawCenteredText(batch, text, sx + off * 1.15f, drawY + off * 1.15f, fontSize, 0xAA000000);
                    FontRenderer.drawCenteredText(batch, text, sx, drawY, fontSize, textColor);
                }
            }
        } finally {
            if (batchStarted) {
                batch.end();
            }
        }
    }

    private static int resolveDurabilityColor(float frac, boolean colorCoded) {
        if (!colorCoded) {
            return 0xFFFFFFFF;
        }
        int green = 0xFF4ADE80;
        int yellow = 0xFFFACC15;
        int red = 0xFFF87171;
        if (frac >= 0.50f) {
            float t = MathHelper.clamp((frac - 0.50f) / 0.50f, 0.0f, 1.0f);
            return ColorUtil.lerp(yellow, green, t);
        }
        if (frac <= 0.20f) {
            return red;
        }
        float t = MathHelper.clamp((frac - 0.20f) / 0.30f, 0.0f, 1.0f);
        return ColorUtil.lerp(red, yellow, t);
    }
}
