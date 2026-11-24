package org.itzmr.nebulavisuals.mixin.client;

import me.itzmr.nebulavisuals.module.ModuleManager;
import me.itzmr.nebulavisuals.module.visuals.AtmosphereModule;
import net.minecraft.client.color.world.BiomeColors;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.BlockRenderView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Перехватывает {@link BiomeColors#getGrassColor}, {@link BiomeColors#getFoliageColor} и {@link BiomeColors#getDryFoliageColor}
 * для сезонной перекраски травы и листвы в модуле {@link AtmosphereModule}.
 */
@Mixin(BiomeColors.class)
public class BiomeColorsMixin {

    @Inject(method = "getGrassColor", at = @At("RETURN"), cancellable = true)
    private static void nebulavisuals$overrideGrassColor(
            BlockRenderView world, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
        nebulavisuals$applyTintIfActive(pos, true, cir);
    }

    @Inject(method = "getFoliageColor", at = @At("RETURN"), cancellable = true)
    private static void nebulavisuals$overrideFoliageColor(
            BlockRenderView world, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
        nebulavisuals$applyTintIfActive(pos, false, cir);
    }

    @Inject(method = "getDryFoliageColor", at = @At("RETURN"), cancellable = true)
    private static void nebulavisuals$overrideDryFoliageColor(
            BlockRenderView world, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
        nebulavisuals$applyTintIfActive(pos, false, cir);
    }

    @Unique
    private static void nebulavisuals$applyTintIfActive(
            BlockPos pos, boolean grass, CallbackInfoReturnable<Integer> cir) {
        AtmosphereModule module = ModuleManager.getAtmosphereModule();
        if (module != null && module.isFoliageOverrideActive()) {
            int orig = cir.getReturnValueI();
            int x = pos != null ? pos.getX() : 0;
            int y = pos != null ? pos.getY() : 0;
            int z = pos != null ? pos.getZ() : 0;
            int rgb = grass
                    ? module.resolveGrassColorRgb(x, y, z)
                    : module.resolveFoliageClusterColorRgb(x, y, z);
            cir.setReturnValue((orig & 0xFF000000) | (rgb & 0x00FFFFFF));
        }
    }
}
