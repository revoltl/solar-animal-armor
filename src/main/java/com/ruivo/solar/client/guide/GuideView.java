package com.ruivo.solar.client.guide;

import com.mojang.blaze3d.platform.InputConstants;
import com.ruivo.solar.*;
import com.ruivo.solar.client.GuideModel;
import com.ruivo.solar.client.guide.SolarJei.Page;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.inputs.*;
import mezz.jei.api.gui.widgets.IRecipeWidget;
import mezz.jei.api.gui.widgets.IScrollBoxWidget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.gui.navigation.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import java.util.List;
import static com.ruivo.solar.SolarArmor.*;
import static com.ruivo.solar.client.guide.GuideCategory.*;
import static com.ruivo.solar.client.guide.GuideText.tr;

/** Everything interactive belongs to this layout, not the shared recipe or the server. */
final class GuideView implements IRecipeWidget, IJeiInputHandler {
    private static final ScreenRectangle AREA = new ScreenRectangle(0, 0, WIDTH, HEIGHT);
    private static final int TEAL = 0xff145862;
    private final Page page;
    private final GuideModel model;
    private final Font font = Minecraft.getInstance().font;
    private final IScrollBoxWidget body;
    private final ItemStack[] gear = new ItemStack[4];
    private final Component heading;
    private final Component effect;
    private final boolean full;
    private ArmorTier tier;

    GuideView(Page page, ItemStack focus, IScrollBoxWidget body) {
        this.page = page;
        this.body = body;
        EntityType<?> type = page.spec() == null ? EntityType.COW : BuiltInRegistries.ENTITY_TYPE.get(page.spec().entity());
        model = new GuideModel(type);
        heading = page.spec() == null ? tr(page.section()) : type.getDescription();
        String name = page.spec() != null && page.spec().entity().getNamespace().equals("minecraft") ?
                "title." + page.spec().entity().getPath() : "";
        effect = !name.isEmpty() && I18n.exists(ID + ".guide." + name) ? tr(name) : Component.empty();
        tier = focus.isEmpty() ? (page.section().equals("wireless") ? ArmorTier.QUANTUM : ArmorTier.SOLAR) : ArmorTier.of(focus);
        full = focus.isEmpty() || ArmorItem.energy(focus) == tier.capacity;
        for (ArmorTier t : ArmorTier.values()) gear[t.ordinal()] = ArmorItem.variant(t, false);
        updateText();
    }

    private void updateText() {
        body.setContents(List.copyOf(GuideText.body(page, tier)));
    }
    @Override public ScreenRectangle getArea() { return AREA; }
    @Override public ScreenPosition getPosition() { return AREA.position(); }
    private enum Action { T1, T2, T3, T4, BABY, VARIANT, MODEL }
    private Action hit(double x, double y) {
        if (x < 0 || y < 0 || x >= WIDTH || y >= HEIGHT) return null;
        if (x < 3 || x >= 90) return null;
        if (y < 78) return Action.MODEL;
        if (y >= 83 && y < 104) {
            int n = (int)(x - 3) / 22;
            return x < 3 + 22 * n + 21 ? Action.values()[n] : null;
        }
        if (y >= 108 && y < 123) {
            if (x >= 3 && x < 45 && model.hasBaby()) return Action.BABY;
            if (x >= 47 && x < 90 && model.hasVariant()) return Action.VARIANT;
        }
        return null;
    }

    @Override public boolean handleInput(double x, double y, IJeiUserInput input) {
        if (input.getKey().getType() != InputConstants.Type.MOUSE) return false;
        Action a = hit(x, y);
        int key = input.getKey().getValue();
        if (a == null || key != 0 && (key != 1 || a != Action.MODEL)) return false;
        if (input.isSimulate()) return true;
        switch (a) {
            case T1, T2, T3, T4 -> { tier = ArmorTier.values()[a.ordinal()]; updateText(); }
            case BABY -> model.toggleBaby();
            case VARIANT -> model.toggleVariant();
            case MODEL -> { if (key == 1) model.reset(); }
        }
        return true;
    }
    @Override public boolean handleMouseDragged(double x, double y, InputConstants.Key key, double dx, double dy) {
        if (key.getType() != InputConstants.Type.MOUSE || key.getValue() != 0 || hit(x,y) != Action.MODEL) return false;
        model.rotate(dx, dy);
        return true;
    }
    @Override public void getTooltip(ITooltipBuilder tip, double x, double y) {
        Action a = hit(x, y);
        if (a == null) return;
        switch (a) {
            case T1, T2, T3, T4 -> tip.addAll(Screen.getTooltipFromItem(Minecraft.getInstance(), gear[a.ordinal()]));
            case MODEL -> tip.add(tr("rotate"));
            default -> {}
        }
    }

    private void button(GuiGraphics g, int x, int y, int w, int h, Component label, boolean active, boolean hover) {
        g.fill(x, y, x+w, y+h, hover ? 0xfff6faf7 : 0xff50545b);
        g.fill(x+1, y+1, x+w-1, y+h-1, active ? 0xff24626a : hover ? 0xff596680 : 0xff71757d);
        g.fill(x+1, y+1, x+w-1, y+2, active ? 0xff6bdfd1 : 0xffaab0b7);
        if (label != null) g.drawCenteredString(font, label, x+w/2, y+(h-8)/2, 0xffffffff);
    }

    @Override public void drawWidget(GuiGraphics g, double mx, double my) {
        Action hover = hit(mx, my);
        int h = 80;
        g.fill(2, 1, 91, h, 0xff53555b);
        g.fillGradient(3, 2, 90, h-1, 0xff26364b, 0xff405878);
        g.fill(3, h-2, 90, h-1, 0xff79bcbd);
        model.draw(g, 4, 3, 85, 75, tier, full);
        for (int n=0;n<4;n++) {
            int x=3+22*n;
            button(g,x,83,21,21,null,n==tier.ordinal(),hover!=null && hover.ordinal()==n);
            g.renderItem(gear[n], x+2,85);
        }
        if (model.hasBaby()) button(g,3,108,42,15,tr("baby"),model.baby(),hover==Action.BABY);
        if (model.hasVariant()) button(g,47,108,43,15,tr(model.variantKey()),model.variant(),hover==Action.VARIANT);
        var shownHeading = font.substrByWidth(heading, WIDTH - 101).getString();
        g.drawString(font, shownHeading, 98, 5, TEAL, false);
        int start = 105 + font.width(shownHeading);
        if (start + font.width(effect) < WIDTH - 18) g.drawString(font, effect, start, 5, 0xff50545b, false);
        g.fill(98, 17, WIDTH-3, 18, 0xff81868d);
    }
}
