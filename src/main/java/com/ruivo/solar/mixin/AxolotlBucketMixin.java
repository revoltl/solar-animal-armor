package com.ruivo.solar.mixin;

import com.ruivo.solar.Harness;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.animal.axolotl.Axolotl;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import static com.ruivo.solar.SolarArmor.*;

@Mixin(Axolotl.class)
abstract class AxolotlBucketMixin {
    @Inject(method = "saveToBucketTag", at = @At("TAIL"))
    private void solar$save(ItemStack bucket, CallbackInfo ci) {
        Axolotl mob = (Axolotl)(Object)this;
        if (mob.hasData(HARNESS)) CustomData.update(DataComponents.BUCKET_ENTITY_DATA, bucket,
                tag -> tag.put(ID, mob.getData(HARNESS).serializeNBT(mob.registryAccess())));
    }

    @Inject(method = "loadFromBucketTag", at = @At("TAIL"))
    private void solar$load(CompoundTag tag, CallbackInfo ci) {
        Axolotl mob = (Axolotl)(Object)this;
        if (!tag.contains(ID) || mob.level().isClientSide) return;
        Harness state = new Harness();
        state.deserializeNBT(mob.registryAccess(), tag.getCompound(ID));
        mob.setData(HARNESS, state);
    }
}
