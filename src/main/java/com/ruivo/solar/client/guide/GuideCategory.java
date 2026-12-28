package com.ruivo.solar.client.guide;

import com.ruivo.solar.*;
import com.ruivo.solar.client.guide.SolarJei.Page;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.gui.widgets.ScrollbarVisibility;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.crafting.Ingredient;
import java.util.*;
import static com.ruivo.solar.SolarArmor.*;

final class GuideCategory implements IRecipeCategory<Page> {
    static final int WIDTH = 210, HEIGHT = 130;
    private final RecipeType<Page> type;
    private final IDrawable icon;
    private final ItemStack cover;

    GuideCategory(RecipeType<Page> type, ItemStack cover, IGuiHelper helper) {
        this.type = type;
        this.cover = cover;
        this.icon = helper.createDrawableItemStack(cover);
    }
    @Override public RecipeType<Page> getRecipeType() { return type; }
    @Override public Component getTitle() { return cover.getHoverName(); }
    @Override public IDrawable getIcon() { return icon; }
    @Override public int getWidth() { return WIDTH; }
    @Override public int getHeight() { return HEIGHT; }

    @Override public void setRecipe(IRecipeLayoutBuilder b, Page page, IFocusGroup focuses) {
        var gear = new ArrayList<ItemStack>();
        for (ArmorTier t : ArmorTier.values()) {
            gear.add(ArmorItem.variant(t, false));
            gear.add(ArmorItem.variant(t, true));
        }
        b.addInvisibleIngredients(RecipeIngredientRole.INPUT).addItemStacks(gear);
        if (page.spec() == null) return;
        var mob = BuiltInRegistries.ENTITY_TYPE.get(page.spec().entity());
        var egg = SpawnEggItem.byId(mob);
        Set<Item> inputs = new LinkedHashSet<>(), outputs = new LinkedHashSet<>();
        if (egg != null) inputs.add(egg);
        boolean wool = false;
        for (var effect : page.spec().effects()) {
            effect.container().ifPresent(inputs::add);
            effect.item().ifPresent(outputs::add);
            effect.cooked().ifPresent(outputs::add);
            switch (effect.type().getPath()) {
                case "extra_wool" -> { inputs.add(Items.SHEARS); wool = true; }
                case "egg_laying" -> outputs.add(Items.EGG);
                case "scute" -> outputs.add(Items.ARMADILLO_SCUTE);
                case "mushrooms" -> { outputs.add(Items.RED_MUSHROOM); outputs.add(Items.BROWN_MUSHROOM); }
            }
        }
        switch (page.spec().entity().getPath()) {
            case "turtle" -> outputs.add(Items.TURTLE_EGG);
            case "bee" -> { outputs.add(Items.HONEYCOMB); outputs.add(Items.HONEY_BOTTLE); }
            case "sniffer" -> { outputs.add(Items.TORCHFLOWER_SEEDS); outputs.add(Items.PITCHER_POD); }
            case "snow_golem" -> outputs.add(Items.SNOWBALL);
        }
        int x = 99, slotY = 110, shown = 0;
        for (Item item : inputs) {
            if (shown++ < 2) b.addInputSlot(x, slotY).setStandardSlotBackground().addItemLike(item);
            else b.addInvisibleIngredients(RecipeIngredientRole.INPUT).addItemLike(item);
            x += 20;
        }
        int right = WIDTH - 22;
        if (wool) b.addOutputSlot(right, slotY).setStandardSlotBackground().addIngredients(Ingredient.of(ItemTags.WOOL));
        x = wool ? right - 20 : right;
        shown = 0;
        for (Item item : outputs) {
            if (shown++ < 2) b.addOutputSlot(x, slotY).setStandardSlotBackground().addItemLike(item);
            else b.addInvisibleIngredients(RecipeIngredientRole.OUTPUT).addItemLike(item);
            x -= 20;
        }
    }

    @Override public void createRecipeExtras(IRecipeExtrasBuilder extras, Page page, IFocusGroup focuses) {
        var stack = focuses.getItemStackFocuses().map(f -> f.getTypedValue().getIngredient())
                .filter(s -> s.getItem() instanceof ArmorItem).findFirst().orElse(ItemStack.EMPTY);
        // Animal pages reserve the bottom row for ingredient slots.
        var body = extras.addScrollBoxWidget(WIDTH - 101, page.spec() == null ? 104 : 84, 98, 24)
                .setScrollbarVisibility(ScrollbarVisibility.AUTO_HIDE);
        var view = new GuideView(page, stack, body);
        extras.addWidget(view);
        extras.addInputHandler(view);
    }
}
