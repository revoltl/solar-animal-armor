package com.ruivo.solar;

import com.ruivo.solar.Profiles.Effect;
import com.ruivo.solar.Profiles.Profile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Unit;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.animal.*;
import net.minecraft.world.entity.animal.armadillo.Armadillo;
import net.minecraft.world.entity.animal.axolotl.Axolotl;
import net.minecraft.world.entity.animal.sniffer.Sniffer;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.util.INBTSerializable;

import static com.ruivo.solar.SolarArmor.*;

public final class Harness implements INBTSerializable<CompoundTag> {
    public static final int OFF = 1, SOLAR = 2, BATTERY = 3, COLD = 4, LOW = 5, READY = 6;
    public static final int POWER = 8, STRIDER = 16, GIFT = 32, DASH = 64;
    private static final ResourceLocation PROTECTION = id("insulation");
    private static final ResourceLocation BOOST = id("boost");
    private ItemStack armor = ItemStack.EMPTY;
    int energy, generation, cost, product, productTime, wool, regrowth, fat, dropTime, healing;
    private int mushroomTime, productionCarry, timerCarry, careCooldown;
    private int pending, deadline, lastFlags = -1;
    private int baseCost, solarDelta, restartReserve;
    private ArmorTier tier = ArmorTier.SOLAR;
    private boolean critical;
    private boolean connected;
    boolean connected() { return connected; }
    CollectorLink link() { return armor.get(LINK); }
    boolean cold() { return cold; }
    int mushroomProgress() { return mushroomTime + pending; }
    int pendingUnits() { return pending; }
    private long nextLink = Long.MIN_VALUE;
    ArmorTier tier() { return tier; }
    boolean linked() { return armor.has(LINK); }
    boolean critical() { return critical; }
    int surplus(int limit) {
        if (!equipped() || !powered || limit <= 0) return 0;
        int extracted = Math.clamp(energy - tier.capacity * 4 / 5, 0, limit);
        energy -= extracted;
        return extracted;
    }
    double ageFraction;
    private boolean cold, powered;
    private Profile previous;
    private long sampleAt;
    boolean equipped() { return !armor.isEmpty(); }
    boolean powered() { return powered; }

    private ItemStack flush() {
        settle();
        if (equipped()) armor.set(ENERGY, energy);
        return armor;
    }

    @Override public CompoundTag serializeNBT(HolderLookup.Provider provider) {
        CompoundTag tag = new CompoundTag();
        if (equipped()) tag.put("armor", flush().save(provider));
        tag.putInt("product", product);
        tag.putInt("productTime", productTime);
        tag.putInt("wool", wool);
        tag.putInt("regrowth", regrowth);
        tag.putInt("fat", fat);
        tag.putInt("dropTime", dropTime);
        tag.putInt("mushroomTime", mushroomTime);
        tag.putInt("healing", healing);
        tag.putInt("productionCarry", productionCarry);
        tag.putInt("timerMilli", timerCarry);
        tag.putInt("care", careCooldown);
        tag.putDouble("ageFraction", ageFraction);
        return tag;
    }
    @Override public void deserializeNBT(HolderLookup.Provider provider, CompoundTag tag) {
        if (tag.contains("armor")) equip(ItemStack.parseOptional(provider, tag.getCompound("armor")));
        product = tag.getInt("product");
        productTime = tag.getInt("productTime");
        wool = tag.getInt("wool");
        regrowth = tag.getInt("regrowth");
        fat = tag.getInt("fat");
        dropTime = tag.getInt("dropTime");
        mushroomTime = tag.getInt("mushroomTime");
        healing = tag.getInt("healing");
        productionCarry = Math.floorMod(tag.getInt("productionCarry"), 4);
        timerCarry = tag.contains("timerMilli") ? Math.floorMod(tag.getInt("timerMilli"), 4000)
                : Math.floorMod(tag.getInt("timerCarry"), 8) * 500;
        careCooldown = tag.getInt("care");
        ageFraction = tag.getDouble("ageFraction");
    }

    void equip(ItemStack stack) {
        settle();
        lastFlags = -1;
        armor = stack.getItem() instanceof ArmorItem ? stack : ItemStack.EMPTY;
        tier = ArmorTier.of(armor);
        energy = ArmorItem.energy(armor);
        connected = false;
        nextLink = Long.MIN_VALUE;
        sampleAt = Long.MIN_VALUE;
    }

