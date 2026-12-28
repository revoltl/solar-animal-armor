package com.ruivo.solar;

import java.math.BigDecimal;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.MushroomCow;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.animal.armadillo.Armadillo;
import net.minecraft.world.item.Items;
import snownee.jade.api.*;
import snownee.jade.api.config.IPluginConfig;
import snownee.jade.api.ui.BoxStyle;
import snownee.jade.api.ui.IElementHelper;
import static com.ruivo.solar.SolarArmor.*;

@WailaPlugin
public final class JadeIntegration implements IWailaPlugin {
    private static final ResourceLocation COLLECTOR_BAR = id("collector_bar");
    private static final ResourceLocation DROP_TIMER = id("drop_timer");
    private static final ArmorTier[] TIERS = ArmorTier.values();

    @Override public void register(IWailaCommonRegistration common) {
        common.registerEntityDataProvider(Provider.INSTANCE, Mob.class);
        common.registerBlockDataProvider(CollectorProvider.INSTANCE, CollectorEntity.class);
    }

    @Override public void registerClient(IWailaClientRegistration client) {
        client.registerEntityComponent(Provider.INSTANCE, Mob.class);
        client.registerBlockComponent(CollectorProvider.INSTANCE, CollectorBlock.class);
        // This runs after Jade's providers, regardless of the user's custom sort order.
        // Leave vanilla lines alone when our provider is disabled or data is pending.
        client.addTooltipCollectedCallback((box, access) -> {
            var tip = box.getTooltip();
            if (access instanceof BlockAccessor block && block.getBlock() instanceof CollectorBlock
                    && !tip.get(COLLECTOR_BAR).isEmpty()) tip.remove(JadeIds.UNIVERSAL_ENERGY_STORAGE);
            if (access instanceof EntityAccessor entity && access.getServerData().contains(ID)) {
                if ((entity.getEntity() instanceof Chicken || entity.getEntity() instanceof Armadillo)
                        && !tip.get(DROP_TIMER).isEmpty()) tip.remove(JadeIds.MC_NEXT_ENTITY_DROP);
                // Jade normally reports the raw age in ticks. Preserve its setting and its
                // own localized line, but account for extra growth or cooldown ticks.
                int ticks = access.getServerData().getCompound(ID).getInt("ageTicks");
                if (ticks != 0 && !tip.get(Provider.INSTANCE.getUid()).isEmpty()) {
                    boolean baby = ticks < 0;
                    Component remaining = time((int)Math.ceil(Math.abs((double)ticks) / Math.max(1f, access.tickRate())));
                    tip.replace(baby ? JadeIds.MC_MOB_GROWTH : JadeIds.MC_MOB_BREEDING,
                            Component.translatable(baby ? "jade.mobgrowth.time" : "jade.mobbreeding.time", remaining));
                }
            }
        });
    }

    private static MutableComponent label(String key, Object... args) {
        return msg("jade." + key, args).copy();
    }

    private static Component time(int seconds) {
        if (seconds < 60) return label("seconds", seconds);
        if (seconds % 60 == 0) return label("minutes", seconds / 60);
        return label("duration", seconds / 60, seconds % 60);
    }

    private static String number(double n) {
        return BigDecimal.valueOf(n).stripTrailingZeros().toPlainString();
    }

    private static boolean details(Accessor<?> access) {
        return access.showDetails() || (access.getPlayer() != null && access.getPlayer().isShiftKeyDown());
    }

    private static void energy(ITooltip tip, int stored, int capacity, ResourceLocation key) {
        var ui = IElementHelper.get();
        float ratio = Math.clamp((float)stored / capacity, 0f, 1f);
        var text = label("energy", ArmorItem.format(stored), ArmorItem.format(capacity)).withStyle(ChatFormatting.WHITE);
        var style = ui.progressStyle().color(0xff106684, 0xff10455f);
        tip.add(ui.progress(ratio, text, style, BoxStyle.getNestedBox(), true).tag(key));
    }

