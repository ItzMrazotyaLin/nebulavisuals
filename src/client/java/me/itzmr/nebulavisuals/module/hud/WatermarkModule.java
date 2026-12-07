package me.itzmr.nebulavisuals.module.hud;

import me.itzmr.nebulavisuals.module.BooleanSetting;
import me.itzmr.nebulavisuals.module.ModeSetting;
import me.itzmr.nebulavisuals.render.hud.WatermarkRenderer;
import net.minecraft.client.MinecraftClient;

import java.util.List;

/**
 * HUD-модуль Watermark: перетаскиваемый виджет с брендом NebulaVisuals ({@code Text}/{@code Icon}),
 * 4 структурными стилями ({@code Pill}, {@code Card}, {@code Island}, {@code Minimal}),
 * телеметрией клиента и умным сдвигом под активные BossBar'ы.
 */
public class WatermarkModule extends HudModule {
    public static final String STYLE_PILL = "Pill";
    public static final String STYLE_CARD = "Card";
    public static final String STYLE_ISLAND = "Island";
    public static final String STYLE_MINIMAL = "Minimal";

    public final ModeSetting style = new ModeSetting(
            "Style",
            "Watermark container geometry and layout style",
            STYLE_PILL,
            List.of(STYLE_PILL, STYLE_CARD, STYLE_ISLAND, STYLE_MINIMAL)
    );
    public final ModeSetting brandStyle = new ModeSetting(
            "Brand Style",
            "Display NebulaVisuals text or accent-colored logo icon",
            "Text",
            List.of("Text", "Icon")
    );
    public final BooleanSetting showUsername = new BooleanSetting(
            "Show Username",
            "Display active player account username",
            true
    );
    public final BooleanSetting showServer = new BooleanSetting(
            "Show Server",
            "Display current server IP or Singleplayer",
            true
    );
    public final BooleanSetting showFps = new BooleanSetting(
            "Show FPS",
            "Display current frames per second",
            true
    );
    public final BooleanSetting showPing = new BooleanSetting(
            "Show Ping",
            "Display server latency in ms",
            false
    );
    public final BooleanSetting showSystemTime = new BooleanSetting(
            "Show System Time",
            "Display local PC clock (HH:mm)",
            false
    );
    public final BooleanSetting avoidBossBars = new BooleanSetting(
            "Avoid BossBars",
            "Smoothly shift watermark below active boss bars",
            true
    );

    public WatermarkModule() {
        super("Watermark", "Frosted glass HUD capsule with live client telemetry", true, 0.005f, 0.009f);
        addSettings(
                style,
                brandStyle,
                showUsername,
                showServer,
                showFps,
                showPing,
                showSystemTime,
                avoidBossBars
        );
    }

    @Override
    public void render(MinecraftClient mc) {
        if (mc == null || mc.player == null || mc.world == null) return;
        WatermarkRenderer.render(mc);
    }

    @Override
    public void tick(MinecraftClient mc) {
        if (mc == null || mc.player == null || mc.world == null) return;
        WatermarkRenderer.tick(mc);
    }

    @Override
    public void resetState() {
        super.resetState();
        WatermarkRenderer.resetState();
    }
}
