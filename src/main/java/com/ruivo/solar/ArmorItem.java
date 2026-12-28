package com.ruivo.solar;

import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import java.util.Locale;
import static com.ruivo.solar.SolarArmor.*;

public final class ArmorItem extends Item {
    public final ArmorTier tier;
    public ArmorItem(ArmorTier tier) {
        super(new Item.Properties().stacksTo(1).component(ENERGY.get(), 0));
        this.tier = tier;
    }
    public static int energy(ItemStack stack) {
        return Math.clamp(stack.getOrDefault(ENERGY, 0), 0, ArmorTier.of(stack).capacity);
    }
    /** Creative and recipe viewers use the same stacks as an empty or fully charged survival item. */
    public static ItemStack variant(ArmorTier tier, boolean full) {
        ItemStack stack = tier.item().getDefaultInstance();
        if (full) stack.set(ENERGY, tier.capacity);
        return stack;
    }
    public static String format(int value) { return String.format(Locale.ROOT, "%,d", value); }
    @Override public boolean isBarVisible(ItemStack stack) { return energy(stack) > 0; }
    @Override public int getBarWidth(ItemStack stack) { return Math.round(13f * energy(stack) / tier.capacity); }
    @Override public int getBarColor(ItemStack stack) { return energy(stack) < tier.capacity / 10 ? 0xed6249 : 0x43ceef; }

    @Override public InteractionResult useOn(UseOnContext context) {
        var player = context.getPlayer();
        if (player == null || !player.isShiftKeyDown() || tier != ArmorTier.QUANTUM ||
                !(context.getLevel().getBlockEntity(context.getClickedPos()) instanceof CollectorEntity be))
            return InteractionResult.PASS;
        if (!context.getLevel().isClientSide) be.bind(player, context.getItemInHand());
        return InteractionResult.sidedSuccess(context.getLevel().isClientSide);
    }

}
