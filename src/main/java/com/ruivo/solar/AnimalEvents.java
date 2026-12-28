package com.ruivo.solar;

import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.*;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.SnowGolem;
import net.minecraft.world.entity.animal.camel.Camel;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.*;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import static com.ruivo.solar.SolarArmor.*;

public final class AnimalEvents {
    private static boolean allowed(Player player, LivingEntity animal) {
        if (!(animal instanceof OwnableEntity pet)) return true;
        UUID owner = pet.getOwnerUUID();
        return owner == null || owner.equals(player.getUUID());
    }

    @SubscribeEvent public static void interact(EntityInteract event) {
        if (!(event.getTarget() instanceof Mob animal) || !animal.isAlive() || event.getEntity().isSpectator()) return;
        Player player = event.getEntity();
        ItemStack held = event.getItemStack();
        boolean client = animal.level().isClientSide;
        Harness h = animal.hasData(HARNESS) ? animal.getData(HARNESS) : null;
        boolean wearing = client ? display(animal) != 0 : h != null && h.equipped();
        boolean install = held.getItem() instanceof ArmorItem;
        boolean remove = wearing && player.isShiftKeyDown() && event.getHand() == net.minecraft.world.InteractionHand.MAIN_HAND &&
                (animal instanceof AbstractHorse ? held.is(Items.STICK) : held.isEmpty());
        if (!install && !wearing) return;
        Profiles.Profile p = Profiles.get(animal);
        if (install && !wearing && !(client ? ProfileList.client.contains(BuiltInRegistries.ENTITY_TYPE.getKey(animal.getType())) : p != null)) return;

        if (install || remove) {
            if (!client) {
                if (!allowed(player, animal)) player.displayClientMessage(msg("owner"), true);
                else if (install && wearing) player.displayClientMessage(msg("already"), true);
                else {
                    if (remove) {
                        player.getInventory().placeItemBackInInventory(h.remove(animal));
                    } else {
                        h = animal.getData(HARNESS);
                        h.equip(held.copyWithCount(1));
                        h.protection(animal, true);
                        held.consume(1, player);
                        h.refresh(animal);
                    }
                    animal.playSound(remove ? SoundEvents.ARMOR_EQUIP_LEATHER.value() : SoundEvents.ARMOR_EQUIP_IRON.value());
                }
            }
        } else {
            if (client || p == null) return;
            Profiles.Effect product = p.effect("interaction_product");
            if (product == null || !held.is(product.container().orElseThrow())) return;
            if (h.product > 0) {
                h.product--;
                player.setItemInHand(event.getHand(), ItemUtils.createFilledResult(held, player, new ItemStack(product.item().orElseThrow())));
                animal.playSound(SoundEvents.BOTTLE_FILL);
                h.refresh(animal);
            } else player.displayClientMessage(msg("waiting", product.item().orElseThrow().getDescription(),
                    Math.min(100, h.milk.elapsed() * 100L / product.interval(h.tier()))), true);
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(client));
    }

    @SubscribeEvent public static void tick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof Mob mob) || !mob.isAlive()) return;
        if (!mob.level().isClientSide) {
            Harness h = mob.getExistingDataOrNull(HARNESS);
            if (h != null && h.equipped()) h.tick(mob, Profiles.get(mob));
        }
        // Apply the same cooldown acceleration to rider prediction and the server.
        if (mob instanceof Camel camel && camel.dashCooldown > 1 && active(mob, Harness.DASH)) {
            int percent = (display(mob) >> 9) & 127;
            int duration = 100 - percent;
            long phase = (long)camel.tickCount * percent;
            int extra = (int)((phase + percent) / duration - phase / duration);
            camel.dashCooldown = Math.max(1, camel.dashCooldown - extra);
        }
    }

    @SubscribeEvent public static void damage(LivingIncomingDamageEvent event) {
        LivingEntity animal = event.getEntity();
        if (!animal.hasData(HARNESS)) return;
        Harness h = animal.getData(HARNESS);
        if (h.protects() && event.getSource().is(DamageTypes.FREEZE)) event.setCanceled(true);
        if (animal instanceof SnowGolem && h.cooling() && event.getSource().is(DamageTypes.ON_FIRE)
                && !animal.isOnFire() && animal.level().getBiome(animal.blockPosition()).is(BiomeTags.SNOW_GOLEM_MELTS))
            event.setCanceled(true);
    }

    @SubscribeEvent public static void conversion(LivingConversionEvent.Post event) {
        LivingEntity original = event.getEntity();
        if (!original.hasData(HARNESS) || original.level().isClientSide) return;
        Harness h = original.getData(HARNESS);
        if (!h.equipped()) return;
        LivingEntity target = event.getOutcome();
        ItemStack armor = h.remove(original);
        if (Profiles.get(target) != null) target.getData(HARNESS).equip(armor);
        else original.spawnAtLocation(armor);
    }

    @SubscribeEvent public static void drops(LivingDropsEvent event) {
        LivingEntity mob = event.getEntity();
        if (!mob.hasData(HARNESS)) return;
        Harness h = mob.getData(HARNESS);
        Profiles.Profile p = Profiles.get(mob);
        if (p != null && !mob.isBaby() && mob.level().getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_DOMOBLOOT)) {
            if (p.has("fattening")) {
                Profiles.Effect e = p.effect("fattening");
                int bonus = Math.min(e.capacity(), h.fat);
                boolean cooked = mob.isOnFire() || event.getSource().is(DamageTypeTags.IS_FIRE)
                        || e.cooked().isPresent() && event.getDrops().stream().anyMatch(drop -> drop.getItem().is(e.cooked().get()));
                if (bonus > 0) add(event, new ItemStack(cooked ? e.cooked().orElse(e.item().get()) : e.item().get(), bonus));
            }
            if (p.has("extra_drop") && h.powered()) {
                Profiles.Effect e = p.effect("extra_drop");
                add(event, new ItemStack(e.item().orElseThrow(), e.count(mob)));
            }
        }
        if (h.equipped()) add(event, h.remove(mob));
    }

    private static void add(LivingDropsEvent event, ItemStack stack) {
        LivingEntity mob = event.getEntity();
        ItemEntity drop = new ItemEntity(mob.level(), mob.getX(), mob.getY(), mob.getZ(), stack);
        drop.setDefaultPickUpDelay();
        event.getDrops().add(drop);
    }
}
