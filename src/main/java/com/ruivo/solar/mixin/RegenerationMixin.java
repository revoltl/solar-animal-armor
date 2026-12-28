package com.ruivo.solar.mixin;

import com.ruivo.solar.SolarRegeneration;
import net.minecraft.world.effect.MobEffectInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MobEffectInstance.class)
abstract class RegenerationMixin {
    @Shadow abstract void setDetailsFrom(MobEffectInstance source);

    // Vanilla merges into the current object, retaining its cures and hiding a copy
    // of the infinite effect. Merge external potions with each other instead.
    @Inject(method = "update", at = @At("HEAD"), cancellable = true)
    private void solar$merge(MobEffectInstance incoming, CallbackInfoReturnable<Boolean> result) {
        var active = (MobEffectInstance)(Object)this;
        if (!SolarRegeneration.owned(active) || !active.getEffect().equals(incoming.getEffect())) return;
        var external = SolarRegeneration.remaining(active.hiddenEffect);
        if (external == null) external = incoming;
        else external.update(incoming);
        if (external.getAmplifier() < active.getAmplifier()) {
            active.hiddenEffect = external;
            result.setReturnValue(false);
        } else {
            setDetailsFrom(external);
            active.hiddenEffect = external.hiddenEffect;
            result.setReturnValue(true);
        }
    }
}
