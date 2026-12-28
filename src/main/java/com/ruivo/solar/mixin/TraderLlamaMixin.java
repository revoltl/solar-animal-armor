package com.ruivo.solar.mixin;

import com.ruivo.solar.Harness;
import net.minecraft.world.entity.animal.horse.TraderLlama;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TraderLlama.class)
abstract class TraderLlamaMixin {
    @Inject(method = "maybeDespawn", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/animal/horse/TraderLlama;discard()V"))
    private void solar$recover(CallbackInfo ci) {
        Harness.recoverOnDespawn((TraderLlama)(Object)this);
    }
}
