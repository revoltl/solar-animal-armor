package com.ruivo.solar.client;

import com.ruivo.solar.*;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

import java.util.IntSummaryStatistics;
import java.util.List;

import static com.ruivo.solar.ArmorItem.format;
import static com.ruivo.solar.SolarArmor.*;
import static net.minecraft.ChatFormatting.*;

@EventBusSubscriber(modid = ID, value = Dist.CLIENT)
public final class ClientEvents {
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        ProfileList.install(List.of());
    }

    @SubscribeEvent public static void tooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        var lines = event.getToolTip();
        if (stack.getItem() instanceof ArmorItem armor) {
            armor(lines, stack, armor.tier);
        } else if (stack.is(COLLECTOR_ITEM.get())) {
            collector(lines, stack);
        } else if (stack.is(MILK.get()) || stack.is(GOAT_MILK.get())) {
            lines.add(tip(BLUE, "regeneration"));
            lines.add(tip(BLUE, "thaw"));
        }
    }

    private static Component tip(ChatFormatting color, String key, Object... args) {
        return msg("tip." + key, args).copy().withStyle(color);
    }

    private static Component key(String name) {
        return Component.literal(name).withStyle(WHITE);
    }

    private static void energy(List<Component> lines, int amount, int capacity) {
        lines.add(tip(AQUA, "energy", format(amount), format(capacity)));
    }

    private static void armor(List<Component> lines, ItemStack stack, ArmorTier tier) {
        energy(lines, ArmorItem.energy(stack), tier.capacity);
        if (tier == ArmorTier.QUANTUM) link(lines, stack.get(LINK));
        if (Screen.hasAltDown() && !ProfileList.client.isEmpty()) {
            animals(lines);
            return;
        }
        if (!Screen.hasShiftDown()) {
            lines.add(tip(GRAY, "more", key("Shift")));
            return;
        }

        lines.add(tip(AQUA, "peak", format(tier.peak())));
        if (!ProfileList.specs.isEmpty())
            drawCosts(tier).forEach(line -> lines.add(line.copy().withStyle(GRAY)));
        lines.add(tip(GREEN, "defense", tier.armor));
        lines.add(tip(GREEN, "armor_regeneration", switch (tier) {
            case SOLAR -> "I";
            case EFFICIENT -> "II";
            case SMART -> "III";
            case QUANTUM -> "IV";
        }));
        if (tier.smart()) {
            lines.add(tip(GOLD, "care"));
            lines.add(tip(GRAY, "care_trigger"));
        }
        if (tier == ArmorTier.QUANTUM) {
            lines.add(tip(GOLD, "wireless"));
            lines.add(tip(GRAY, "refill"));
            lines.add(tip(GRAY, "return"));
            lines.add(tip(GRAY, "bind"));
        }
        lines.add(tip(GOLD, "controls"));
        lines.add(tip(GRAY, "equip"));
        lines.add(tip(GRAY, "remove"));
        lines.add(tip(GRAY, "stick"));
        if (!ModList.get().isLoaded("jei") && !ProfileList.client.isEmpty())
            lines.add(tip(DARK_GRAY, "animals_key", key("Alt")));
    }

    // A held item has no wearer yet. Show the range across active animal profiles.
    public static List<Component> drawCosts(ArmorTier tier) {
        var base = new IntSummaryStatistics();
        var cold = new IntSummaryStatistics();
        for (Profiles.Spec p : ProfileList.specs.values()) {
            base.accept(p.energy());
            int saving = tier.smart() ? Math.max(0, p.cold() - p.energy()) / 2 : 0;
            cold.accept(p.cold() - saving);
        }
        return List.of(msg("tip.base", range(base)), msg("tip.cold", range(cold)));
    }

    private static String range(IntSummaryStatistics costs) {
        if (costs.getCount() == 0) return "-";
        return costs.getMin() == costs.getMax() ? format(costs.getMin())
                : format(costs.getMin()) + "–" + format(costs.getMax());
    }

    private static void link(List<Component> lines, CollectorLink link) {
        if (link == null) {
            lines.add(tip(DARK_GRAY, "unbound"));
            return;
        }
        var dim = link.target().dimension();
        String label = dim.equals(Level.OVERWORLD) ? "overworld" : dim.equals(Level.NETHER) ? "nether"
                : dim.equals(Level.END) ? "end" : null;
        var dimension = label == null ? Component.literal(dim.location().toString()) : msg("tip." + label);
        lines.add(tip(GRAY, "location", tip(GREEN, "bound"), dimension, link.target().pos().toShortString()));
    }

    private static void animals(List<Component> lines) {
        var names = ProfileList.client.stream().flatMap(id -> BuiltInRegistries.ENTITY_TYPE.getOptional(id).stream())
                .map(type -> type.getDescription().getString()).sorted().toList();
        lines.add(tip(GOLD, "animals", names.size()));
        if (!names.isEmpty())
            lines.add(Component.literal(String.join(I18n.get(ID + ".tip.separator"), names)).withStyle(GRAY));
    }

    private static void collector(List<Component> lines, ItemStack stack) {
        energy(lines, stack.getOrDefault(ENERGY, 0), CollectorEntity.CAPACITY);
        if (!Screen.hasShiftDown()) {
            lines.add(tip(GRAY, "more", key("Shift")));
            return;
        }
        lines.add(tip(GOLD, "collect"));
        lines.add(tip(GRAY, "radius", CollectorEntity.RADIUS));
        lines.add(tip(AQUA, "intake", format(CollectorEntity.RATE)));
        lines.add(tip(AQUA, "output", format(CollectorEntity.RATE)));
        lines.add(tip(GOLD, "controls"));
        lines.add(tip(GRAY, "status"));
        lines.add(tip(GRAY, "charge"));
        lines.add(tip(GRAY, "signal"));
        lines.add(tip(GRAY, "comparator"));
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
