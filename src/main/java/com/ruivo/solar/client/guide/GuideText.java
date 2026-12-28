package com.ruivo.solar.client.guide;

import com.ruivo.solar.*;
import com.ruivo.solar.client.ClientEvents;
import com.ruivo.solar.client.guide.SolarJei.Page;
import net.minecraft.network.chat.Component;
import java.math.BigDecimal;
import java.util.*;

final class GuideText {
    private static final String[] REGENERATION_LEVELS = {"I", "II", "III", "IV"};
    static Component tr(String key, Object... args) { return SolarArmor.msg("guide." + key, args); }

    private static String num(double v) {
        return BigDecimal.valueOf(v).setScale(3, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    private static Component time(int ticks, ArmorTier tier) {
        long s = (long)Math.ceil(ticks / (5.0 * tier.productionQuarters));
        if (s < 60) return tr("sec", s);
        return s % 60 == 0 ? tr("min", s/60) : tr("time", s/60, s%60);
    }

    static List<Component> body(Page page, ArmorTier tier) {
        var text = new ArrayList<Component>();
        double speed = tier.productionQuarters / 4d;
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
            text.add(SolarArmor.msg("tip.speed", tier.productionQuarters * 25));
            text.add(tr("regeneration", REGENERATION_LEVELS[tier.ordinal()]));
            return text;
        }
        double growth = spec.growth(), breed = spec.breeding();
        for (var e : spec.effects()) {
            String key = e.type().getPath();
            switch (key) {
                case "interaction_product" -> {
                    text.add(tr("milk", time(e.interval(), tier), e.item().orElseThrow().getDescription(), e.capacity()));
                    text.add(tr("bottle", e.container().orElseThrow().getDescription()));
                }
                case "extra_wool" -> text.add(tr("wool_bonus", time(e.required(), tier),
                        e.min() == e.max() ? e.min() : e.min()+"–"+e.max()));
                case "wool_regrowth" -> text.add(tr("regrow", time(e.interval(), tier)));
                case "fattening" -> {
                    text.add(tr("fatten"));
                    int level = 0;
                    for (int threshold : e.thresholds())
                        text.add(tr("milestone", time(threshold,tier), ++level * e.bonus(), e.item().orElseThrow().getDescription()));
                    text.add(tr("retain"));
                    e.cooked().ifPresent(item -> text.add(tr("cooked", item.getDescription())));
                }
                case "periodic_drop" -> text.add(tr("drop", time(e.interval(), tier),
                        e.min() == e.max() ? e.min() : e.min()+"–"+e.max(), e.item().orElseThrow().getDescription()));
                case "extra_drop" -> text.add(tr("loot", e.min(), e.max(), e.item().orElseThrow().getDescription()));
                case "mushrooms" -> text.add(tr("mushrooms", time(e.interval(), tier)));
                case "egg_laying", "scute", "pollination", "sniffing" -> text.add(tr(key, num(e.tuning().multiplier()*speed)));
                case "attribute_modifier" -> text.add(tr("attr", Component.translatable(e.attribute().orElseThrow().value().getDescriptionId()), num(e.amount()*100)));
                case "strider_heat", "cooling" -> text.add(tr(key));
                case "life_support" -> text.add(tr(key, e.tuning().extraCost()));
                case "morning_gift" -> text.add(tr(key, num(e.tuning().chance()*100)));
                case "dash" -> text.add(tr(key, Math.round(e.tuning().reduction()*100)));
                case "growth_boost" -> growth = e.amount();
                case "breeding_boost" -> breed = e.amount();
                case "temperature_protection" -> {}
                case "regeneration" -> {
                    text.add(tr("heal", time(e.interval(), ArmorTier.SOLAR), num(e.amount())));
                }
            }
        }
        // Only describe deviations from the ordinary growth and breeding rates here.
        if (growth != 1.5 && growth > 1) text.add(tr("growth", num(growth)));
        if (breed != 1.25 && breed > 1) text.add(tr("breed", num(breed)));
        if (spec.armor() != 2) text.add(tr("defense", num(spec.armor())));
        if (text.isEmpty()) text.add(tr("common"));
        return text;
    }
}
