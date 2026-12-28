package com.ruivo.solar;

import com.google.gson.*;
import net.neoforged.neoforge.common.ModConfigSpec;
import java.util.*;

// A default value leaves a data pack's setting intact. Overrides are applied
// to the server's raw profile once, before codec validation and network sync.
public final class CommonConfig {
    private static final String PREFIX = SolarArmor.ID + ".configuration.";
    private static final ModConfigSpec.Builder B = new ModConfigSpec.Builder();
    private static final Map<String, List<Rule>> RULES = new HashMap<>();
    private record Rule(String effect, String field, ModConfigSpec.ConfigValue<? extends Number> value) {}
    private static final ModConfigSpec.ConfigValue<List<? extends Integer>> PIG_TIMES;
    private static final ModConfigSpec.BooleanValue FROST;
    public static final ModConfigSpec SPEC;

    static {
        B.comment("Overrides for all worlds. Default values defer to data packs. 20 ticks = 1 second.",
                "A bonus of 0.15 means +15%. Reopen the world after editing.");
        B.translation(PREFIX + "general").push("general");
        FROST = B.translation(PREFIX + "frost").worldRestart().define("freezeProtection", true);
        setting("energy_cost", 2, 1, 48000);
        setting("cold_energy_cost", 4, 1, 48000);
        setting("armor_bonus", 2.0, 0, 30);
        setting("growth_multiplier", 1.5, 1, 100);
        setting("breeding_multiplier", 1.25, 1, 100);
        setting("restart_ticks", 20, 1, 12000);
        B.pop();
        B.translation(PREFIX + "farm").push("farm");
        setting("cow/interaction_product/interval", 6000, 1, 100000000);
        setting("cow/interaction_product/capacity", 3, 1, 64);
        setting("goat/interaction_product/interval", 6000, 1, 100000000);
        setting("goat/interaction_product/capacity", 3, 1, 64);
        setting("sheep/extra_wool/required_ticks", 1200, 1, 100000000);
        setting("sheep/extra_wool/min", 1, 1, 64);
        setting("sheep/extra_wool/max", 2, 1, 64);
        setting("sheep/wool_regrowth/interval", 3600, 1, 100000000);
        setting("chicken/egg_laying/multiplier", 1.5, 1, 100);
        PIG_TIMES = B.comment("Ascending fattening thresholds in ticks, one per level, up to four levels.")
                .translation(PREFIX + "pig_times").worldRestart().defineList("pig_times",
                        List.of(6000, 12000, 24000, 48000), () -> 6000,
                        v -> v instanceof Integer n && n > 0 && n <= 100000000);
        setting("pig/fattening/bonus_per_level", 1, 1, 16);
        setting("mooshroom/mushrooms/interval", 6000, 1, 100000000);
        setting("rabbit/periodic_drop/interval", 12000, 1, 100000000);
        setting("armadillo/scute/multiplier", 1.5, 1, 100);
        setting("bee/pollination/multiplier", 1.5, 1, 100);
        setting("sniffer/sniffing/multiplier", 1.5, 1, 100);
        B.pop();
        B.translation(PREFIX + "mobility").push("mobility");
        setting("horse/movement_speed/amount", 0.15, 0, 10);
        setting("donkey/movement_speed/amount", 0.2, 0, 10);
        setting("mule/movement_speed/amount", 0.15, 0, 10);
        setting("llama/movement_speed/amount", 0.2, 0, 10);
        setting("trader_llama/movement_speed/amount", 0.2, 0, 10);
        setting("fox/movement_speed/amount", 0.15, 0, 10);
        setting("allay/movement_speed/amount", 0.2, 0, 10);
        setting("allay/flying_speed/amount", 0.2, 0, 10);
        setting("horse/jump_strength/amount", 0.1, 0, 10);
        setting("camel/dash/cooldown_reduction", 0.3, 0, 0.9);
        B.pop();
        B.translation(PREFIX + "care").push("care");
        setting("mule/regeneration/interval", 600, 1, 100000000);
        setting("fox/regeneration/interval", 800, 1, 100000000);
        setting("parrot/regeneration/interval", 800, 1, 100000000);
        setting("panda/regeneration/interval", 800, 1, 100000000);
        setting("wolf/regeneration/interval", 400, 1, 100000000);
        setting("cat/morning_gift/chance", 0.9, 0, 1);
        setting("axolotl/life_support/extra_energy_cost", 2, 0, 48000);
        setting("turtle//growth_multiplier", 2.0, 1, 100);
        setting("panda//growth_multiplier", 2.0, 1, 100);
        setting("turtle//breeding_multiplier", 1.75, 1, 100);
        setting("goat//breeding_multiplier", 1.75, 1, 100);
        B.pop();
        SPEC = B.build();
    }

