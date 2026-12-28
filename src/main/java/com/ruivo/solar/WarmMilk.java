package com.ruivo.solar;

import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

public final class WarmMilk extends Item {
    public WarmMilk(Properties properties) { super(properties); }
    @Override public UseAnim getUseAnimation(ItemStack stack) { return UseAnim.DRINK; }
    @Override public SoundEvent getEatingSound() { return SoundEvents.GENERIC_DRINK; }
    @Override public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity user) {
        ItemStack remaining = super.finishUsingItem(stack, level, user);
        if (!level.isClientSide) {
            user.setTicksFrozen(0);
            user.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 600));
        }
        if (user instanceof Player player && player.hasInfiniteMaterials()) return remaining;
        ItemStack bottle = new ItemStack(Items.GLASS_BOTTLE);
        if (remaining.isEmpty()) return bottle;
        if (!level.isClientSide && user instanceof Player player) player.getInventory().placeItemBackInInventory(bottle);
        return remaining;
    }
}
