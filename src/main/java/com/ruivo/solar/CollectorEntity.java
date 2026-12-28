package com.ruivo.solar;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import static com.ruivo.solar.SolarArmor.*;

public final class CollectorEntity extends BlockEntity {
    public static final int CAPACITY = 1_024_000, RATE = 2048, RADIUS = 16;
    private int stored, scanCursor, faceCursor, outputLeft, intakeLeft, collected, sent;
    private boolean scanPending;
    private long nextCount;
    private final int scanPhase;
    private static final EntityTypeTest<Entity,Mob> MOBS = EntityTypeTest.forClass(Mob.class);
    private final ArrayList<Mob> nearby = new ArrayList<>();
    private final Vec3 center;
    private final AABB bounds;
    private long budgetTick = Long.MIN_VALUE, nextScan = Long.MIN_VALUE, windowStart;
    private UUID identity = UUID.randomUUID(), owner;
    private final List<BlockCapabilityCache<IEnergyStorage,Direction>> faces = new ArrayList<>(6);
    int animals, lastIn, lastOut;
    private long lastScan = Long.MIN_VALUE;
    private boolean noLocalSurplus;

    // Report an actual scan with unused collection capacity, never infer a cause from zero throughput.
    boolean freshScan() { return level != null && lastScan > level.getGameTime() - 20; }
    boolean noSurplus() { return noLocalSurplus && freshScan() && collected == 0 && lastIn == 0; }

    public CollectorEntity(BlockPos pos, BlockState state) {
        super(COLLECTOR_ENTITY.get(), pos, state);
        center = pos.getCenter();
        bounds = new AABB(center, center).inflate(RADIUS);
        scanPhase = Math.floorMod(pos.getX() * 7 + pos.getZ() * 13 + pos.getY() * 3, 20);
    }
    UUID identity() { return identity; }
    void setOwner(UUID player) { owner = player; setChanged(); }
    int signal() { return stored == 0 ? 0 : 1 + (int)(14L * stored / CAPACITY); }
    boolean paused() { return level == null || level.isClientSide || isRemoved() || level.hasNeighborSignal(worldPosition); }

    private void change(int delta) {
        if (delta == 0) return;
        int old = signal();
        stored += delta;
        if (delta > 0) collected += delta;
        else sent -= delta;
        if (old != signal()) setChanged();
        else if (level != null) level.blockEntityChanged(worldPosition);
    }

    // All six faces, item charging and linked armor share one per-tick output budget.
    private void budgets() {
        long now = level.getGameTime();
        if (now != budgetTick) {
            budgetTick = now;
            outputLeft = RATE;
        }
        if (now >= nextScan) {
            // First scan is immediate. Extend the first window to align subsequent
            // scans without issuing a second intake budget within 20 ticks.
            nextScan = now + 20 + (nextScan == Long.MIN_VALUE ? Math.floorMod(scanPhase - now, 20) : 0);
            long elapsed = Math.max(1L, now - windowStart);
            lastIn = (int)(collected / elapsed);
            lastOut = (int)(sent / elapsed);
            windowStart = now;
            collected = sent = 0;
            intakeLeft = RATE * 20;
            scanPending = true;
        }
    }
    final IEnergyStorage port = new IEnergyStorage() {
        @Override public int receiveEnergy(int amount, boolean simulate) { return 0; }
        @Override public int extractEnergy(int amount, boolean simulate) {
            if (amount <= 0 || stored == 0 || paused()) return 0;
            budgets();
            int taken = Math.min(Math.min(stored, amount), outputLeft);
            if (!simulate) {
                outputLeft -= taken;
                change(-taken);
            }
            return taken;
        }
        @Override public int getEnergyStored() { return stored; }
        @Override public int getMaxEnergyStored() { return CAPACITY; }
        @Override public boolean canExtract() { return true; }
        @Override public boolean canReceive() { return false; }
    };

    static void tick(Level level, BlockPos pos, BlockState state, CollectorEntity be) {
        be.budgets();
        boolean on = !be.paused();
        if (state.getValue(CollectorBlock.LIT) != on)
            level.setBlock(pos, state.setValue(CollectorBlock.LIT, on), Block.UPDATE_CLIENTS);
        if (!on) return;
        if (be.scanPending) {
            be.scanPending = false;
            long now = level.getGameTime();
            if (be.stored < CAPACITY || now >= be.nextCount) {
                be.scan((ServerLevel)level);
                be.nextCount = now + 100;
            }
        }
        if (be.stored > 0 && be.outputLeft > 0) be.push((ServerLevel)level);
    }

    private boolean inRange(Mob mob) {
        return mob.isAlive() && mob.distanceToSqr(center) <= RADIUS * RADIUS;
    }