    private enum CollectorProvider implements IBlockComponentProvider, IServerDataProvider<BlockAccessor> {
        INSTANCE;
        @Override public ResourceLocation getUid() { return id("collector"); }

        @Override public void appendServerData(CompoundTag data, BlockAccessor access) {
            if (!(access.getBlockEntity() instanceof CollectorEntity be)) return;
            CompoundTag t = new CompoundTag();
            data.put(ID, t);
            t.putInt("energy", be.port.getEnergyStored());
            t.putBoolean("paused", be.paused());
            t.putInt("animals", be.animals);
            t.putInt("in", be.lastIn);
            t.putInt("out", be.lastOut);
            t.putBoolean("scanned", be.freshScan());
            t.putBoolean("noSurplus", be.noSurplus());
        }

        @Override public void appendTooltip(ITooltip tip, BlockAccessor access, IPluginConfig config) {
            if (!access.getServerData().contains(ID)) return;
            var t = access.getServerData().getCompound(ID);
            int stored = t.getInt("energy");
            energy(tip, stored, CollectorEntity.CAPACITY, COLLECTOR_BAR);
            boolean expand = details(access);
            if (t.getBoolean("paused")) {
                tip.add(label("paused").withStyle(ChatFormatting.YELLOW));
            } else {
                int count = t.getInt("animals");
                boolean full = stored >= CollectorEntity.CAPACITY;
                boolean empty = t.getBoolean("scanned") && count == 0;
                if (full) tip.add(label("full").withStyle(ChatFormatting.GOLD));
                if (count > 0 || expand) tip.add(label("animals", count));
                if (!full && empty) tip.add(label("no_animals"));
                if (!full && count > 0 && t.getBoolean("noSurplus")) tip.add(label("no_surplus"));
                if (expand || t.getInt("in") != 0 || t.getInt("out") != 0) {
                    tip.add(label("input", ArmorItem.format(t.getInt("in"))));
                    tip.add(label("output", ArmorItem.format(t.getInt("out"))));
                }
            }
            if (expand) {
                tip.add(label("radius", CollectorEntity.RADIUS));
                tip.add(label("limit", ArmorItem.format(CollectorEntity.RATE)));
            }
        }
    }

    private enum Provider implements IEntityComponentProvider, IServerDataProvider<EntityAccessor> {
        INSTANCE;
        @Override public ResourceLocation getUid() { return id("harness"); }

        @Override public void appendServerData(CompoundTag data, EntityAccessor access) {
            if (!(access.getEntity() instanceof Mob mob)) return;
            Harness h = mob.getExistingDataOrNull(HARNESS);
            if (h == null || !h.equipped()) return;
            CompoundTag tag = new CompoundTag();
            data.put(ID, tag);
            tag.putInt("fe", h.energy);
            tag.putInt("tier", h.tier().ordinal());
            tag.putBoolean("care", h.critical());
            tag.putBoolean("powered", h.powered());
            tag.putBoolean("cold", h.cold());
            tag.putInt("gen", h.generation);
            tag.putInt("cost", h.powered() ? h.cost : 0);
            if (h.tier() == ArmorTier.QUANTUM && h.linked()) {
                CollectorEntity machine = h.link().resolve(mob.getServer());
                tag.putString("link", machine == null ? "offline" : machine.paused() ? "link_paused" : "linked");
            }
            var p = Profiles.get(mob);
            if (p == null) return;
            if (h.powered() && mob instanceof AgeableMob animal && animal.getAge() != 0) {
                int age = animal.getAge();
                double rate = age < 0 ? p.rate("growth_boost", p.spec.growth()) : p.rate("breeding_boost", p.spec.breeding());
                if (rate > 1) tag.putInt("ageTicks", (int)Math.copySign(Math.ceil(Math.abs((double)age) / rate), age));
            }
            if (mob.isBaby()) return;
            // Pending production is read without flushing, so inspecting the entity
            // never resets its batching deadline or advances any gameplay clock.
            int pending = h.pendingUnits();
            if (p.milk != null) {
                tag.putInt("milk", h.product);
                tag.putInt("milkTicks", h.productTime + pending);
            }
            if (mob instanceof Sheep sheep && h.powered()) {
                if (p.regrow != null && sheep.isSheared()) tag.putInt("regrow", h.regrowth);
                if (p.extraWool != null) tag.putInt("bonus", h.wool);
            }
            if (p.pork != null) tag.putInt("fat", h.fat + pending);
            if (p.drop != null) tag.putInt("drop", h.dropTime + pending);
            if (p.mushrooms != null && mob instanceof MushroomCow) tag.putInt("mushrooms", h.mushroomProgress());
            if (p.has("egg_laying") && mob instanceof Chicken c && !c.isChickenJockey()) tag.putInt("eggs", c.eggTime);
            if (p.has("scute") && mob instanceof Armadillo arm) tag.putInt("scute", arm.scuteTime);
        }

