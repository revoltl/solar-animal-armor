package com.ruivo.solar;

import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.common.EffectCure;

import static net.minecraft.world.effect.MobEffects.REGENERATION;

/** Only effects carrying this persistent NeoForge cure belong to the harness. */
public final class SolarRegeneration {
    private static final EffectCure POWER_LOSS = EffectCure.get("solar_animal_armor:power_loss");

    private SolarRegeneration() {}

    public static boolean owned(MobEffectInstance effect) {
        return effect != null && effect.getCures().contains(POWER_LOSS);
    }

    // Vanilla keeps ticking hidden effects. A shorter-lived layer may already be spent.
    public static MobEffectInstance remaining(MobEffectInstance effect) {
        while (effect != null && effect.getDuration() == 0) effect = effect.hiddenEffect;
        return effect;
    }

    static void ensure(LivingEntity mob, int amplifier) {
        ensure(mob, REGENERATION, amplifier);
    }

    static void ensure(LivingEntity mob, Holder<MobEffect> type, int amplifier) {
        var active = mob.getEffect(type);
        if (active != null && active.getAmplifier() >= amplifier) return;
        var solar = new MobEffectInstance(type, MobEffectInstance.INFINITE_DURATION,
                amplifier, false, false, false, active);
        solar.getCures().add(POWER_LOSS);
        if (active == null) mob.addEffect(solar);
        else mob.forceAddEffect(solar, null);
    }

    static void stop(LivingEntity mob) {
        stop(mob, REGENERATION);
        stop(mob, net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE);
        stop(mob, net.minecraft.world.effect.MobEffects.DAMAGE_BOOST);
    }

    static void stop(LivingEntity mob, Holder<MobEffect> type) {
        var active = mob.getEffect(type);
        if (!owned(active)) return;
        var previous = remaining(active.hiddenEffect);
        if (previous == null) mob.removeEffect(type);
        else mob.forceAddEffect(previous, null);
    }
}
