package com.ruivo.solar.mixin;

import com.ruivo.solar.client.CollectorPreview;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
abstract class GlowMixin {
    @Inject(method = "shouldEntityAppearGlowing", at = @At("HEAD"), cancellable = true)
    private void solar$highlight(Entity entity, CallbackInfoReturnable<Boolean> result) {
        if (CollectorPreview.glowing(entity)) result.setReturnValue(true);
    }
}
