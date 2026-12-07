package me.itzmr.nebulavisuals.module.hud;

import me.itzmr.nebulavisuals.module.BooleanSetting;
import me.itzmr.nebulavisuals.render.hud.KeystrokesRenderer;
import net.minecraft.client.MinecraftClient;

/**
 * HUD-модуль Keystrokes: минималистичный стеклянный виджет нажатий клавиш
 * (W, A, S, D, LMB, RMB, SPACE) со счётчиком CPS и поддержкой перетаскивания в чате.
 */
public class KeystrokesModule extends HudModule {
    public final BooleanSetting showMouse = new BooleanSetting(
            "Show Mouse",
            "Show LMB and RMB mouse buttons",
            true
    );
    public final BooleanSetting showSpace = new BooleanSetting(
            "Show Space",
            "Show wide Spacebar indicator below mouse row",
            true
    );
    public final BooleanSetting showCps = new BooleanSetting(
            "Show CPS",
            "Display clicks-per-second counter inside LMB and RMB",
            true
    );

    public KeystrokesModule() {
        super("Keystrokes", "Minimalist frosted glass WASD, mouse & CPS indicator", false, 0.005f, 0.140f);
        addSettings(
                showMouse,
                showSpace,
                showCps
        );
    }

    @Override
    public void render(MinecraftClient mc) {
        if (mc == null || mc.player == null || mc.world == null) return;
        KeystrokesRenderer.render(mc);
    }

    @Override
    public void tick(MinecraftClient mc) {
        if (mc == null || mc.player == null || mc.world == null) return;
        KeystrokesRenderer.tick(mc);
    }

    @Override
    public void resetState() {
        super.resetState();
        KeystrokesRenderer.resetState();
    }
}
