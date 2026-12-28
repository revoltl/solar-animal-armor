package com.ruivo.solar.client.guide;

import com.ruivo.solar.*;
import com.ruivo.solar.Profiles.Spec;
import mezz.jei.api.*;
import mezz.jei.api.ingredients.subtypes.*;
import mezz.jei.api.recipe.*;
import mezz.jei.api.registration.*;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import java.util.*;
import java.util.function.Consumer;
import java.util.function.Predicate;
import static com.ruivo.solar.SolarArmor.*;

@JeiPlugin
public final class SolarJei implements IModPlugin {
    public static final RecipeType<Page> GUIDE = RecipeType.create(ID, "animals", Page.class);
    private static final List<String> FIRST = List.of("cow", "sheep", "chicken", "pig", "mooshroom", "goat",
            "rabbit", "armadillo", "turtle", "bee", "horse", "donkey", "mule", "llama", "trader_llama",
            "camel", "strider", "wolf", "cat", "fox", "parrot", "panda", "axolotl", "sniffer", "allay", "snow_golem");
    private final Map<Spec, Page> known = new HashMap<>();
    private Map<ResourceLocation,Spec> snapshot = Map.of();
    private IRecipeManager manager;
    private final Consumer<ClientTickEvent.Post> updates = event -> refresh();

    @Override public ResourceLocation getPluginUid() { return id("field_guide"); }

    // Browse and cheat the two endpoint stacks separately. Both find the same
    // survival recipes, including when looking up a partially discharged stack.
    @Override public void registerItemSubtypes(ISubtypeRegistration registration) {
        for (ArmorTier tier : ArmorTier.values()) {
            registration.registerSubtypeInterpreter(tier.item(),
                    fullSubtype(stack -> ArmorItem.energy(stack) == tier.capacity));
        }
        registration.registerSubtypeInterpreter(COLLECTOR_ITEM.get(),
                fullSubtype(stack -> stack.getOrDefault(ENERGY, 0) == CollectorEntity.CAPACITY));
    }

    private static ISubtypeInterpreter<ItemStack> fullSubtype(Predicate<ItemStack> full) {
        return new ISubtypeInterpreter<>() {
            @Override public Object getSubtypeData(ItemStack stack, UidContext context) {
                return context == UidContext.Ingredient && full.test(stack) ? "full" : null;
            }
            // JEI 19 still requires the legacy method for bookmark migration.
            @SuppressWarnings("deprecation")
            @Override public String getLegacyStringSubtypeInfo(ItemStack stack, UidContext context) {
                return Objects.toString(getSubtypeData(stack, context), "");
            }
        };
    }

    @Override public void registerCategories(IRecipeCategoryRegistration registration) {
        var gui = registration.getJeiHelpers().getGuiHelper();
        registration.addRecipeCategories(new GuideCategory(GUIDE, ARMOR.toStack(), gui));
    }

    private static int order(Spec s) {
        int index = FIRST.indexOf(s.entity().getPath());
        return index < 0 ? FIRST.size() : index;
    }

    private List<Spec> sorted() {
        return snapshot.values().stream().filter(s -> BuiltInRegistries.ENTITY_TYPE.containsKey(s.entity()))
                .sorted(Comparator.comparingInt(SolarJei::order).thenComparing(Spec::entity)).toList();
    }

    @Override public void registerRecipes(IRecipeRegistration r) {
        known.clear();
        snapshot = ProfileList.specs;
        var pages = new ArrayList<Page>();
        pages.add(new Page("basics", null));
        for (Spec spec : sorted()) pages.add(known.computeIfAbsent(spec, s -> new Page("animal", s)));
        r.addRecipes(GUIDE, pages);
    }

    @Override public void onRuntimeAvailable(IJeiRuntime runtime) {
        manager = runtime.getRecipeManager();
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, updates);
    }
    @Override public void onRuntimeUnavailable() {
        NeoForge.EVENT_BUS.unregister(updates);
        manager = null;
        known.clear();
        snapshot = Map.of();
    }

    // Handle both delayed multiplayer login and /reload, without duplicating recipes.
    private void refresh() {
        if (manager == null || snapshot == ProfileList.specs) return;
        Map<ResourceLocation,Spec> previous = snapshot;
        snapshot = ProfileList.specs;
        var removed = previous.values().stream().filter(s -> !s.equals(snapshot.get(s.entity())))
                .map(known::get).filter(Objects::nonNull).toList();
        if (!removed.isEmpty()) manager.hideRecipes(GUIDE, removed);
        List<Page> add = new ArrayList<>(), show = new ArrayList<>();
        for (Spec s : sorted()) {
            if (s.equals(previous.get(s.entity()))) continue;
            if (known.containsKey(s)) show.add(known.get(s));
            else add.add(known.computeIfAbsent(s, k -> new Page("animal", k)));
        }
        if (!add.isEmpty()) manager.addRecipes(GUIDE, add);
        if (!show.isEmpty()) manager.unhideRecipes(GUIDE, show);
    }

    public record Page(String section, Spec spec) {}
}
