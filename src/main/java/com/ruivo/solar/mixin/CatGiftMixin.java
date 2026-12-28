package com.ruivo.solar.mixin;

import com.ruivo.solar.*;
import net.minecraft.world.entity.animal.Cat;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;

@Mixin(targets = "net.minecraft.world.entity.animal.Cat$CatRelaxOnOwnerGoal")
abstract class CatGiftMixin {
    @Shadow @Final private Cat cat;

    @ModifyConstant(method = "stop", constant = @Constant(doubleValue = 0.7))
    private double solar$gift(double chance) {
        if (!SolarArmor.active(cat, Harness.GIFT)) return chance;
        return Profiles.giftChance(cat, chance);
    }
}
