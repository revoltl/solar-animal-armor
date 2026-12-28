package com.ruivo.solar.mixin;

import com.ruivo.solar.Harness;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity.Occupant;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Occupant.class)
abstract class HiveOccupantMixin {
    @Inject(method = "of", at = @At("RETURN"), cancellable = true)
    private static void solar$nectar(Entity entity, CallbackInfoReturnable<Occupant> cir) {
        var original = cir.getReturnValue();
        var adjusted = Harness.hiveStay(entity, original);
        if (adjusted != original) cir.setReturnValue(adjusted);
    }
}
