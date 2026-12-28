package com.ruivo.solar;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.Sheep;
import snownee.jade.api.*;
import snownee.jade.api.config.IPluginConfig;
import static com.ruivo.solar.SolarArmor.*;

@WailaPlugin
public final class JadeIntegration implements IWailaPlugin {
    @Override public void register(IWailaCommonRegistration common) {
        common.registerEntityDataProvider(Provider.INSTANCE, Mob.class);
        common.registerBlockDataProvider(CollectorProvider.INSTANCE, CollectorEntity.class);
    }
    @Override public void registerClient(IWailaClientRegistration client) {
        client.registerEntityComponent(Provider.INSTANCE, Mob.class);
        client.registerBlockComponent(CollectorProvider.INSTANCE, CollectorBlock.class);
    }

    private enum CollectorProvider implements IBlockComponentProvider, IServerDataProvider<BlockAccessor> {
        INSTANCE;
        @Override public ResourceLocation getUid() { return id("collector"); }
        @Override public void appendServerData(CompoundTag data, BlockAccessor access) {
            if (!(access.getBlockEntity() instanceof CollectorEntity be)) return;
            CompoundTag t = new CompoundTag();
            data.put(ID, t);
            t.putInt("energy", be.port.getEnergyStored());
            t.putInt("animals", be.animals);
            t.putInt("in", be.lastIn);
            t.putInt("out", be.lastOut);
            t.putBoolean("paused", be.paused());
        }
        @Override public void appendTooltip(ITooltip tip, BlockAccessor access, IPluginConfig config) {
            if (!access.getServerData().contains(ID)) return;
            var t = access.getServerData().getCompound(ID);
            boolean paused = t.getBoolean("paused");
            tip.add(paused ? msg("paused") : msg("collector_state", msg("running"), t.getInt("animals")));
            tip.add(msg("charge", ArmorItem.format(t.getInt("energy")), ArmorItem.format(CollectorEntity.CAPACITY))
                    .copy().withStyle(ChatFormatting.AQUA));
            tip.add(msg("transfer", paused ? 0 : t.getInt("in"), paused ? 0 : t.getInt("out")));
        }
    }

    private enum Provider implements IEntityComponentProvider, IServerDataProvider<EntityAccessor> {
        INSTANCE;
        @Override public ResourceLocation getUid() { return id("harness"); }
        private static int percent(int n, int total) { return (int)Math.min(100, n * 100L / total); }

        @Override public void appendServerData(CompoundTag data, EntityAccessor access) {
            if (!(access.getEntity() instanceof Mob mob) || !mob.hasData(HARNESS)) return;
            Harness h = mob.getData(HARNESS);
            if (!h.equipped()) return;
            h.settle();
            CompoundTag tag = new CompoundTag();
            data.put(ID, tag);
            tag.putInt("fe", h.energy);
            tag.putInt("tier", h.tier().ordinal());
            tag.putBoolean("care", h.critical());
            tag.putBoolean("linked", h.linked());
            tag.putBoolean("connected", h.connected());
            tag.putBoolean("powered", h.powered());
            tag.putInt("gen", h.generation);
            tag.putInt("cost", h.powered() ? h.cost : 0);
            tag.putInt("state", Math.max(1, display(mob) & 7));
            var p = Profiles.get(mob);
            if (p == null || mob.isBaby()) return;
            if (p.has("interaction_product")) {
                var e = p.effect("interaction_product");
                tag.putString("productName", e.item().orElseThrow().getDescriptionId());
                tag.putInt("milk", h.product);
                tag.putInt("cap", e.capacity());
                tag.putInt("progress", h.product >= e.capacity() ? 100 : percent(h.productTime, e.interval()));
            }
            if (mob instanceof Sheep s) {
                if (p.has("wool_regrowth") && s.isSheared()) tag.putInt("regrow", percent(h.regrowth, p.effect("wool_regrowth").interval()));
                if (p.has("extra_wool")) tag.putInt("bonus", percent(h.wool, p.effect("extra_wool").required()));
            }
            if (p.has("fattening")) {
                var e = p.effect("fattening");
                tag.putInt("fat", e.level(h.fat));
                tag.putInt("extra", e.level(h.fat) * e.bonus());
            }
            if (mob instanceof Chicken c && !c.isChickenJockey() && p.has("egg_laying"))
                tag.putInt("eggs", (int)Math.ceil(c.eggTime / (h.powered() ? p.timerRate * h.tier().productionQuarters / 200.0 : 20d)));
        }

        @Override public void appendTooltip(ITooltip tip, EntityAccessor access, IPluginConfig config) {
            if (!access.getServerData().contains(ID)) return;
            var t = access.getServerData().getCompound(ID);
            ArmorTier tier = ArmorTier.values()[Math.clamp(t.getInt("tier"), 0, 3)];
            tip.add(tier.item().getDescription().copy().withStyle(ChatFormatting.GOLD)
                    .append(" · ").append(msg(t.getBoolean("care") ? "care" : "state." + t.getInt("state"))));
            tip.add(msg("charge", ArmorItem.format(t.getInt("fe")), ArmorItem.format(tier.capacity)).copy().withStyle(ChatFormatting.AQUA));
            if (tier.smart() && t.getBoolean("powered")) tip.add(msg(t.getBoolean("care") ? "care_active" : "care_normal"));
            if (tier == ArmorTier.QUANTUM) tip.add(msg(!t.getBoolean("linked") ? "unlinked" : t.getBoolean("connected") ? "linked" : "offline"));
            tip.add(msg("flow", t.getInt("gen"), t.getInt("cost")));
            if (t.contains("milk")) tip.add(msg("milk", net.minecraft.network.chat.Component.translatable(t.getString("productName")), t.getInt("milk"), t.getInt("cap"), t.getInt("progress")));
            if (t.contains("fat")) tip.add(msg("fat", t.getInt("fat"), t.getInt("extra")));
            for (String key : new String[]{"regrow", "bonus", "eggs"}) if (t.contains(key)) tip.add(msg(key, t.getInt(key)));
        }
    }
}