    // Selectors are either a shared property or species/effect/property.
    private static void setting(String selector, Number initial, int min, double max) {
        String key = selector.replaceAll("/+", "_");
        String[] parts = selector.split("/");
        B.translation(PREFIX + key).worldRestart();
        ModConfigSpec.ConfigValue<? extends Number> value;
        if (initial instanceof Integer i) value = B.defineInRange(key, i, min, (int)max);
        else value = B.defineInRange(key, initial.doubleValue(), min, max);
        String animal = parts.length == 1 ? "*" : "minecraft:" + parts[0];
        RULES.computeIfAbsent(animal, k -> new ArrayList<>())
                .add(new Rule(parts.length == 1 ? "" : parts[1], parts[parts.length-1], value));
    }

    static JsonElement apply(JsonElement input) {
        if (!SPEC.isLoaded()) return input;
        JsonObject profile = input.getAsJsonObject().deepCopy();
        String id = profile.get("entity").getAsString();
        if (!id.contains(":")) id = "minecraft:" + id;
        applyRules(profile, "", "*");
        applyRules(profile, "", id);
        if (!FROST.get()) profile.addProperty("temperature_protection", false);
        if (!profile.has("effects")) return profile;
        JsonArray effects = profile.getAsJsonArray("effects");
        for (Iterator<JsonElement> it = effects.iterator(); it.hasNext();) {
            JsonObject e = it.next().getAsJsonObject();
            String effect = e.get("type").getAsString();
            if (!effect.startsWith(SolarArmor.ID + ":")) continue;
            effect = effect.substring(SolarArmor.ID.length()+1);
            if (!FROST.get() && effect.equals("temperature_protection")) { it.remove(); continue; }
            if (effect.equals("attribute_modifier")) {
                String attr = e.get("attribute").getAsString();
                if (!attr.startsWith("minecraft:generic.")) continue;
                effect = attr.substring("minecraft:generic.".length());
            }
            if (effect.equals("growth_boost") || effect.equals("breeding_boost")) {
                String property = effect.startsWith("growth") ? "growth_multiplier" : "breeding_multiplier";
                for (Rule rule : RULES.get("*")) {
                    if (rule.field.equals(property) && !rule.value.get().equals(rule.value.getDefault())) {
                        e.addProperty("amount", profile.get(property).getAsDouble());
                    }
                }
            }
            applyRules(e, effect, id);
            if (id.equals("minecraft:pig") && effect.equals("fattening")) {
                if (!PIG_TIMES.get().equals(PIG_TIMES.getDefault())) {
                    var times = new JsonArray();
                    PIG_TIMES.get().stream().sorted().distinct().limit(4).forEach(n -> times.add(n));
                    if (!times.isEmpty()) e.add("thresholds", times);
                }
                if (e.has("thresholds") && e.has("bonus_per_level")) {
                    int size = e.getAsJsonArray("thresholds").size();
                    if (size > 0 && size <= 64) e.addProperty("bonus_per_level", Math.min(64 / size, e.get("bonus_per_level").getAsInt()));
                }
            }
        }
        return profile;
    }

    private static void applyRules(JsonObject target, String effect, String id) {
        for (Rule r : RULES.getOrDefault(id, List.of())) {
            if (r.effect.equals(effect) && !r.value.get().equals(r.value.getDefault())) {
                target.addProperty(r.field, r.value.get());
                if (effect.equals("extra_wool") && target.has("min") && target.has("max")
                        && target.get("min").getAsInt() > target.get("max").getAsInt()) {
                    target.addProperty(r.field.equals("min") ? "max" : "min", r.value.get());
                }
            }
        }
    }
}
