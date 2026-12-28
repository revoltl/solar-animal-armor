package com.ruivo.solar.client;

import com.ruivo.solar.ProfileList;
import com.ruivo.solar.ArmorItem;
import com.ruivo.solar.CollectorEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import static com.ruivo.solar.SolarArmor.*;

@EventBusSubscriber(modid = ID, value = Dist.CLIENT)
public final class ClientEvents {
    @SubscribeEvent public static void tooltip(ItemTooltipEvent event) {
        var tip = event.getToolTip();
        if (event.getItemStack().is(MILK.get()) || event.getItemStack().is(GOAT_MILK.get())) tip.add(msg("food").copy().withStyle(ChatFormatting.BLUE));
        if (event.getItemStack().is(COLLECTOR_ITEM.get())) {
            tip.add(msg("charge", ArmorItem.format(event.getItemStack().getOrDefault(ENERGY, 0)),
                    ArmorItem.format(CollectorEntity.CAPACITY)).copy().withStyle(ChatFormatting.AQUA));
            tip.add(msg("collector_hint").copy().withStyle(ChatFormatting.GOLD));
            tip.add(msg("collector_control").copy().withStyle(ChatFormatting.GRAY));
        }
        if (!(event.getItemStack().getItem() instanceof ArmorItem)) return;
        if (net.minecraft.client.Minecraft.getInstance().getLanguageManager().getSelected().equals("zh_cn"))
            tip.add(Math.min(1,tip.size()), Component.literal("Solar Animal Armor").withStyle(ChatFormatting.DARK_GRAY));
        if (!Screen.hasShiftDown()) return;
        tip.removeIf(c -> c.equals(msg("shift").copy().withStyle(ChatFormatting.DARK_GRAY)));
        tip.add(msg("horse").copy().withStyle(ChatFormatting.GRAY));
        tip.add(msg("protect").copy().withStyle(ChatFormatting.GREEN));
        var names = ProfileList.client.stream().flatMap(id -> BuiltInRegistries.ENTITY_TYPE.getOptional(id).stream())
                .map(type -> type.getDescription().getString()).sorted().toList();
        for (int i = 0; i < names.size(); i += 4)
            tip.add(Component.literal(String.join(" · ", names.subList(i, Math.min(i + 4, names.size())))).withStyle(ChatFormatting.AQUA));
    }

    @EventBusSubscriber(modid = ID, value = Dist.CLIENT)
    public static final class Layers {
        @SubscribeEvent public static void add(EntityRenderersEvent.AddLayers event) {
            for (var type : event.getEntityTypes()) {
                if (event.getRenderer(type) instanceof LivingEntityRenderer<?, ?> renderer) SolarLayer.attach(renderer);
            }
        }
    }
}