    ItemStack remove(LivingEntity animal) {
        ItemStack result = flush();
        armor = ItemStack.EMPTY;
        stop(animal);
        animal.removeData(DISPLAY);
        return result;
    }

    private void stop(LivingEntity animal) {
        settle();
        if (powered) attributes(animal, previous, false);
        regeneration(animal, false);
        powered = false;
        critical = connected = false;
        previous = null;
        wool = regrowth = 0;
    }

    private void regeneration(LivingEntity animal, boolean apply) {
        if (apply) {
            animal.addEffect(new MobEffectInstance(MobEffects.REGENERATION,
                    MobEffectInstance.INFINITE_DURATION, tier.ordinal(), false, false));
            return;
        }
        MobEffectInstance active = animal.getEffect(MobEffects.REGENERATION);
        if (active != null && active.getDuration() == MobEffectInstance.INFINITE_DURATION
                && active.getAmplifier() == tier.ordinal())
            animal.removeEffect(MobEffects.REGENERATION);
    }

    // Weather and sky obstruction are sampled once per second, spread across entity IDs.
    // Use solar time directly. Vanilla isDay() also returns false during thunderstorms.
    private void sample(LivingEntity animal, Profile p, long now) {
        Level level = animal.level();
        BlockPos pos = BlockPos.containing(animal.getX(), animal.getBoundingBox().maxY, animal.getZ());
        cold = animal.isInPowderSnow || level.getBiome(animal.blockPosition()).value().coldEnoughToSnow(animal.blockPosition());
        long time = Math.floorMod(level.getDayTime(), 24000);
        generation = level.dimensionType().hasSkyLight() && !level.dimensionType().hasFixedTime()
                && time < 12000 && level.canSeeSky(pos)
                ? tier.multiplier * (level.isThundering() ? 1 : level.isRaining() ? 4 : 12) : 0;
        baseCost = cold ? p.spec.cold() : p.spec.energy();
        if (tier.smart() && baseCost > p.spec.energy()) baseCost -= (baseCost - p.spec.energy()) / 2;
        solarDelta = generation - baseCost;
        restartReserve = reserve(p, baseCost);
        sampleAt = now + 20 - Math.floorMod(now + animal.getId(), 20);
    }

    // Require a short uninterrupted run when weak sunlight cannot cover the load.
    // In darkness even the last usable FE of a precharged item remain available.
    private int reserve(Profile p, int load) {
        return generation > 0 && generation < load
                ? Math.min(tier.capacity, (load - generation) * p.spec.restartTicks()) : 0;
    }

    void tick(LivingEntity animal, Profile profile) {
        if (!equipped()) return;
        if (profile == null) {
            stop(animal);
            generation = cost = 0;
            int display = OFF | (tier.ordinal() << 7);
            sync(animal, display);
            return;
        }
        long now = animal.level().getGameTime();
        if (now >= sampleAt || previous != profile) {
            settle();
            sample(animal, profile, now);
        }
        boolean dry = profile.support != null && animal instanceof Axolotl && !animal.isInWaterRainOrBubble();
        cost = dry ? baseCost + profile.support.tuning().extraCost() : baseCost;
        if (tier == ArmorTier.QUANTUM && now >= nextLink && linked()) {
            nextLink = now + 20 - Math.floorMod(now + animal.getId(), 20);
            CollectorEntity machine = armor.get(LINK).resolve(animal.getServer());
            connected = machine != null && !machine.paused();
            if (connected) machine.wireless(this);
        }
        int next = energy + (dry ? generation - cost : solarDelta);
        boolean running = next >= 0 && (powered || energy >= (dry ? reserve(profile, cost) : restartReserve));
        energy = Math.min(tier.capacity, running ? next : energy + generation);
        if (previous != profile || powered != running) {
            if (powered) attributes(animal, previous, false);
            if (running) {
                attributes(animal, profile, true);
                regeneration(animal, true);
            } else {
                settle();
                wool = regrowth = 0;
                regeneration(animal, false);
            }
            previous = profile;
            powered = running;
        }
        critical = running && tier.smart() && animal.getHealth() < animal.getMaxHealth() * .5f;
        if (running) {
            if (careCooldown > 0) careCooldown--;
            if (critical && careCooldown == 0 && energy >= 200) {
                animal.heal(2);
                energy -= 200;
                careCooldown = 200;
            }
            if (dry && animal.getAirSupply() < animal.getMaxAirSupply()) animal.setAirSupply(animal.getMaxAirSupply());
            if (protects() && animal.getTicksFrozen() > 0) animal.setTicksFrozen(0);
            production(animal, profile);
        }
        refresh(animal);
    }

