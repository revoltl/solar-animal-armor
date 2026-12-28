package com.ruivo.solar;

import com.mojang.serialization.Codec;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.energy.ComponentEnergyStorage;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.*;

import java.util.function.Supplier;

@Mod(SolarArmor.ID)
public final class SolarArmor {
    public static final String ID = "solar_animal_armor";
    public static final int CAPACITY = 48000;
    static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ID);
    static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ID);
    static final DeferredRegister.DataComponents COMPONENTS = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, ID);
    static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, ID);

    public static final Supplier<DataComponentType<Integer>> ENERGY = COMPONENTS.registerComponentType("energy",
            b -> b.persistent(Codec.intRange(0, ArmorTier.QUANTUM.capacity)).networkSynchronized(ByteBufCodecs.VAR_INT));
    public static final Supplier<DataComponentType<CollectorLink>> LINK = COMPONENTS.registerComponentType("collector_link",
            b -> b.persistent(CollectorLink.CODEC).networkSynchronized(CollectorLink.STREAM_CODEC));
    public static final Supplier<AttachmentType<Harness>> HARNESS = ATTACHMENTS.register("harness",
            () -> AttachmentType.serializable(Harness::new).build());
    // Only the compact lamp and working flags need to reach tracking clients.
    public static final Supplier<AttachmentType<Integer>> DISPLAY = ATTACHMENTS.register("display",
            () -> AttachmentType.builder(() -> 0).sync(ByteBufCodecs.VAR_INT).build());

    public static final DeferredItem<Item> PANEL = ITEMS.registerSimpleItem("flexible_solar_panel");
    public static final DeferredItem<Item> FABRIC = ITEMS.registerSimpleItem("thermal_fabric");
    public static final DeferredItem<ArmorItem> ARMOR = ITEMS.register(ID, () -> new ArmorItem(ArmorTier.SOLAR));
    public static final DeferredItem<ArmorItem> EFFICIENT = ITEMS.register("efficient_solar_animal_armor", () -> new ArmorItem(ArmorTier.EFFICIENT));
    public static final DeferredItem<ArmorItem> SMART = ITEMS.register("smart_solar_animal_armor", () -> new ArmorItem(ArmorTier.SMART));
    public static final DeferredItem<ArmorItem> QUANTUM = ITEMS.register("quantum_solar_animal_armor", () -> new ArmorItem(ArmorTier.QUANTUM));
    static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ID);
    static final DeferredRegister<BlockEntityType<?>> MACHINES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, ID);
    static final String COLLECTOR_ID = "pasture_energy_collector";
    public static final DeferredBlock<CollectorBlock> COLLECTOR = BLOCKS.register(COLLECTOR_ID, () ->
            new CollectorBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLUE).strength(4, 6)
                    .sound(SoundType.COPPER).requiresCorrectToolForDrops().pushReaction(PushReaction.BLOCK)
                    .lightLevel(state -> state.getValue(CollectorBlock.LIT) ? 6 : 0)));
    public static final DeferredItem<BlockItem> COLLECTOR_ITEM = ITEMS.register(COLLECTOR_ID,
            () -> new BlockItem(COLLECTOR.get(), new Item.Properties().stacksTo(1)));
    public static final Supplier<BlockEntityType<CollectorEntity>> COLLECTOR_ENTITY = MACHINES.register(COLLECTOR_ID,
            () -> BlockEntityType.Builder.of(CollectorEntity::new, COLLECTOR.get()).build(null));
    public static final DeferredItem<WarmMilk> MILK = milk("warm_milk");
    public static final DeferredItem<WarmMilk> GOAT_MILK = milk("warm_goat_milk");
    public static final Supplier<CreativeModeTab> TAB = TABS.register(ID, () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.solar_animal_armor"))
            .icon(() -> ARMOR.get().getDefaultInstance())
            .displayItems((parameters, output) -> {
                output.accept(PANEL);
                output.accept(FABRIC);
                addArmor(output);
                addCollectors(output);
                output.accept(MILK);
                output.accept(GOAT_MILK);
            }).build());

    private static DeferredItem<WarmMilk> milk(String name) {
        return ITEMS.registerItem(name, WarmMilk::new,
            new Item.Properties().stacksTo(16).food(new FoodProperties.Builder().nutrition(4)
                    .saturationModifier(0.3f).alwaysEdible().build()));
    }

    public SolarArmor(IEventBus bus, ModContainer container) {
        container.registerConfig(ModConfig.Type.COMMON, CommonConfig.SPEC);
        COMPONENTS.register(bus);
        ATTACHMENTS.register(bus);
        BLOCKS.register(bus);
        ITEMS.register(bus);
        MACHINES.register(bus);
        TABS.register(bus);
        bus.addListener(SolarArmor::capabilities);
        bus.addListener(SolarArmor::tabs);
        bus.addListener(ProfileList::register);
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> e.addListener(new Profiles()));
        NeoForge.EVENT_BUS.addListener(ProfileList::send);
        NeoForge.EVENT_BUS.register(AnimalEvents.class);
    }

    static void capabilities(RegisterCapabilitiesEvent event) {
        event.registerItem(Capabilities.EnergyStorage.ITEM, (stack, ctx) ->
                new ComponentEnergyStorage(stack, ENERGY.get(), ArmorTier.of(stack).capacity),
                ARMOR.get(), EFFICIENT.get(), SMART.get(), QUANTUM.get());
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, COLLECTOR_ENTITY.get(), (machine, side) -> machine.port);
    }

    private static void addArmor(CreativeModeTab.Output output) {
        for (ArmorTier tier : ArmorTier.values()) {
            output.accept(ArmorItem.variant(tier, false));
            output.accept(ArmorItem.variant(tier, true));
        }
    }

    public static ItemStack chargedCollector() {
        ItemStack stack = COLLECTOR_ITEM.toStack();
        stack.set(ENERGY, CollectorEntity.CAPACITY);
        return stack;
    }

    private static void addCollectors(CreativeModeTab.Output output) {
        output.accept(COLLECTOR_ITEM);
        output.accept(chargedCollector());
    }

    static void tabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.INGREDIENTS) {
            event.accept(PANEL); event.accept(FABRIC);
        }
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) addArmor(event);
        if (event.getTabKey() == CreativeModeTabs.REDSTONE_BLOCKS) addCollectors(event);
        if (event.getTabKey() == CreativeModeTabs.FOOD_AND_DRINKS) { event.accept(MILK); event.accept(GOAT_MILK); }
    }

    public static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(ID, path); }
    public static Component msg(String key, Object... args) { return Component.translatable(ID + "." + key, args); }
    public static int display(LivingEntity mob) {
        Integer flags = mob.getExistingDataOrNull(DISPLAY);
        return flags != null ? flags : 0;
    }
    public static boolean active(LivingEntity mob, int feature) { return (display(mob) & feature) != 0; }
}
