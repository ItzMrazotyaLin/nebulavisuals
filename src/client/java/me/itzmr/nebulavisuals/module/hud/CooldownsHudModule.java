package me.itzmr.nebulavisuals.module.hud;

import me.itzmr.nebulavisuals.module.BooleanSetting;
import me.itzmr.nebulavisuals.render.hud.CooldownsRenderer;
import net.minecraft.client.MinecraftClient;

/**
 * HUD-модуль Cooldowns HUD: отображает активные кулдауны предметов (жемчуг, яблоко, щит и т.д.)
 * в стеклянной карточке с иконкой, названием, таймером в секундах и полосой прогресса.
 */
public class CooldownsHudModule extends HudModule {
    public final BooleanSetting showBar = new BooleanSetting(
            "Show Bar",
            "Show remaining cooldown bar along the bottom of each row",
            true
    );

    public CooldownsHudModule() {
        super("Cooldowns HUD", "Displays active item cooldowns with timers and progress bars", false, 0.995f, 0.140f, 1.25f);
        addSettings(showBar);
    }

    @Override
    public void render(MinecraftClient mc) {
        if (mc == null || mc.player == null || mc.world == null) return;
        CooldownsRenderer.renderGlassBackgrounds(mc);
    }

    @Override
    public void tick(MinecraftClient mc) {
        if (mc == null || mc.player == null || mc.world == null) return;
        CooldownsRenderer.tick(mc);
    }

    @Override
    public void resetState() {
        super.resetState();
        CooldownsRenderer.resetState();
    }
}
