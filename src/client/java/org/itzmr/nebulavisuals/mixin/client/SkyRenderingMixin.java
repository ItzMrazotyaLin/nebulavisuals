package org.itzmr.nebulavisuals.mixin.client;

import me.itzmr.nebulavisuals.module.ModuleManager;
import me.itzmr.nebulavisuals.module.visuals.AtmosphereModule;
import me.itzmr.nebulavisuals.render.visuals.AtmosphereRenderer;
import me.itzmr.nebulavisuals.render.visuals.NebulaSkyRenderer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.SkyRendering;
import net.minecraft.client.render.state.SkyRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.world.MoonPhase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Миксин {@link SkyRendering}: синхронизирует углы Солнца/Луны, дождь и {@code world.getTimeOfDay()},
 * а также заменяет ванильный купол неба на процедурный скайбокс {@link NebulaSkyRenderer}.
 */
@Mixin(value = SkyRendering.class, priority = 900)
public class SkyRenderingMixin {

    @Inject(method = "updateRenderState", at = @At("RETURN"), require = 0)
    private void nebulavisuals$captureCelestialState(
            ClientWorld world, float tickProgress, Camera camera, SkyRenderState state, CallbackInfo ci) {
        if (state != null) {
            float rain = world != null ? world.getRainGradient(tickProgress) : state.rainGradient;
            float thunder = world != null ? world.getThunderGradient(tickProgress) : 0.0f;
            float gameTime = world != null ? (((world.getTime() % 24000L) + tickProgress) / 24000.0f) : 0.0f;
            float timeOfDay = world != null
                    ? ((((world.getTimeOfDay() % 24000L) + 24000L) % 24000L) + tickProgress)
                    : 6000.0f;
            AtmosphereRenderer.updateWorldEnvironment(state.sunAngle, state.moonAngle, rain, thunder, gameTime, timeOfDay);
        }
    }

    @Inject(method = "renderTopSky", at = @At("HEAD"), cancellable = true, require = 0)
    private void nebulavisuals$renderProceduralSky(int skyColor, CallbackInfo ci) {
        AtmosphereModule module = ModuleManager.getAtmosphereModule();
        if (module != null && module.isCustomSkyActive()) {
            NebulaSkyRenderer.render(module);
            ci.cancel();
        }
    }

    @Inject(method = "renderGlowingSky", at = @At("HEAD"), cancellable = true, require = 0)
    private void nebulavisuals$cancelVanillaSunriseGlow(MatrixStack matrices, float sunAngle, int color, CallbackInfo ci) {
        AtmosphereModule module = ModuleManager.getAtmosphereModule();
        if (module != null && module.isCustomSkyActive()) {
            ci.cancel();
        }
    }

    @Inject(method = "renderCelestialBodies", at = @At("HEAD"), cancellable = true, require = 0)
    private void nebulavisuals$cancelVanillaCelestialBodies(
            MatrixStack matrices,
            float sunAngle,
            float moonAngle,
            float starAngle,
            MoonPhase moonPhase,
            float rainGradient,
            float starBrightness,
            CallbackInfo ci) {
        AtmosphereModule module = ModuleManager.getAtmosphereModule();
        if (module != null && module.isCustomSkyActive()) {
            ci.cancel();
        }
    }

    @Inject(method = "renderSkyDark", at = @At("HEAD"), cancellable = true, require = 0)
    private void nebulavisuals$cancelVanillaSkyDark(CallbackInfo ci) {
        AtmosphereModule module = ModuleManager.getAtmosphereModule();
        if (module != null && module.isCustomSkyActive()) {
            ci.cancel();
        }
    }
}