        @Override public void appendTooltip(ITooltip tip, EntityAccessor access, IPluginConfig config) {
            if (!(access.getEntity() instanceof Mob mob) || !access.getServerData().contains(ID)) return;
            var t = access.getServerData().getCompound(ID);
            ArmorTier tier = TIERS[Math.clamp(t.getInt("tier"), 0, TIERS.length - 1)];
            tip.add(tier.item().getDescription().copy().withStyle(ChatFormatting.GOLD));
            int fe = t.getInt("fe");
            energy(tip, fe, tier.capacity, getUid());
            boolean powered = t.getBoolean("powered");
            boolean expand = details(access);
            var spec = ProfileList.specs.get(BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()));
            if (spec == null) {
                tip.add(label("unsupported").withStyle(ChatFormatting.YELLOW));
                return;
            }
            if (!powered) {
                tip.add(label(fe == 0 ? "empty" : "stopped").withStyle(ChatFormatting.RED));
            } else if (fe < tier.capacity / 10) {
                tip.add(label("low").withStyle(ChatFormatting.YELLOW));
            }
            if (t.getBoolean("care")) tip.add(label("care").withStyle(ChatFormatting.RED));
            if (tier == ArmorTier.QUANTUM) {
                var link = t.contains("link") ? t.getString("link") : "unlinked";
                if (link.equals("offline") || link.equals("link_paused")) tip.add(label(link).withStyle(ChatFormatting.YELLOW));
                else if (expand) tip.add(label(link));
            }
            if (powered && mob.isBaby()) {
                double growth = spec.growth();
                for (var e : spec.effects()) if (e.type().getPath().equals("growth_boost")) growth = e.amount();
                tip.add(label("growth", number(growth)));
            }
            for (var e : spec.effects()) {
                if (!mob.isBaby()) production(tip, t, tier, e, mob, powered, expand);
                if (powered) bonus(tip, e, tier, mob);
            }
            if (expand) {
                if (powered) tip.add(label(t.getBoolean("cold") ? "cold" : t.getInt("gen") > 0 ? "solar" : "battery"));
                tip.add(label("generation", ArmorItem.format(t.getInt("gen"))));
                tip.add(label("usage", ArmorItem.format(t.getInt("cost"))));
            }
        }
    }

    private static Component remaining(int ticks, ArmorTier tier) {
        return time((int)Math.ceil(Math.max(0, ticks) / (5d * tier.productionQuarters)));
    }

    private static void production(ITooltip tip, CompoundTag t, ArmorTier tier, Profiles.Effect e,
                                   Mob mob, boolean powered, boolean expand) {
        switch (e.type().getPath()) {
            case "interaction_product" -> {
                if (!t.contains("milk")) return;
                int n = t.getInt("milk");
                tip.add(label(n > e.capacity() ? "surplus_stock" : "stock",
                        e.item().orElseThrow().getDescription(), n, e.capacity()));
                if (n > 0 && (expand || !powered || n >= e.capacity())) {
                    tip.add(label("collect", e.container().orElseThrow().getDescription()).withStyle(ChatFormatting.GREEN));
                }
                if (powered && n < e.capacity()) tip.add(label("next", remaining(e.interval() - t.getInt("milkTicks"), tier)));
            }
            case "wool_regrowth" -> {
                if (t.contains("regrow")) tip.add(label("regrow", Math.min(100, t.getInt("regrow") * 100L / e.interval())));
            }
            case "extra_wool" -> {
                if (!t.contains("bonus")) return;
                int progress = t.getInt("bonus");
                if (progress >= e.required()) tip.add(label("wool_ready").withStyle(ChatFormatting.GREEN));
                else tip.add(label("wool", progress * 100L / e.required()));
            }
            case "fattening" -> {
                if (!t.contains("fat")) return;
                int ticks = t.getInt("fat");
                int level = e.level(ticks);
                tip.add(label("fat", level < LEVELS.size() ? LEVELS.get(level) : level));
                if (level > 0) tip.add(label("meat", e.item().orElseThrow().getDescription(), level * e.bonus()));
                if (powered && level < e.thresholds().size()) {
                    tip.add(label("level_up", remaining(e.thresholds().get(level) - ticks, tier)));
                }
            }
            case "periodic_drop" -> {
                if (powered && t.contains("drop")) {
                    tip.add(label("drop", e.item().orElseThrow().getDescription(), remaining(e.interval() - t.getInt("drop"), tier)));
                }
            }
            case "mushrooms" -> {
                if (powered && t.contains("mushrooms") && mob instanceof MushroomCow cow) {
                    var item = cow.getVariant() == MushroomCow.MushroomType.BROWN ? Items.BROWN_MUSHROOM : Items.RED_MUSHROOM;
                    tip.add(label("drop", item.getDescription(), remaining(e.interval() - t.getInt("mushrooms"), tier)));
                }
            }
            case "egg_laying", "scute" -> {
                String key = e.type().getPath().equals("egg_laying") ? "eggs" : "scute";
                if (!t.contains(key)) return;
                double rate = powered ? Math.round(e.tuning().multiplier() * 1000) * tier.productionQuarters / 4000d : 1;
                int seconds = (int)Math.ceil(t.getInt(key) / (20 * rate));
                tip.add(label(key, time(Math.max(0, seconds))), DROP_TIMER);
            }
        }
    }

    private static final List<String> LEVELS = List.of("0", "Ⅰ", "Ⅱ", "Ⅲ", "Ⅳ");

    private static void bonus(ITooltip tip, Profiles.Effect e, ArmorTier tier, Mob mob) {
        switch (e.type().getPath()) {
            case "attribute_modifier" -> {
                var attribute = e.attribute().orElseThrow();
                if (mob.getAttribute(attribute) != null) {
                    tip.add(label("attribute", Component.translatable(attribute.value().getDescriptionId()), percent(e.amount())));
                }
            }
            case "regeneration" -> tip.add(label("heal", time((int)Math.ceil(e.interval() / 20d)), number(e.amount())));
            case "dash" -> tip.add(label("dash", percent(e.tuning().reduction())));
            case "strider_heat" -> tip.add(label("strider"));
            case "morning_gift" -> tip.add(label("gift", percent(e.tuning().chance())));
            case "life_support" -> {
                if (!mob.isInWaterRainOrBubble()) tip.add(label("support"));
            }
            case "cooling" -> tip.add(label("cooling"));
            case "pollination", "sniffing" -> {
                if (!mob.isBaby()) tip.add(label(e.type().getPath(), number(e.tuning().multiplier() * tier.productionQuarters / 4)));
            }
        }
    }

    private static String percent(double fraction) {
        return number(Math.round(fraction * 10000) / 100d);
    }
}
