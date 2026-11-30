package org.itzmr.nebulavisuals.mixin.client;

import me.itzmr.nebulavisuals.module.ModuleManager;
import me.itzmr.nebulavisuals.module.visuals.AtmosphereModule;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Локально переопределяет время суток ({@code Custom Time}) и градиенты дождя/грозы ({@code Weather})
 * на клиенте для модуля {@code Atmosphere}, не затрагивая серверную логику.
 */
@Mixin(World.class)
public class WorldMixin {

    @Inject(method = "getTimeOfDay", at = @At("HEAD"), cancellable = true, require = 0)
    private void nebulavisuals$overrideClientTimeOfDay(CallbackInfoReturnable<Long> cir) {
        if (!((Object) this instanceof ClientWorld)) {
            return;
        }
        AtmosphereModule module = ModuleManager.getAtmosphereModule();
        if (module != null && module.isCustomTimeActive()) {
            cir.setReturnValue(module.getCustomTimeTicks());
        }
    }

    @Inject(method = "getRainGradient", at = @At("HEAD"), cancellable = true, require = 0)
    private void nebulavisuals$overrideClientRain(float tickProgress, CallbackInfoReturnable<Float> cir) {
        if (!((Object) this instanceof ClientWorld)) {
            return;
        }
        AtmosphereModule module = ModuleManager.getAtmosphereModule();
        if (module == null) {
            return;
        }
        switch (module.getWeatherOverride()) {
            case AtmosphereModule.WEATHER_CLEAR -> cir.setReturnValue(0.0f);
            case AtmosphereModule.WEATHER_RAIN, AtmosphereModule.WEATHER_THUNDER -> cir.setReturnValue(1.0f);
            default -> {}
        }
    }

    @Inject(method = "getThunderGradient", at = @At("HEAD"), cancellable = true, require = 0)
    private void nebulavisuals$overrideClientThunder(float tickProgress, CallbackInfoReturnable<Float> cir) {
        if (!((Object) this instanceof ClientWorld)) {
            return;
        }
        AtmosphereModule module = ModuleManager.getAtmosphereModule();
        if (module == null) {
            return;
        }
        switch (module.getWeatherOverride()) {
            case AtmosphereModule.WEATHER_CLEAR, AtmosphereModule.WEATHER_RAIN -> cir.setReturnValue(0.0f);
            case AtmosphereModule.WEATHER_THUNDER -> cir.setReturnValue(1.0f);
            default -> {}
        }
    }
}
