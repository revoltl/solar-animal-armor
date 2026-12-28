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
import net.minecraft.world.effect.MobEffect;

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
        return p != null && p.has("morning_gift")
                ? p.effect("morning_gift").value(cat.getData(SolarArmor.HARNESS).tier()) / 100d : fallback;
    }

    public record Effect(ResourceLocation type, int seconds, int reduction, int min, int max, int capacity,
                         Optional<Item> item, Optional<Item> cooked, Optional<Item> container, List<Item> items,
                         Optional<Holder<Attribute>> attribute, Optional<Holder<MobEffect>> potion,
                         int base, int step, int extraCost) {
        private static final Codec<Integer> COUNT = Codec.intRange(1, 64);
        private static final Codec<Effect> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("type").forGetter(Effect::type),
                Codec.intRange(1, 1000000).optionalFieldOf("base_seconds", 60).forGetter(Effect::seconds),
                Codec.intRange(0, 33).optionalFieldOf("reduction_per_level", 10).forGetter(Effect::reduction),
                COUNT.optionalFieldOf("min", 1).forGetter(Effect::min),
                COUNT.optionalFieldOf("max", 1).forGetter(Effect::max),
                COUNT.optionalFieldOf("capacity", 3).forGetter(Effect::capacity),
                BuiltInRegistries.ITEM.byNameCodec().optionalFieldOf("item").forGetter(Effect::item),
                BuiltInRegistries.ITEM.byNameCodec().optionalFieldOf("cooked_item").forGetter(Effect::cooked),
                BuiltInRegistries.ITEM.byNameCodec().optionalFieldOf("container").forGetter(Effect::container),
                BuiltInRegistries.ITEM.byNameCodec().listOf().optionalFieldOf("items", List.of()).forGetter(Effect::items),
                BuiltInRegistries.ATTRIBUTE.holderByNameCodec().optionalFieldOf("attribute").forGetter(Effect::attribute),
                BuiltInRegistries.MOB_EFFECT.holderByNameCodec().optionalFieldOf("effect").forGetter(Effect::potion),
                Codec.intRange(0, 1000).optionalFieldOf("base", 1).forGetter(Effect::base),
                Codec.intRange(0, 1000).optionalFieldOf("per_level", 0).forGetter(Effect::step),
                Codec.intRange(0, 48000).optionalFieldOf("extra_energy_cost", 2).forGetter(Effect::extraCost)
        ).apply(i, Effect::new));

        public String kind() { return type.getPath(); }
        public int seconds(ArmorTier tier) {
            return Math.max(1, (seconds * (100 - reduction * tier.ordinal()) + 50) / 100);
        }
        public int interval(ArmorTier tier) { return seconds(tier) * 20; }
        public int value(ArmorTier tier) {
            int raw = base + step * tier.ordinal();
            return switch (kind()) {
                case "dash" -> Math.min(99, raw);
                case "morning_gift" -> Math.min(100, raw);
                case "mob_effect" -> Math.clamp(raw, 1, 256);
                case "sniffing" -> Math.max(1, raw);
                default -> raw;
            };
        }
        public int speedPercent(ArmorTier tier) {
            return kind().equals("sniffing") ? value(tier) * 100 : 100 + value(tier);
        }
        int count(LivingEntity mob) { return min + mob.getRandom().nextInt(max - min + 1); }
    }

    public record Spec(ResourceLocation entity, int energy, int cold, double growth, double breeding,
                boolean frost, boolean enabled, int restartTicks, List<Effect> effects) {
        static final Codec<Spec> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("entity").forGetter(Spec::entity),
                Codec.intRange(1, 48000).optionalFieldOf("energy_cost", 2).forGetter(Spec::energy),
                Codec.intRange(1, 48000).optionalFieldOf("cold_energy_cost", 4).forGetter(Spec::cold),
                Codec.doubleRange(1, 100).optionalFieldOf("growth_multiplier", 1.5).forGetter(Spec::growth),
                Codec.doubleRange(1, 100).optionalFieldOf("breeding_multiplier", 1.25).forGetter(Spec::breeding),
                Codec.BOOL.optionalFieldOf("temperature_protection", true).forGetter(Spec::frost),
                Codec.BOOL.optionalFieldOf("enabled", true).forGetter(Spec::enabled),
                Codec.intRange(1, 12000).optionalFieldOf("restart_ticks", 20).forGetter(Spec::restartTicks),
                Effect.CODEC.listOf().optionalFieldOf("effects", List.of()).forGetter(Spec::effects)
        ).apply(i, Spec::new));
    }

    public static final class Profile {
        final Spec spec;
        final Map<String, Effect> effects = new HashMap<>();
        final List<Effect> modifiers = new ArrayList<>();
        int features;
        final Effect milk, pork, drop, extraWool, regrow, support;
        final boolean protect;
        final Effect timer;
        final List<Effect> potions = new ArrayList<>();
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
                if (key.equals("mob_effect")) {
                    e.potion.orElseThrow();
                    potions.add(e);
                    continue;
                }
                if (effects.put(key, e) != null) throw new IllegalArgumentException("Duplicate effect " + key);
                switch (key) {
                    case "interaction_product" -> { e.item.orElseThrow(); e.container.orElseThrow(); }
                    case "fattening", "extra_drop" -> e.item.orElseThrow();
                    case "periodic_drop" -> {
                        if (e.items.isEmpty()) throw new IllegalArgumentException("Missing drops");
                    }
                    case "strider_heat" -> features |= Harness.STRIDER;
                    case "morning_gift" -> features |= Harness.GIFT;
                    case "dash" -> features |= Harness.DASH;
                    case "extra_wool", "wool_regrowth", "temperature_protection", "egg_laying", "scute",
                         "pollination", "sniffing", "life_support", "cooling" -> {}
                    default -> throw new IllegalArgumentException("Unknown effect " + key);
                }
            }
            milk = effect("interaction_product");
            pork = effect("fattening");
            drop = effect("periodic_drop");
            extraWool = effect("extra_wool");
            regrow = effect("wool_regrowth");
            support = effect("life_support");
            protect = spec.frost || has("temperature_protection");
            timer = spec.effects.stream().filter(e -> switch(e.kind()) {
                case "egg_laying", "scute", "pollination", "sniffing" -> true;
                default -> false;
            }).findFirst().orElse(null);
        }
        int flags(ArmorTier tier) {
            return has("dash") ? features | (effect("dash").value(tier) << 9) : features;
        }
        Effect effect(String key) { return effects.get(key); }
        boolean has(String key) { return effects.containsKey(key); }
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
