package com.ruivo.solar.mixin;

import com.ruivo.solar.Harness;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.animal.Sheep;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Sheep.class)
abstract class SheepMixin {
    @Inject(method = "shear", at = @At("RETURN"))
    private void solar$bonus(SoundSource sound, CallbackInfo ci) {
        Harness.shear((Sheep)(Object)this);
    }
}
