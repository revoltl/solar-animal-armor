package com.ruivo.solar;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import java.util.List;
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

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(msg("charge", format(energy(stack)), format(tier.capacity)).copy().withStyle(ChatFormatting.AQUA));
        lines.add(msg("power", tier.ordinal()+1, tier.peak(), 25*tier.productionQuarters).copy().withStyle(ChatFormatting.GOLD));
        lines.add(msg("base", tier.smart() ? 3 : 4).copy().withStyle(ChatFormatting.GRAY));
        if (tier.smart()) lines.add(msg("smart").copy().withStyle(ChatFormatting.GREEN));
        if (tier == ArmorTier.QUANTUM) {
            CollectorLink link = stack.get(LINK);
            lines.add(msg("link_hint").copy().withStyle(ChatFormatting.LIGHT_PURPLE));
            if (link != null) lines.add(msg("target", link.target().dimension().location().toString(),
                    link.target().pos().toShortString()).copy().withStyle(ChatFormatting.AQUA));
        }
        lines.add(msg("usage").copy().withStyle(ChatFormatting.GRAY));
        lines.add(msg("shift").copy().withStyle(ChatFormatting.DARK_GRAY));
    }
}
