package me.itzmr.nebulavisuals.module.hud;

import me.itzmr.nebulavisuals.module.BooleanSetting;
import me.itzmr.nebulavisuals.render.hud.PotionsRenderer;
import net.minecraft.client.MinecraftClient;

/**
 * HUD-модуль Potions HUD: отображает активные эффекты зелий с ванильными спрайтами,
 * уровнем и таймером с опциональным разделением на хорошие и плохие эффекты.
 */
public class PotionsHudModule extends HudModule {
    public final BooleanSetting splitGoodBad = new BooleanSetting(
            "Split Good & Bad",
            "Group beneficial/neutral effects separately from harmful effects",
            true
    );

    public PotionsHudModule() {
        super("Potions HUD", "Displays active status effects with timers and category grouping", false, 0.995f, 0.310f, 1.25f);
        addSettings(splitGoodBad);
    }

    @Override
    public void render(MinecraftClient mc) {
        if (mc == null || mc.player == null || mc.world == null) return;
        PotionsRenderer.renderGlassBackgrounds(mc);
    }

    @Override
    public void tick(MinecraftClient mc) {
        if (mc == null || mc.player == null || mc.world == null) return;
        PotionsRenderer.tick(mc);
    }

    @Override
    public void resetState() {
        super.resetState();
        PotionsRenderer.resetState();
    }
}
