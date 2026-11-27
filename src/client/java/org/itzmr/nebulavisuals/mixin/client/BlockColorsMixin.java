package org.itzmr.nebulavisuals.mixin.client;

import me.itzmr.nebulavisuals.module.ModuleManager;
import me.itzmr.nebulavisuals.module.visuals.AtmosphereModule;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.BlockRenderView;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Перехватывает {@link BlockColors#getColor} для листвы ({@link BlockTags#LEAVES}) и травянистой растительности
 * с пространственным шумом оттенков деревьев в модуле {@link AtmosphereModule}.
 */
@Mixin(BlockColors.class)
public class BlockColorsMixin {

    @Inject(method = "getColor", at = @At("RETURN"), cancellable = true)
    private void nebulavisuals$overrideVegetationBlockColor(
            BlockState state, BlockRenderView world, BlockPos pos, int tintIndex, CallbackInfoReturnable<Integer> cir) {
        int orig = cir.getReturnValueI();
        if (orig == -1 || state == null || !nebulavisuals$isVegetation(state)) {
            return;
        }
        AtmosphereModule module = ModuleManager.getAtmosphereModule();
        if (module != null && module.isFoliageOverrideActive()) {
            int rgb = module.resolveVegetationBlockRgb(state, pos);
            cir.setReturnValue((orig & 0xFF000000) | (rgb & 0x00FFFFFF));
        }
    }

    @Inject(method = "getParticleColor", at = @At("RETURN"), cancellable = true)
    private void nebulavisuals$overrideLeavesParticleColor(
            BlockState state, World world, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
        if (state == null || !nebulavisuals$isVegetation(state)) {
            return;
        }
        AtmosphereModule module = ModuleManager.getAtmosphereModule();
        if (module != null && module.isFoliageOverrideActive()) {
            int orig = cir.getReturnValueI();
            int rgb = module.resolveVegetationBlockRgb(state, pos);
            cir.setReturnValue((orig & 0xFF000000) | (rgb & 0x00FFFFFF));
        }
    }

    @Unique
    private static boolean nebulavisuals$isVegetation(BlockState state) {
        if (state.isIn(BlockTags.LEAVES)) {
            return true;
        }
        Block b = state.getBlock();
        return b == Blocks.GRASS_BLOCK
                || b == Blocks.SHORT_GRASS
                || b == Blocks.TALL_GRASS
                || b == Blocks.FERN
                || b == Blocks.LARGE_FERN
                || b == Blocks.POTTED_FERN
                || b == Blocks.SHORT_DRY_GRASS
                || b == Blocks.TALL_DRY_GRASS
                || b == Blocks.VINE
                || b == Blocks.SUGAR_CANE
                || b == Blocks.LILY_PAD
                || b == Blocks.BUSH
                || b == Blocks.LEAF_LITTER;
    }
}