    boolean protects() {
        return powered && previous.protect;
    }
    boolean cooling() { return powered && previous.has("cooling"); }

    boolean woolReady() {
        return powered && previous.extraWool != null && wool >= previous.extraWool.required();
    }
    void refresh(LivingEntity animal) {
        boolean harvest = product > 0 || (animal instanceof Sheep sheep && !sheep.isSheared() && woolReady());
        int lamp = harvest ? READY : !powered ? OFF :
                critical || energy < tier.capacity / 10 ? LOW : cold ? COLD : generation > 0 ? SOLAR : BATTERY;
        int flags = lamp | (tier.ordinal() << 7) | (powered ? POWER | previous.features : 0);
        sync(animal, flags);
    }

    private void sync(LivingEntity animal, int flags) {
        if (flags != lastFlags) {
            animal.setData(DISPLAY, flags);
            lastFlags = flags;
        }
    }

    private static void attributes(LivingEntity mob, Profile profile, boolean apply) {
        AttributeInstance armor = mob.getAttribute(Attributes.ARMOR);
        if (armor != null) {
            armor.removeModifier(PROTECTION);
            if (apply) armor.addTransientModifier(new AttributeModifier(PROTECTION, profile.spec.armor(), AttributeModifier.Operation.ADD_VALUE));
        }
        for (Effect effect : profile.modifiers) {
            AttributeInstance stat = mob.getAttribute(effect.attribute().orElseThrow());
            if (stat == null) continue;
            stat.removeModifier(BOOST);
            if (apply) stat.addTransientModifier(new AttributeModifier(BOOST, effect.amount(), AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    private void production(LivingEntity mob, Profile p) {
        if (p.heal != null && ++healing >= p.heal.interval()) {
            healing = 0;
            if (mob.getHealth() < mob.getMaxHealth()) mob.heal((float)p.rate("regeneration", 1));
        }
        if (mob instanceof AgeableMob growing && growing.getAge() != 0) {
            int age = growing.getAge();
            ageFraction += Math.max(0, (age < 0 ? p.rate("growth_boost", p.spec.growth())
                    : p.rate("breeding_boost", p.spec.breeding())) - 1);
            int extra = (int)ageFraction;
            if (extra > 0) {
                ageFraction -= extra;
                growing.setAge(age < 0 ? Math.min(0, age + extra) : Math.max(0, age - extra));
            }
        }
        if (mob.isBaby()) return;
        if (p.products || mob instanceof Sheep) {
            productionCarry += tier.productionQuarters;
            int units = productionCarry / 4;
            productionCarry %= 4;
            if (p.products) {
                pending += units;
                if (pending >= deadline) processBatch(mob, p);
            }
            if (mob instanceof Sheep sheep) {
                if (p.extraWool != null) wool = Math.min(p.extraWool.required(), wool + units);
                if (!sheep.isSheared()) regrowth = 0;
                else if (p.regrow != null && (regrowth += units) >= p.regrow.interval()) {
                    sheep.setSheared(false);
                    regrowth = 0;
                }
            }
        }
        if (p.timerRate == 0) return;

        // Vanilla already advances these timers by one. Add only the surplus over 1x.
        timerCarry += p.timerRate * tier.productionQuarters - 4000;
        int advance = timerCarry / 4000;
        timerCarry %= 4000;
        if (advance == 0) return;
        if (mob instanceof Chicken chicken && p.has("egg_laying") && !chicken.isChickenJockey() && chicken.eggTime > 1)
            chicken.eggTime = Math.max(1, chicken.eggTime - advance);
        if (mob instanceof Armadillo armadillo && p.has("scute") && armadillo.scuteTime > 1)
            armadillo.scuteTime = Math.max(1, armadillo.scuteTime - advance);
        if (mob instanceof Bee bee && p.has("pollination")) {
            bee.stayOutOfHiveCountdown = Math.max(0, bee.stayOutOfHiveCountdown - advance);
            bee.remainingCooldownBeforeLocatingNewFlower = Math.max(0, bee.remainingCooldownBeforeLocatingNewFlower - advance);
            bee.remainingCooldownBeforeLocatingNewHive = Math.max(0, bee.remainingCooldownBeforeLocatingNewHive - advance);
        }
        if (mob instanceof Sniffer sniffer && p.has("sniffing")) {
            var brain = sniffer.getBrain();
            long ticks = brain.getTimeUntilExpiry(MemoryModuleType.SNIFF_COOLDOWN);
            if (ticks > 1) brain.setMemoryWithExpiry(MemoryModuleType.SNIFF_COOLDOWN, Unit.INSTANCE, Math.max(1, ticks - advance));
        }
    }

    // Passive counters only. A batch never crosses a reward boundary. Keep sheep,
    // vanilla timers, health and the spendable FE balance exact on every tick.
    void settle() {
        if (pending > 0) {
            Profile p = previous;
            if (p.milk != null && product < p.milk.capacity()) productTime += pending;
            if (p.pork != null) fat = Math.min(p.pork.thresholds().getLast(), fat + pending);
            if (p.drop != null) dropTime += pending;
            if (p.mushrooms != null) mushroomTime = Math.min(p.mushrooms.interval() + 1, mushroomTime + pending);
            pending = 0;
        }
        deadline = 0;
    }

    private void processBatch(LivingEntity mob, Profile p) {
        settle();
        deadline = 20 * tier.productionQuarters / 4;
        if (p.milk != null && product < p.milk.capacity()) {
            while (productTime >= p.milk.interval() && product < p.milk.capacity()) {
                productTime -= p.milk.interval();
                product++;
            }
            if (product == p.milk.capacity()) productTime = 0;
            else deadline = Math.min(deadline, p.milk.interval() - productTime);
        }
        if (p.drop != null) {
            int due = Math.min(2, dropTime / p.drop.interval());
            dropTime %= p.drop.interval();
            for (int i = 0; i < due; i++)
                mob.spawnAtLocation(new ItemStack(p.drop.item().orElseThrow(), p.drop.count(mob)));
            deadline = Math.min(deadline, p.drop.interval() - dropTime);
        }
        if (p.mushrooms != null && mob instanceof MushroomCow cow) {
            int due = Math.min(2, mushroomTime / p.mushrooms.interval());
            mushroomTime %= p.mushrooms.interval();
            for (int i = 0; i < due; i++)
                cow.spawnAtLocation(cow.getVariant() == MushroomCow.MushroomType.BROWN ? Items.BROWN_MUSHROOM : Items.RED_MUSHROOM);
            deadline = Math.min(deadline, p.mushrooms.interval() - mushroomTime);
        }
    }

    // Vanilla stops ticking the bee while it is stored. Reserve the entire
    // reduced nectar stay in the occupant snapshot only, never the live bee.
    public static net.minecraft.world.level.block.entity.BeehiveBlockEntity.Occupant hiveStay(
            Entity entity, net.minecraft.world.level.block.entity.BeehiveBlockEntity.Occupant original) {
        if (!(entity instanceof Bee bee) || !bee.hasNectar() || !bee.hasData(HARNESS)) return original;
        Harness h = bee.getData(HARNESS);
        if (!h.powered || h.cost <= 0 || !h.previous.has("pollination")) return original;
        double speed = h.previous.effect("pollination").tuning().multiplier() * h.tier.productionQuarters / 4;
        int duration = (int)Math.ceil(original.minTicksInHive() / speed);
        long fee = (long)duration * h.cost;
        if (duration >= original.minTicksInHive() || fee > h.energy) return original;
        var tag = original.entityData().copyTag();
        var state = tag.getCompound(net.neoforged.neoforge.attachment.AttachmentHolder.ATTACHMENTS_NBT_KEY)
                .getCompound(id("harness").toString());
        if (!state.contains("armor")) return original;
        var stack = h.armor.copy();
        stack.set(ENERGY, h.energy - (int)fee);
        state.put("armor", stack.save(bee.registryAccess()));
        return new net.minecraft.world.level.block.entity.BeehiveBlockEntity.Occupant(
                net.minecraft.world.item.component.CustomData.of(tag), original.ticksInHive(), duration);
    }

    public static void shear(Sheep sheep) {
        if (sheep.level().isClientSide || !sheep.hasData(HARNESS)) return;
        Harness h = sheep.getData(HARNESS);
        if (h.woolReady()) {
            int bonus = h.previous.effect("extra_wool").count(sheep);
            for (int i = 0; i < bonus; i++) sheep.spawnAtLocation(Sheep.ITEM_BY_DYE.get(sheep.getColor()), 1);
        }
        h.wool = h.regrowth = 0;
        if (h.equipped()) h.refresh(sheep);
    }
}
