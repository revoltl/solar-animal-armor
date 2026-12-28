package com.ruivo.solar.mixin;

import com.ruivo.solar.Harness;
import net.minecraft.world.entity.animal.Bee;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.world.entity.animal.Bee$BeePollinateGoal")
abstract class PollinationMixin {
    @Shadow @Final private Bee this$0;
    @Shadow private int successfulPollinatingTicks;
    @Unique private int solar$before;

    @Inject(method = "tick", at = @At("HEAD"))
    private void solar$start(CallbackInfo ci) {
        solar$before = successfulPollinatingTicks;
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void solar$finish(CallbackInfo ci) {
        if (successfulPollinatingTicks > solar$before)
            successfulPollinatingTicks += Harness.pollenBonus(this$0);
    }
}
