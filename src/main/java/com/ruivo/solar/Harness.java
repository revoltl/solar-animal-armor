package com.ruivo.solar;

import com.ruivo.solar.Profiles.Effect;
import com.ruivo.solar.Profiles.Profile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Unit;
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
    int energy, generation, cost, product, fat;
    final Progress milk = new Progress(), wool = new Progress(), regrowth = new Progress(),
            feeding = new Progress(), drop = new Progress();
    private int timerCarry, pollenCarry, careCooldown, lastFlags = -1;
    private int timerPercent, features;

    // Preserve fractional ticks across tier switches. Only rescale on equip or reload.
    static final class Progress {
        private int duration;
        private double ticks;
        void configure(Effect e, ArmorTier tier) {
            if (e == null) return;
            int next = e.interval(tier);
            if (duration > 0 && duration != next) ticks = ticks / duration * next;
            duration = next;
        }
        boolean ready() { return duration > 0 && ticks + 1e-7 >= duration; }
        int elapsed() { return (int)(ticks + 1e-7); }
        void clear() { ticks = 0; }
        void advance() { if (!ready()) ticks++; }
        boolean complete() {
            advance();
            if (!ready()) return false;
            clear();
            return true;
        }
        void save(CompoundTag tag, String key) {
            if (ticks == 0) return;
            tag.putDouble(key, ticks);
            tag.putInt(key + "Duration", duration);
        }
        void load(CompoundTag tag, String key) {
            ticks = tag.getDouble(key);
            duration = tag.getInt(key + "Duration");
        }
    }
    private int baseCost, solarDelta, restartReserve;
    private ArmorTier tier = ArmorTier.SOLAR;
    private boolean critical;
    private boolean connected;
    boolean connected() { return connected; }
    CollectorLink link() { return armor.get(LINK); }
    boolean cold() { return cold; }
    private long nextLink = Long.MIN_VALUE;
    ArmorTier tier() { return tier; }
    boolean linked() { return armor.has(LINK); }
    boolean critical() { return critical; }
    boolean collectible() {
        return equipped() && powered && energy > tier.capacity * 4 / 5;
    }
    int surplus(int limit) {
        if (limit <= 0 || !collectible()) return 0;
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
        if (equipped()) armor.set(ENERGY, energy);
        return armor;
    }

    @Override public CompoundTag serializeNBT(HolderLookup.Provider provider) {
        CompoundTag tag = new CompoundTag();
        if (equipped()) tag.put("armor", flush().save(provider));
        tag.putInt("product", product);
        tag.putInt("fat", fat);
        milk.save(tag, "milk");
        feeding.save(tag, "feeding");
        wool.save(tag, "wool");
        regrowth.save(tag, "regrowth");
        drop.save(tag, "drop");
        tag.putInt("timer", timerCarry);
        tag.putInt("pollen", pollenCarry);
        tag.putInt("care", careCooldown);
        tag.putDouble("ageFraction", ageFraction);
        return tag;
    }
    @Override public void deserializeNBT(HolderLookup.Provider provider, CompoundTag tag) {
        if (tag.contains("armor")) equip(ItemStack.parseOptional(provider, tag.getCompound("armor")));
        product = tag.getInt("product");
        fat = tag.getInt("fat");
        milk.load(tag, "milk");
        feeding.load(tag, "feeding");
        wool.load(tag, "wool");
        regrowth.load(tag, "regrowth");
        drop.load(tag, "drop");
        timerCarry = tag.getInt("timer");
        pollenCarry = tag.getInt("pollen");
        careCooldown = tag.getInt("care");
        ageFraction = tag.getDouble("ageFraction");
    }

    void equip(ItemStack stack) {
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
        if (previous != null) attributes(animal, previous, false);
        protection(animal, false);
        SolarRegeneration.stop(animal);
        powered = false;
        critical = connected = false;
        previous = null;
    }

    private void initialize(LivingEntity animal, Profile p) {
        protection(animal, true);
        milk.configure(p.milk, tier);
        feeding.configure(p.pork, tier);
        wool.configure(p.extraWool, tier);
        regrowth.configure(p.regrow, tier);
        drop.configure(p.drop, tier);
        timerPercent = p.timer == null ? 100 : p.timer.speedPercent(tier);
        features = p.flags(tier);
    }

    public static void recoverOnDespawn(LivingEntity mob) {
        Harness h = mob.getExistingDataOrNull(HARNESS);
        if (h != null && h.equipped() && !mob.level().isClientSide) mob.spawnAtLocation(h.remove(mob));
    }

    public static int pollenBonus(Bee bee) {
        Harness h = bee.getExistingDataOrNull(HARNESS);
        if (h == null || !h.powered || bee.isBaby() || !h.previous.has("pollination")) return 0;
        h.pollenCarry += h.timerPercent - 100;
        int extra = h.pollenCarry / 100;
        h.pollenCarry %= 100;
        return extra;
    }

    // Weather    // Weather and sky obstruction are sampled once per second, spread across entity IDs.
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
            sample(animal, profile, now);
        }
        boolean dry = profile.support != null && animal instanceof Axolotl && !animal.isInWaterRainOrBubble();
        cost = dry ? baseCost + profile.support.extraCost() : baseCost;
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
            if (previous != null) attributes(animal, previous, false);
            if (previous != profile) initialize(animal, profile);
            if (running) attributes(animal, profile, true);
            else SolarRegeneration.stop(animal);
            previous = profile;
            powered = running;
        }
        critical = running && tier.smart() && animal.getHealth() < animal.getMaxHealth() * .5f;
        if (running) {
            SolarRegeneration.ensure(animal, tier.ordinal());
            for (int i = 0; i < profile.potions.size(); i++) {
                Effect e = profile.potions.get(i);
                SolarRegeneration.ensure(animal, e.potion().orElseThrow(), e.value(tier) - 1);
            }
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
        return powered && previous.extraWool != null && wool.ready();
    }
    void refresh(LivingEntity animal) {
        boolean harvest = product > 0 || (animal instanceof Sheep sheep && !sheep.isSheared() && woolReady());
        int lamp = harvest ? READY : !powered ? OFF :
                critical || energy < tier.capacity / 10 ? LOW : cold ? COLD : generation > 0 ? SOLAR : BATTERY;
        int flags = lamp | (tier.ordinal() << 7) | (powered ? POWER | features : 0);
        sync(animal, flags);
    }

    private void sync(LivingEntity animal, int flags) {
        if (flags != lastFlags) {
            animal.setData(DISPLAY, flags);
            lastFlags = flags;
        }
    }

    void protection(LivingEntity mob, boolean apply) {
        AttributeInstance armor = mob.getAttribute(Attributes.ARMOR);
        if (armor != null) {
            armor.removeModifier(PROTECTION);
            if (apply) armor.addTransientModifier(new AttributeModifier(PROTECTION, tier.armor, AttributeModifier.Operation.ADD_VALUE));
        }
    }

    private void attributes(LivingEntity mob, Profile profile, boolean apply) {
        if (!apply) for (Effect e : profile.potions) SolarRegeneration.stop(mob, e.potion().orElseThrow());
        for (Effect effect : profile.modifiers) {
            AttributeInstance stat = mob.getAttribute(effect.attribute().orElseThrow());
            if (stat == null) continue;
            stat.removeModifier(BOOST);
            if (apply) stat.addTransientModifier(new AttributeModifier(BOOST, effect.value(tier) / 100d, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    private void production(LivingEntity mob, Profile p) {
        if (mob instanceof AgeableMob growing && growing.getAge() != 0) {
            int age = growing.getAge();
            ageFraction += Math.max(0, (age < 0 ? p.spec.growth()
                    : p.spec.breeding()) - 1);
            int extra = (int)ageFraction;
            if (extra > 0) {
                ageFraction -= extra;
                growing.setAge(age < 0 ? Math.min(0, age + extra) : Math.max(0, age - extra));
            }
        }
        if (mob.isBaby()) return;
        if (p.milk != null && product < p.milk.capacity() && milk.complete()) product++;
        if (p.pork != null && fat < p.pork.capacity() && feeding.complete()) fat++;
        if (p.drop != null && drop.complete()) {
            var items = p.drop.items();
            mob.spawnAtLocation(new ItemStack(items.get(mob.getRandom().nextInt(items.size())), p.drop.count(mob)));
        }
        if (mob instanceof Sheep sheep) {
            if (p.extraWool != null) wool.advance();
            if (!sheep.isSheared()) regrowth.clear();
            else if (p.regrow != null && regrowth.complete()) sheep.setSheared(false);
        }
        if (timerPercent <= 100) return;
        timerCarry += timerPercent - 100;
        int advance = timerCarry / 100;
        timerCarry %= 100;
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

    // Vanilla stops ticking the bee while it is stored. Reserve the entire
    // reduced nectar stay in the occupant snapshot only, never the live bee.
    public static net.minecraft.world.level.block.entity.BeehiveBlockEntity.Occupant hiveStay(
            Entity entity, net.minecraft.world.level.block.entity.BeehiveBlockEntity.Occupant original) {
        if (!(entity instanceof Bee bee) || bee.isBaby() || !bee.hasNectar() || !bee.hasData(HARNESS)) return original;
        Harness h = bee.getData(HARNESS);
        if (!h.powered || h.cost <= 0 || !h.previous.has("pollination")) return original;
        double speed = h.timerPercent / 100d;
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
        h.wool.clear();
        h.regrowth.clear();
        if (h.equipped()) h.refresh(sheep);
    }
}
