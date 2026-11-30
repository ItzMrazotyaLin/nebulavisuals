package org.itzmr.nebulavisuals.mixin.client;

import me.itzmr.nebulavisuals.module.ModuleManager;
import me.itzmr.nebulavisuals.module.utilities.NoRenderModule;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.registry.entry.RegistryEntry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Предотвращает изменение FOV от эффекта Замедления (Slowness) при {@code No Effects}
 * и от спринта/скорости при {@code No Sprint FOV}.
 */
@Mixin(AbstractClientPlayerEntity.class)
public class AbstractClientPlayerEntityMixin {

    @Redirect(
            method = "getFovMultiplier",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/network/AbstractClientPlayerEntity;getAttributeValue(Lnet/minecraft/registry/entry/RegistryEntry;)D"
            ),
            require = 0
    )
    private double nebulavisuals$adjustMovementSpeedForFov(
            AbstractClientPlayerEntity player, RegistryEntry<EntityAttribute> attribute) {
        double value = player.getAttributeValue(attribute);
        NoRenderModule module = ModuleManager.getNoRenderModule();
        if (module == null || !EntityAttributes.MOVEMENT_SPEED.equals(attribute)) {
            return value;
        }
        if (module.shouldCancelEffects() && player.hasStatusEffect(StatusEffects.SLOWNESS)) {
            StatusEffectInstance slow = player.getStatusEffect(StatusEffects.SLOWNESS);
            if (slow != null) {
                double mul = 1.0 - 0.15 * (slow.getAmplifier() + 1);
                if (mul > 0.01) {
                    value /= mul;
                } else {
                    value = Math.max(value, player.getAbilities().getWalkSpeed());
                }
            }
        }
        if (module.shouldCancelSprintFov()) {
            value = Math.min(value, player.getAbilities().getWalkSpeed());
        }
        return value;
    }
}
