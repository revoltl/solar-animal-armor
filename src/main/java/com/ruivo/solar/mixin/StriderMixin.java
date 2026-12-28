package com.ruivo.solar.mixin;

import com.ruivo.solar.*;
import net.minecraft.world.entity.monster.Strider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;

@Mixin(Strider.class)
abstract class StriderMixin {
    @ModifyVariable(method = "setSuffocating", at = @At("HEAD"), argsOnly = true)
    private boolean solar$warm(boolean cold) {
        return cold && !SolarArmor.active((Strider)(Object)this, Harness.STRIDER);
    }
}