    RangePreview preview() {
        List<Integer> ids = new ArrayList<>();
        if (!paused() && stored < CAPACITY) {
            for (Mob mob : level.getEntitiesOfClass(Mob.class, bounds, this::inRange)) {
                Harness h = mob.getExistingDataOrNull(HARNESS);
                if (h != null && h.collectible()) ids.add(mob.getId());
            }
        }
        return new RangePreview(worldPosition, ids);
    }

    private void scan(ServerLevel world) {
        // Keep array capacity but no entity references between scans. Resolve each
        // attachment once, counting the rest even after the intake budget is spent.
        int available = Math.min(intakeLeft, CAPACITY - stored);
        int left = available;
        animals = 0;
        try {
            world.getEntities(MOBS, bounds, this::inRange, nearby);
            int count = nearby.size();
            if (scanCursor >= count) scanCursor = 0;
            int index = scanCursor;
            for (int i = 0; i < count; i++) {
                Harness h = nearby.get(index).getExistingDataOrNull(HARNESS);
                if (++index == count) index = 0;
                if (h == null || !h.equipped()) continue;
                animals++;
                if (left > 0) {
                    left -= h.surplus(left);
                    if (left == 0) scanCursor = index;
                }
            }
        } finally {
            nearby.clear();
            intakeLeft -= available - left;
            lastScan = world.getGameTime();
            noLocalSurplus = available > 0 && left == available;
            change(available - left);
        }
    }

    private void collect(Harness h) {
        int limit = Math.min(intakeLeft, CAPACITY - stored);
        int taken = h.surplus(limit);
        intakeLeft -= taken;
        change(taken);
    }

    private void push(ServerLevel world) {
        if (faces.isEmpty()) {
            for (Direction dir : Direction.values()) {
                faces.add(BlockCapabilityCache.create(Capabilities.EnergyStorage.BLOCK, world,
                        worldPosition.relative(dir), dir.getOpposite(), () -> !isRemoved(), () -> {}));
            }
        }
        for (int i = 0; i < 6 && outputLeft > 0 && stored > 0; i++) {
            IEnergyStorage receiver = faces.get((faceCursor + i) % 6).getCapability();
            if (receiver == null || !receiver.canReceive() || paused()) continue;
            // Reserve before the neighbor callback so a pull during receive cannot double-spend.
            int offer = Math.min(outputLeft, stored);
            outputLeft -= offer;
            stored -= offer;
            int accepted = 0;
            try {
                accepted = Math.clamp(receiver.receiveEnergy(offer, false), 0, offer);
            } finally {
                stored += offer;
                outputLeft += offer - accepted;
                change(-accepted);
            }
        }
        faceCursor = (faceCursor + 1) % 6;
    }

    void bind(Player player, ItemStack stack) {
        var link = new CollectorLink(GlobalPos.of(level.dimension(), worldPosition), identity);
        if (link.equals(stack.get(LINK))) {
            stack.remove(LINK);
            player.displayClientMessage(msg("unlinked"), true);
        } else if (owner != null && !owner.equals(player.getUUID())) {
            player.displayClientMessage(msg("link_denied"), true);
        } else {
            if (owner == null) setOwner(player.getUUID());
            stack.set(LINK, link);
            player.displayClientMessage(msg("target", level.dimension().location().toString(), worldPosition.toShortString()), true);
        }
    }

    void charge(Player player, ItemStack stack) {
        if (paused()) {
            player.displayClientMessage(msg("paused"), true);
            return;
        }
        int energy = ArmorItem.energy(stack);
        int capacity = ArmorTier.of(stack).capacity;
        int amount = port.extractEnergy(capacity - energy, false);
        if (amount > 0) {
            stack.set(ENERGY, energy + amount);
            player.displayClientMessage(msg("charged", ArmorItem.format(amount)), true);
        } else {
            player.displayClientMessage(msg(energy >= capacity ? "full" : stored == 0 ? "empty" : "busy"), true);
        }
    }

    void wireless(Harness h) {
        if (paused()) return;
        budgets();
        int half = h.tier().capacity / 2;
        if (h.energy < half) h.energy += port.extractEnergy(half - h.energy, false);
        else collect(h);
    }

    Component status() {
        if (paused()) return msg("paused_summary", ArmorItem.format(stored));
        return msg("summary", ArmorItem.format(stored), animals, lastIn, lastOut);
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.saveAdditional(tag, provider);
        tag.putInt("energy", stored);
        tag.putUUID("identity", identity);
        if (owner != null) tag.putUUID("owner", owner);
    }
    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.loadAdditional(tag, provider);
        stored = Math.clamp(tag.getInt("energy"), 0, CAPACITY);
        if (tag.hasUUID("identity")) identity = tag.getUUID("identity");
        owner = tag.hasUUID("owner") ? tag.getUUID("owner") : null;
    }
    @Override protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        components.set(ENERGY.get(), stored);
    }
    @Override protected void applyImplicitComponents(DataComponentInput components) {
        super.applyImplicitComponents(components);
        stored = Math.clamp(components.getOrDefault(ENERGY.get(), 0), 0, CAPACITY);
    }
}
