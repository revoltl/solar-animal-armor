package com.ruivo.solar;

import com.google.gson.*;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.*;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.*;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.item.Item;

import java.util.*;

public final class Profiles extends SimpleJsonResourceReloadListener {
    private record Index(Map<ResourceLocation, Profile> names, Map<net.minecraft.world.entity.EntityType<?>, Profile> types) {}
    private static volatile Index profiles = new Index(Map.of(), Map.of());
    public Profiles() { super(new Gson(), "animal_profiles"); }
    public static List<ResourceLocation> ids() { return profiles.names.keySet().stream().sorted().toList(); }
    static List<Spec> specs() {
        return profiles.names.values().stream().map(p -> p.spec).sorted(Comparator.comparing(Spec::entity)).toList();
    }
    public static Profile get(LivingEntity mob) { return profiles.types.get(mob.getType()); }

    public static double giftChance(LivingEntity cat, double fallback) {
        Profile p = get(cat);
        return p != null && p.has("morning_gift") ? p.effect("morning_gift").tuning.chance() : fallback;
    }

    public record Tuning(double multiplier, double chance, double reduction, int extraCost) {
        static final com.mojang.serialization.MapCodec<Tuning> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.doubleRange(1, 100).optionalFieldOf("multiplier", 1.5).forGetter(Tuning::multiplier),
                Codec.doubleRange(0, 1).optionalFieldOf("chance", 0.9).forGetter(Tuning::chance),
                Codec.doubleRange(0, 0.9).optionalFieldOf("cooldown_reduction", 0.3).forGetter(Tuning::reduction),
                Codec.intRange(0, 48000).optionalFieldOf("extra_energy_cost", 2).forGetter(Tuning::extraCost)
        ).apply(i, Tuning::new));
    }

    public record Effect(ResourceLocation type, int interval, int min, int max, int required, int capacity,
                         Optional<Item> item, Optional<Item> cooked, Optional<Item> container,
                         List<Integer> thresholds, int bonus, Optional<Holder<Attribute>> attribute, double amount, Tuning tuning) {
        private static final Codec<Integer> TIME = Codec.intRange(1, 100000000);
        private static final Codec<Integer> COUNT = Codec.intRange(1, 64);
        private static final Codec<Effect> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("type").forGetter(Effect::type),
                TIME.optionalFieldOf("interval", 1200).forGetter(Effect::interval),
                COUNT.optionalFieldOf("min", 1).forGetter(Effect::min),
                COUNT.optionalFieldOf("max", 1).forGetter(Effect::max),
                TIME.optionalFieldOf("required_ticks", 1200).forGetter(Effect::required),
                COUNT.optionalFieldOf("capacity", 3).forGetter(Effect::capacity),
                BuiltInRegistries.ITEM.byNameCodec().optionalFieldOf("item").forGetter(Effect::item),
                BuiltInRegistries.ITEM.byNameCodec().optionalFieldOf("cooked_item").forGetter(Effect::cooked),
                BuiltInRegistries.ITEM.byNameCodec().optionalFieldOf("container").forGetter(Effect::container),
                TIME.listOf().optionalFieldOf("thresholds", List.of()).forGetter(Effect::thresholds),
                COUNT.optionalFieldOf("bonus_per_level", 1).forGetter(Effect::bonus),
                BuiltInRegistries.ATTRIBUTE.holderByNameCodec().optionalFieldOf("attribute").forGetter(Effect::attribute),
                Codec.doubleRange(0, 100).optionalFieldOf("amount", 1.0).forGetter(Effect::amount),
                Tuning.CODEC.forGetter(Effect::tuning)
        ).apply(i, Effect::new));

        int level(int ticks) {
            int result = 0;
            for (int threshold : thresholds) if (ticks >= threshold) result++;
            return result;
        }
        int count(LivingEntity mob) { return min + mob.getRandom().nextInt(max - min + 1); }
    }

    public record Spec(ResourceLocation entity, int energy, int cold, double growth, double breeding,
                boolean frost, boolean enabled, double armor, int restartTicks, List<Effect> effects) {
        static final Codec<Spec> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("entity").forGetter(Spec::entity),
                Codec.intRange(1, 48000).optionalFieldOf("energy_cost", 2).forGetter(Spec::energy),
                Codec.intRange(1, 48000).optionalFieldOf("cold_energy_cost", 4).forGetter(Spec::cold),
                Codec.doubleRange(1, 100).optionalFieldOf("growth_multiplier", 1.5).forGetter(Spec::growth),
                Codec.doubleRange(1, 100).optionalFieldOf("breeding_multiplier", 1.25).forGetter(Spec::breeding),
                Codec.BOOL.optionalFieldOf("temperature_protection", true).forGetter(Spec::frost),
                Codec.BOOL.optionalFieldOf("enabled", true).forGetter(Spec::enabled),
                Codec.doubleRange(0, 30).optionalFieldOf("armor_bonus", 2.0).forGetter(Spec::armor),
                Codec.intRange(1, 12000).optionalFieldOf("restart_ticks", 20).forGetter(Spec::restartTicks),
                Effect.CODEC.listOf().optionalFieldOf("effects", List.of()).forGetter(Spec::effects)
        ).apply(i, Spec::new));
    }

    public static final class Profile {
        final Spec spec;
        final Map<String, Effect> effects = new HashMap<>();
        final List<Effect> modifiers = new ArrayList<>();
        int features;
        final Effect milk, pork, drop, mushrooms, extraWool, regrow, heal, support;
        final boolean protect, products;
        final int timerRate;
        Profile(Spec spec) {
            this.spec = spec;
            for (Effect e : spec.effects) {
                String key = e.type.getPath();
                if (!e.type.getNamespace().equals(SolarArmor.ID) || e.min > e.max)
                    throw new IllegalArgumentException("Invalid effect " + e);
                if (key.equals("attribute_modifier")) {
                    e.attribute.orElseThrow();
                    modifiers.add(e);
                    continue;
                }
                if (effects.put(key, e) != null) throw new IllegalArgumentException("Duplicate effect " + key);
                switch (key) {
                    case "interaction_product" -> { e.item.orElseThrow(); e.container.orElseThrow(); }
                    case "fattening" -> {
                        e.item.orElseThrow();
                        if (e.thresholds.isEmpty() || e.thresholds.size() * e.bonus > 64 ||
                                !e.thresholds.equals(e.thresholds.stream().sorted().distinct().toList()))
                            throw new IllegalArgumentException("Invalid thresholds");
                    }
                    case "periodic_drop", "extra_drop" -> e.item.orElseThrow();
                    case "strider_heat" -> features |= Harness.STRIDER;
                    case "morning_gift" -> features |= Harness.GIFT;
                    case "dash" -> features |= Harness.DASH | ((int)Math.round(e.tuning.reduction * 100) << 9);
                    case "extra_wool", "wool_regrowth", "growth_boost", "breeding_boost", "regeneration",
                         "temperature_protection", "egg_laying", "scute", "pollination", "sniffing",
                         "life_support", "cooling", "mushrooms" -> {}
                    default -> throw new IllegalArgumentException("Unknown effect " + key);
                }
            }
            milk = effect("interaction_product");
            pork = effect("fattening");
            drop = effect("periodic_drop");
            mushrooms = effect("mushrooms");
            extraWool = effect("extra_wool");
            regrow = effect("wool_regrowth");
            heal = effect("regeneration");
            support = effect("life_support");
            protect = spec.frost || has("temperature_protection");
            products = milk != null || pork != null || drop != null || mushrooms != null;
            String timer = switch (spec.entity.getPath()) {
                case "chicken" -> "egg_laying";
                case "armadillo" -> "scute";
                case "bee" -> "pollination";
                case "sniffer" -> "sniffing";
                default -> effects.keySet().stream().filter(Set.of("egg_laying", "scute", "pollination", "sniffing")::contains)
                        .findFirst().orElse("");
            };
            timerRate = has(timer) ? (int)Math.round(effect(timer).tuning.multiplier * 1000) : 0;
        }
        Effect effect(String key) { return effects.get(key); }
        boolean has(String key) { return effects.containsKey(key); }
        double rate(String key, double fallback) { return has(key) ? effect(key).amount : fallback; }
    }

    @Override protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager resources, ProfilerFiller profiler) {
        Map<ResourceLocation, Profile> loaded = new HashMap<>();
        new TreeMap<>(files).forEach((path, json) -> {
            try {
                Spec spec = Spec.CODEC.parse(JsonOps.INSTANCE, CommonConfig.apply(json)).getOrThrow();
                if (spec.enabled) loaded.put(spec.entity, new Profile(spec));
                else loaded.remove(spec.entity);
            } catch (RuntimeException ex) {
                LogUtils.getLogger().error("Invalid animal profile {}", path, ex);
            }
        });
        var types = new IdentityHashMap<net.minecraft.world.entity.EntityType<?>, Profile>();
        loaded.forEach((id, profile) -> BuiltInRegistries.ENTITY_TYPE.getOptional(id).ifPresent(type -> types.put(type, profile)));
        profiles = new Index(Map.copyOf(loaded), types);
        LogUtils.getLogger().info("Loaded {} solar animal profiles", loaded.size());
    }
}
