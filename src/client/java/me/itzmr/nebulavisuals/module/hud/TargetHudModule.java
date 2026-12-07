package me.itzmr.nebulavisuals.module.hud;

import me.itzmr.nebulavisuals.module.BooleanSetting;
import me.itzmr.nebulavisuals.module.SliderSetting;
import me.itzmr.nebulavisuals.render.hud.TargetHudRenderer;
import net.minecraft.client.MinecraftClient;

/**
 * HUD-модуль TargetHUD: перетаскиваемая стеклянная карточка с аватаром цели,
 * её здоровьем (включая золотые сердца Absorption), дистанцией, статусом боя (WIN/LOSE)
 * и плавной полоской HP.
 */
public class TargetHudModule extends HudModule {
    public final BooleanSetting showAbsorption = new BooleanSetting(
            "Show Absorption",
            "Display golden absorption hearts alongside health",
            true
    );
    public final BooleanSetting showDistance = new BooleanSetting(
            "Show Distance",
            "Display distance badge in meters to current target",
            true
    );
    public final BooleanSetting showStatus = new BooleanSetting(
            "Show Status",
            "Display WIN / LOSE / DRAW combat badge",
            true
    );
    public final SliderSetting smoothSpeed = new SliderSetting(
            "Smooth Speed",
            "Health bar interpolation speed",
            12.0, 5.0, 25.0, 0.5, ""
    );

    public TargetHudModule() {
        super("TargetHUD", "Frosted glass combat card with target health, skin & distance", false, 0.005f, 0.055f);
        addSettings(
                showAbsorption,
                showDistance,
                showStatus,
                smoothSpeed
        );
    }

    @Override
    public void render(MinecraftClient mc) {
        if (mc == null || mc.player == null || mc.world == null) return;
        TargetHudRenderer.render(mc);
    }

    @Override
    public void tick(MinecraftClient mc) {
        if (mc == null || mc.player == null || mc.world == null) return;
        TargetHudRenderer.tick(mc);
    }

    @Override
    public void resetState() {
        super.resetState();
        TargetHudRenderer.resetState();
    }
}
