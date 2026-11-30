package me.itzmr.nebulavisuals.module.utilities;

import me.itzmr.nebulavisuals.module.Category;
import me.itzmr.nebulavisuals.module.VisualModule;
import me.itzmr.nebulavisuals.render.visuals.DynamicLightsHelper;
import net.minecraft.client.MinecraftClient;

/**
 * Модуль {@code Dynamic Lights} (категория {@link Category#UTILITIES}):
 * создаёт динамическое освещение вокруг игроков (в обеих руках и при горении) и выброшенных предметов в мире.
 */
public class DynamicLightsModule extends VisualModule {
    public DynamicLightsModule() {
        super(
                "Dynamic Lights",
                "Emit dynamic light from held torches, lanterns, glowstone, and dropped items",
                Category.UTILITIES,
                false
        );
    }

    @Override
    protected void onEnable() {
        DynamicLightsHelper.onModuleEnabled(MinecraftClient.getInstance());
    }

    @Override
    protected void onDisable() {
        DynamicLightsHelper.onModuleDisabled(MinecraftClient.getInstance());
    }
}
