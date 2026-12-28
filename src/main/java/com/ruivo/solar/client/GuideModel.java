package com.ruivo.solar.client;

import com.ruivo.solar.ArmorTier;
import com.ruivo.solar.Harness;
import com.ruivo.solar.SolarArmor;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.animal.armadillo.Armadillo;
import net.minecraft.world.entity.animal.camel.Camel;
import net.minecraft.world.entity.animal.horse.AbstractChestedHorse;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.item.Items;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Map;

import static java.util.Map.entry;
import static net.minecraft.world.entity.EntityType.*;

/** A layout-local, unticked mannequin. Never insert the preview into a level. */
public final class GuideModel {
    // The hitbox excludes heads, tails, wings and saddles. Frame their sweep in model units.
    private static final Map<EntityType<?>, Float> SPAN = Map.ofEntries(
            entry(COW, 2f), entry(SHEEP, 1.95f), entry(CHICKEN, 1.13f), entry(PIG, 1.85f),
            entry(WOLF, 1.7f), entry(HORSE, 2.95f), entry(LLAMA, 2.55f), entry(TRADER_LLAMA, 2.55f),
            entry(GOAT, 2.05f), entry(RABBIT, .79f), entry(TURTLE, 2.83f), entry(BEE, 1.21f),
            entry(MOOSHROOM, 2.36f), entry(CAMEL, 3.56f), entry(STRIDER, 2.28f), entry(FOX, 2.17f),
            entry(PARROT, 1.09f), entry(CAT, 2.04f), entry(AXOLOTL, 2.12f), entry(ALLAY, 1.14f),
            entry(SNOW_GOLEM, 2.46f), entry(SNIFFER, 4.84f), entry(PANDA, 2.85f),
            entry(ARMADILLO, 1.27f), entry(MULE, 2.52f), entry(DONKEY, 2.37f));
    private final EntityType<?> type;
    private Mob mob;
    private boolean variant, baby, manual;
    private float yaw = 126, pitch = -23;
    private long previousFrame;

    public GuideModel(EntityType<?> type) { this.type = type; }

    public String variantKey() {
        if (type == SHEEP) return "wool";
        if (type == HORSE || type == CAMEL || type == STRIDER || type == PIG) return "saddle";
        if (type == DONKEY || type == MULE || type == LLAMA || type == TRADER_LLAMA) return "chest";
        return type == ARMADILLO ? "curl" : "";
    }

    public boolean hasVariant() { return !variantKey().isEmpty(); }
    public boolean hasBaby() {
        if (mob != null) return mob instanceof AgeableMob && type != PARROT;
        return type != PARROT && type != ALLAY && type != SNOW_GOLEM;
    }
    public boolean baby() { return baby; }
    public boolean variant() { return variant; }

    public void toggleVariant() {
        if (!hasVariant()) return;
        variant = !variant;
        if (variant && type != ARMADILLO) baby = false;
        mob = null;
    }

    public void toggleBaby() {
        if (!hasBaby()) return;
        baby = !baby;
        if (baby && type != ARMADILLO) variant = false;
        mob = null;
    }

    private Mob create(ClientLevel level) {
        // The horse inventory only updates the saddled flag on the server.
        Entity entity;
        if (variant && type == HORSE) {
            entity = new Horse(HORSE, level) { @Override public boolean isSaddled() { return true; } };
        } else if (variant && type == CAMEL) {
            entity = new Camel(CAMEL, level) { @Override public boolean isSaddled() { return true; } };
        } else {
            entity = type.create(level);
        }
        if (!(entity instanceof Mob preview)) return null;
        if (baby) preview.setBaby(true);
        if (variant) {
            if (preview instanceof Sheep sheep) sheep.setSheared(true);
            else if (preview instanceof AbstractChestedHorse horse) horse.setChest(true);
            else if (preview instanceof Armadillo arm) {
                arm.switchToState(Armadillo.ArmadilloState.SCARED);
                arm.rollUpAnimationState.start(0);
            } else if (preview instanceof Saddleable mount && !mount.isSaddled()) {
                mount.equipSaddle(Items.SADDLE.getDefaultInstance(), null);
            }
        }
        preview.tickCount = 25;
        return preview;
    }

    public void reset() {
        yaw = 126;
        pitch = -23;
        manual = false;
        previousFrame = 0;
    }

    public void rotate(double dx, double dy) {
        manual = true;
        yaw = Mth.wrapDegrees(yaw - (float)dx * 2);
        pitch = Mth.clamp(pitch - (float)dy, -78, 70);
    }

    private void camera() {
        long now = Util.getMillis();
        if (!manual && previousFrame != 0)
            yaw = Mth.wrapDegrees(yaw + Math.min(100L, now - previousFrame) * .015f);
        previousFrame = now;
    }

    public void draw(GuiGraphics g, int x, int y, int w, int h, ArmorTier tier, boolean full) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || w <= 0 || h <= 0) {
            mob = null;
            return;
        }
        if (mob == null || mob.level() != mc.level) mob = create(mc.level);
        if (mob == null) return;
        camera();
        int flags = (tier.ordinal() << 7) | (full ? Harness.POWER | Harness.SOLAR : Harness.OFF);
        if (SolarArmor.display(mob) != flags) mob.setData(SolarArmor.DISPLAY, flags);
        mob.yBodyRotO = mob.yBodyRot = mob.yHeadRotO = mob.yHeadRot = yaw;
        mob.setYRot(yaw);
        float span = SPAN.getOrDefault(type, Math.max(type.getHeight(), type.getWidth()) * 1.6f);
        float scale = Math.min(w, h) / Math.max(.25f, span) * (baby ? 1.26f : 1);
        float angle = (float)Math.toRadians(pitch);
        Quaternionf tilt = new Quaternionf().rotateX(angle);
        Vector3f offset = new Vector3f(0, mob.getBbHeight() * .5f * Mth.cos(angle), 0);
        // JEI's pose is recipe-local. In 1.21.1 the scissor stack uses absolute GUI coordinates.
        var matrix = g.pose().last().pose();
        Vector3f start = matrix.transformPosition(x, y, 0, new Vector3f());
        Vector3f end = matrix.transformPosition(x + w, y + h, 0, new Vector3f());
        var dispatcher = mc.getEntityRenderDispatcher();
        Quaternionf previous = dispatcher.cameraOrientation();
        g.flush();
        g.enableScissor(Mth.floor(start.x), Mth.floor(start.y), Mth.ceil(end.x), Mth.ceil(end.y));
        try {
            InventoryScreen.renderEntityInInventory(g, x + w * .5f, y + h * .5f, scale, offset,
                    new Quaternionf().rotateZ((float)Math.PI).mul(tilt), tilt, mob);
        } finally {
            g.disableScissor();
            dispatcher.overrideCameraOrientation(previous);
        }
    }
}
