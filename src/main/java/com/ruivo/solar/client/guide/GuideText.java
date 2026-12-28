package com.ruivo.solar.client.guide;

import com.ruivo.solar.*;
import com.ruivo.solar.client.ClientEvents;
import com.ruivo.solar.client.guide.SolarJei.Page;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.ai.attributes.Attributes;
import java.util.*;

final class GuideText {
    private static final String[] REGENERATION_LEVELS = {"Ⅰ", "Ⅱ", "Ⅲ", "Ⅳ"};
    static Component tr(String key, Object... args) { return SolarArmor.msg("guide." + key, args); }

    private static String level(int n) {
        return n >= 1 && n <= 4 ? REGENERATION_LEVELS[n - 1] : Integer.toString(n);
    }

    static List<Component> body(Page page, ArmorTier tier) {
        var text = new ArrayList<Component>();
        var spec = page.spec();
        if (spec == null) {
            text.add(tr("intro_armor"));
            text.add(tr("intro_charge"));
            text.add(tr("intro_powered"));
            text.add(tr("intro_effects"));
            text.add(Component.empty());
            text.add(tier.item().getDescription().copy().withStyle(net.minecraft.ChatFormatting.BOLD));
            text.add(tr("battery", ArmorItem.format(tier.capacity)));
            text.add(tr("generation_clear", ArmorItem.format(tier.peak())));
            text.add(tr("generation_rain", ArmorItem.format(4 * tier.multiplier)));
            text.add(tr("generation_thunder", ArmorItem.format(tier.multiplier)));
            text.addAll(ClientEvents.drawCosts(tier));
            text.add(tr("defense", tier.armor));
            text.add(tr("regeneration", REGENERATION_LEVELS[tier.ordinal()]));
            return text;
        }
        var potions = new ArrayList<Component>();
        for (var e : spec.effects()) {
            int seconds = e.seconds(tier), value = e.value(tier);
            String key = e.kind();
            switch (key) {
                case "interaction_product" -> text.add(tr("milk", seconds, e.item().orElseThrow().getDescription(),
                        e.container().orElseThrow().getDescription(), e.capacity()));
                case "extra_wool" -> text.add(tr("wool_bonus", seconds,
                        e.min() == e.max() ? e.min() : e.min() + "–" + e.max()));
                case "wool_regrowth" -> text.add(tr("regrow", seconds));
                case "fattening" -> text.add(tr("fatten", seconds, e.capacity()));
                case "periodic_drop" -> {
                    if (spec.entity().equals(net.minecraft.resources.ResourceLocation.withDefaultNamespace("mooshroom")))
                        text.add(tr("mushrooms", seconds));
                    else {
                        var items = e.items().stream().map(i -> i.getDescription().getString())
                                .collect(java.util.stream.Collectors.joining(tr("or").getString()));
                        text.add(tr("drop", seconds, items));
                    }
                }
                case "extra_drop" -> text.add(tr("loot", e.min(), e.max(), e.item().orElseThrow().getDescription()));
                case "egg_laying", "scute", "pollination", "sniffing", "dash", "morning_gift" -> text.add(tr(key, value));
                case "attribute_modifier" -> {
                    var a = e.attribute().orElseThrow();
                    if (a.equals(Attributes.MOVEMENT_SPEED))
                        text.add(tr("speed", value));
                    else if (a.equals(Attributes.JUMP_STRENGTH)) text.add(tr("jump", value));
                    else if (a.equals(Attributes.FLYING_SPEED)) text.add(tr("flight", value));
                    else text.add(tr("attr", Component.translatable(a.value().getDescriptionId()), value));
                }
                case "mob_effect" -> potions.add(e.potion().orElseThrow().value().getDisplayName().copy()
                        .append(" " + level(value)));
                case "strider_heat", "cooling" -> text.add(tr(key));
                case "life_support" -> text.add(tr(key, e.extraCost()));
            }
        }
        if (!potions.isEmpty()) text.add(spec.effects().getFirst().kind().equals("mob_effect") ? 0 : text.size(), tr("obtain", potions.stream().map(Component::getString)
                .collect(java.util.stream.Collectors.joining(tr("and").getString()))));
        return text;
    }
}
