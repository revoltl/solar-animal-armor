package com.ruivo.solar;

import net.minecraft.world.item.ItemStack;

public enum ArmorTier {
    SOLAR(1, 4), EFFICIENT(4, 5), SMART(16, 6), QUANTUM(64, 8);

    public final int multiplier, capacity, productionQuarters;
    ArmorTier(int multiplier, int quarters) {
        this.multiplier = multiplier;
        this.capacity = SolarArmor.CAPACITY * multiplier;
        this.productionQuarters = quarters;
    }
    public int peak() { return 12 * multiplier; }
    public boolean smart() { return ordinal() >= SMART.ordinal(); }
    public static ArmorTier of(ItemStack stack) {
        return stack.getItem() instanceof ArmorItem item ? item.tier : SOLAR;
    }
    public ArmorItem item() {
        return switch (this) {
            case SOLAR -> SolarArmor.ARMOR.get();
            case EFFICIENT -> SolarArmor.EFFICIENT.get();
            case SMART -> SolarArmor.SMART.get();
            case QUANTUM -> SolarArmor.QUANTUM.get();
        };
    }
}
