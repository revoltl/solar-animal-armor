package com.ruivo.solar;

import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.common.EffectCure;

import static net.minecraft.world.effect.MobEffects.REGENERATION;

/** Only effects carrying this persistent NeoForge cure belong to the harness. */
public final class SolarRegeneration {
    private static final EffectCure POWER_LOSS = EffectCure.get("solar_animal_armor:power_loss");

    private SolarRegeneration() {}

    public static boolean owned(MobEffectInstance effect) {
        return effect != null && effect.getEffect().equals(REGENERATION) && effect.getCures().contains(POWER_LOSS);
    }

    // Vanilla keeps ticking hidden effects. A shorter-lived layer may already be spent.
    public static MobEffectInstance remaining(MobEffectInstance effect) {
        while (effect != null && effect.getDuration() == 0) effect = effect.hiddenEffect;
        return effect;
    }

    static void ensure(LivingEntity mob, int amplifier) {
        var active = mob.getEffect(REGENERATION);
        if (active != null && active.getAmplifier() >= amplifier) return;
        var solar = new MobEffectInstance(REGENERATION, MobEffectInstance.INFINITE_DURATION,
                amplifier, false, false, false, active);
        solar.getCures().add(POWER_LOSS);
        if (active == null) mob.addEffect(solar);
        else mob.forceAddEffect(solar, null);
    }

    static void stop(LivingEntity mob) {
        var active = mob.getEffect(REGENERATION);
        if (!owned(active)) return;
        var previous = remaining(active.hiddenEffect);
        if (previous == null) mob.removeEffect(REGENERATION);
        else mob.forceAddEffect(previous, null);
    }

    // Older armored saves have no cure marker. Only recognize the exact old invisible
    // effect, including the copy vanilla hid under a temporary stronger potion.
    static void migrate(LivingEntity mob, int amplifier) {
        MobEffectInstance parent = null;
        for (var e = mob.getEffect(REGENERATION); e != null; e = e.hiddenEffect) {
            if (e.isInfiniteDuration() && e.getAmplifier() == amplifier
                    && !e.isAmbient() && !e.isVisible() && !e.showIcon()) {
                if (parent == null) e.getCures().add(POWER_LOSS);
                else parent.hiddenEffect = e.hiddenEffect;
                return;
            }
            parent = e;
        }
    }
}
