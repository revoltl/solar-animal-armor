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
    private record Rule(String effect, String field, ModConfigSpec.IntValue value) {}
    private static final ModConfigSpec.BooleanValue FROST;
    public static final ModConfigSpec SPEC;

    static {
        B.translation(PREFIX + "general").push("general");
        FROST = B.translation(PREFIX + "frost").worldRestart().define("freezeProtection", true);
        setting("energy_cost", 2, 1, 48000);
        setting("cold_energy_cost", 4, 1, 48000);
        setting("growth_percent", 50, 0, 9900);
        setting("breeding_percent", 25, 0, 9900);
        setting("restart_seconds", 1, 1, 600);
        B.pop();
        B.translation(PREFIX + "farm").push("farm");
        setting("cow/interaction_product/base_seconds", 300, 1, 1000000);
        setting("cow/interaction_product/reduction_per_level", 10, 0, 33);
        setting("cow/interaction_product/capacity", 3, 1, 64);
        setting("goat/interaction_product/base_seconds", 300, 1, 1000000);
        setting("goat/interaction_product/reduction_per_level", 10, 0, 33);
        setting("goat/interaction_product/capacity", 3, 1, 64);
        setting("sheep/extra_wool/base_seconds", 60, 1, 1000000);
        setting("sheep/extra_wool/reduction_per_level", 10, 0, 33);
        setting("sheep/extra_wool/min", 1, 1, 64);
        setting("sheep/extra_wool/max", 2, 1, 64);
        setting("sheep/wool_regrowth/base_seconds", 180, 1, 1000000);
        setting("sheep/wool_regrowth/reduction_per_level", 10, 0, 33);
        setting("pig/fattening/base_seconds", 300, 1, 1000000);
        setting("pig/fattening/reduction_per_level", 10, 0, 33);
        setting("pig/fattening/capacity", 4, 1, 4);
        setting("chicken/egg_laying/base", 50, 0, 1000);
        setting("chicken/egg_laying/per_level", 50, 0, 1000);
        setting("armadillo/scute/base", 50, 0, 1000);
        setting("armadillo/scute/per_level", 50, 0, 1000);
        setting("bee/pollination/base", 50, 0, 1000);
        setting("bee/pollination/per_level", 50, 0, 1000);
        setting("sniffer/sniffing/base", 2, 1, 100);
        setting("sniffer/sniffing/per_level", 1, 0, 100);
        setting("mooshroom/periodic_drop/base_seconds", 300, 1, 1000000);
        setting("mooshroom/periodic_drop/reduction_per_level", 10, 0, 33);
        setting("rabbit/periodic_drop/base_seconds", 600, 1, 1000000);
        setting("rabbit/periodic_drop/reduction_per_level", 10, 0, 33);
        setting("turtle/periodic_drop/base_seconds", 900, 1, 1000000);
        setting("turtle/periodic_drop/reduction_per_level", 10, 0, 33);
        setting("trader_llama/periodic_drop/base_seconds", 120, 1, 1000000);
        setting("trader_llama/periodic_drop/reduction_per_level", 10, 0, 33);
        setting("fox/periodic_drop/base_seconds", 600, 1, 1000000);
        setting("fox/periodic_drop/reduction_per_level", 10, 0, 33);
        setting("panda/periodic_drop/base_seconds", 600, 1, 1000000);
        setting("panda/periodic_drop/reduction_per_level", 10, 0, 33);
        B.pop();
        B.translation(PREFIX + "mobility").push("mobility");
        setting("fox/movement_speed/base", 5, 0, 1000);
        setting("fox/movement_speed/per_level", 5, 0, 1000);
        setting("horse/movement_speed/base", 10, 0, 1000);
        setting("horse/movement_speed/per_level", 5, 0, 1000);
        setting("horse/jump_strength/base", 5, 0, 1000);
        setting("horse/jump_strength/per_level", 5, 0, 1000);
        setting("donkey/movement_speed/base", 15, 0, 1000);
        setting("donkey/movement_speed/per_level", 5, 0, 1000);
        setting("mule/movement_speed/base", 15, 0, 1000);
        setting("mule/movement_speed/per_level", 5, 0, 1000);
        setting("llama/movement_speed/base", 15, 0, 1000);
        setting("llama/movement_speed/per_level", 5, 0, 1000);
        setting("camel/dash/base", 25, 0, 99);
        setting("camel/dash/per_level", 5, 0, 99);
        setting("strider/movement_speed/base", 5, 0, 1000);
        setting("strider/movement_speed/per_level", 5, 0, 1000);
        setting("parrot/flying_speed/base", 5, 0, 1000);
        setting("parrot/flying_speed/per_level", 5, 0, 1000);
        setting("allay/flying_speed/base", 20, 0, 1000);
        setting("allay/flying_speed/per_level", 5, 0, 1000);
        setting("allay/movement_speed/base", 20, 0, 1000);
        setting("allay/movement_speed/per_level", 5, 0, 1000);
        B.pop();
        B.translation(PREFIX + "care").push("care");
        setting("wolf/resistance/base", 1, 1, 5);
        setting("wolf/resistance/per_level", 1, 0, 5);
        setting("wolf/strength/base", 1, 1, 10);
        setting("wolf/strength/per_level", 1, 0, 10);
        setting("cat/morning_gift/base", 85, 0, 100);
        setting("cat/morning_gift/per_level", 5, 0, 100);
        setting("parrot/resistance/base", 1, 1, 5);
        setting("parrot/resistance/per_level", 1, 0, 5);
        setting("axolotl/life_support/extra_energy_cost", 2, 0, 48000);
        setting("snow_golem/resistance/base", 1, 1, 5);
        setting("snow_golem/resistance/per_level", 1, 0, 5);
        B.pop();
        SPEC = B.build();
    }

    // Selectors are either a shared property or species/effect/property.
    private static void setting(String selector, int initial, int min, int max) {
        String key = selector.replaceAll("/+", "_");
        String[] parts = selector.split("/");
        B.translation(PREFIX + key).worldRestart();
        var value = B.defineInRange(key, initial, min, max);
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
            if (effect.equals("mob_effect")) effect = e.get("effect").getAsString().replace("minecraft:", "");
            applyRules(e, effect, id);
        }
        return profile;
    }

    private static void applyRules(JsonObject target, String effect, String id) {
        for (Rule r : RULES.getOrDefault(id, List.of())) {
            if (r.effect.equals(effect) && !r.value.get().equals(r.value.getDefault())) {
                int value = r.value.get();
                switch (r.field) {
                    case "growth_percent" -> target.addProperty("growth_multiplier", 1 + value / 100d);
                    case "breeding_percent" -> target.addProperty("breeding_multiplier", 1 + value / 100d);
                    case "restart_seconds" -> target.addProperty("restart_ticks", value * 20);
                    default -> target.addProperty(r.field, value);
                }
                if (effect.equals("extra_wool") && target.has("min") && target.has("max")
                        && target.get("min").getAsInt() > target.get("max").getAsInt()) {
                    target.addProperty(r.field.equals("min") ? "max" : "min", r.value.get());
                }
            }
        }
    }
}
