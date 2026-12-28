package com.ruivo.solar.client;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import com.ruivo.solar.*;
import net.minecraft.client.model.*;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.animal.horse.AbstractChestedHorse;
import net.minecraft.world.entity.animal.horse.AbstractHorse;

import java.util.EnumSet;

final class SolarLayer<T extends LivingEntity, M extends EntityModel<T>> extends RenderLayer<T,M> {
    private static final ResourceLocation[] TEXTURES = java.util.stream.Stream.of("harness","efficient","smart","quantum")
            .map(name -> SolarArmor.id("textures/entity/" + name + ".png")).toArray(ResourceLocation[]::new);
    private static final int[] LED = {0, 0, 0xff259cff, 0xff1dea42, 0xffff5907, 0xffff080c, 0xffffb500};
    private SolarLayer(RenderLayerParent<T,M> parent) { super(parent); }
    static <T extends LivingEntity,M extends EntityModel<T>> void attach(LivingEntityRenderer<T,M> renderer) {
        renderer.addLayer(new SolarLayer<>(renderer));
    }

    @Override public void render(PoseStack pose, MultiBufferSource buffers, int light, T mob, float swing, float step,
                                 float partial, float age, float yaw, float pitch) {
        int display = SolarArmor.display(mob);
        int lamp = display & 7;
        if (lamp == 0 || lamp >= LED.length || mob.isInvisible()) return;
        pose.pushPose();
        Fit fit = position(pose, mob, getParentModel());
        ResourceLocation texture = TEXTURES[(display >> 7) & 3];
        VertexConsumer out = buffers.getBuffer(RenderType.entityCutoutNoCull(texture));
        fit.wrap.compile(pose.last(), out, light, OverlayTexture.NO_OVERLAY, -1);
        boolean dim = lamp == Harness.OFF || (lamp >= Harness.LOW && mob.tickCount % 20 >= 12);
        if (!dim) {
            // Same additive pass as vanilla glowing eyes. Only the window lights up.
            fit.lamp.compile(pose.last(), buffers.getBuffer(RenderType.eyes(texture)), LightTexture.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY, LED[lamp]);
        }
        pose.popPose();
    }

    private static void scaleYoung(PoseStack pose, float scale, float offset) {
        pose.scale(scale, scale, scale);
        pose.translate(0, offset / 16, 0);
    }

    // Anchor to each animated torso. Coordinates below are local model pixels.
    private static Fit position(PoseStack pose, LivingEntity mob, EntityModel<?> m) {
        if (m.young) {
            if (m instanceof AgeableListModel<?> a) scaleYoung(pose, 1 / a.babyBodyScale, a.bodyYOffset);
            else if (m instanceof RabbitModel<?>) scaleYoung(pose, .4f, 36);
            else if (m instanceof LlamaModel<?>) {
                pose.scale(.625f, .45454544f, .45454544f);
                pose.translate(0, 2.0625f, 0);
            } else if (m instanceof CamelModel<?>) scaleYoung(pose, .45f, 29.35f);
            else if (m instanceof ArmadilloModel) scaleYoung(pose, .6f, 16.02f);
            else if (m instanceof SnifferModel<?>) scaleYoung(pose, .5f, 24);
        } else if (m instanceof RabbitModel<?>) scaleYoung(pose, .6f, 16);

        ModelPart body = switch (m) {
            case QuadrupedModel<?> a -> a.body;
            case WolfModel<?> a -> a.body;
            case ChickenModel<?> a -> a.body;
            case HorseModel<?> a -> a.body;
            case LlamaModel<?> a -> a.body;
            case RabbitModel<?> a -> a.body;
            case OcelotModel<?> a -> a.body;
            case FoxModel<?> a -> a.body;
            case AxolotlModel<?> a -> a.body;
            case BeeModel<?> a -> a.bone;
            case HierarchicalModel<?> a -> {
                ModelPart root = a.root();
                root.translateAndRotate(pose);
                if (a instanceof SnifferModel<?>) {
                    root = root.getChild("bone");
                    root.translateAndRotate(pose);
                }
                if (a instanceof ArmadilloModel && root.getChild("cube").visible) yield root.getChild("cube");
                String part = a instanceof SnowGolemModel<?> ? "upper_body" : "body";
                yield root.hasChild(part) ? root.getChild(part) : null;
            }
            default -> null;
        };
        if (body != null) body.translateAndRotate(pose);
        if (m instanceof GoatModel<?>) pose.translate(.5f / 16, 0, 0);
        if (mob instanceof net.minecraft.world.entity.animal.Turtle turtle && turtle.hasEgg()) pose.translate(0, -.08f, 0);
        if ((m instanceof QuadrupedModel<?> && !(m instanceof GoatModel<?>)) || m instanceof LlamaModel<?>
                || m instanceof WolfModel<?> || m instanceof ChickenModel<?> || m instanceof OcelotModel<?> || m instanceof FoxModel<?>)
            pose.mulPose(Axis.XP.rotationDegrees(-90));
        if (m instanceof AllayModel || m instanceof ParrotModel || m instanceof SnowGolemModel<?>)
            pose.mulPose(Axis.XP.rotationDegrees(-90));

        boolean packed = mob instanceof AbstractChestedHorse carrier && carrier.hasChest();
        return switch (m) {
            case CowModel<?> a -> Fit.COW;
            case SheepModel<?> a -> mob instanceof Sheep s && s.isSheared() ? Fit.SHEARED : Fit.FLEECE;
            case PigModel<?> a -> mob instanceof Pig pig && pig.isSaddled() ? Fit.PIG_SADDLE : Fit.PIG;
            case ChickenModel<?> a -> Fit.CHICKEN;
            case WolfModel<?> a -> Fit.WOLF;
            case HorseModel<?> a -> packed ? Fit.PACK :
                    mob instanceof AbstractHorse horse && horse.isSaddled() ? Fit.SADDLE : Fit.HORSE;
            case GoatModel<?> a -> Fit.GOAT;
            case LlamaModel<?> a -> packed ? Fit.LLAMA_PACK : Fit.LLAMA;
            case CamelModel<?> a -> Fit.CAMEL;
            case StriderModel<?> a -> Fit.STRIDER;
            case RabbitModel<?> a -> Fit.RABBIT;
            case OcelotModel<?> a -> Fit.CAT;
            case FoxModel<?> a -> Fit.FOX;
            case PandaModel<?> a -> Fit.PANDA;
            case TurtleModel<?> a -> Fit.TURTLE;
            case BeeModel<?> a -> Fit.BEE;
            case ArmadilloModel a -> a.root().getChild("cube").visible ? Fit.SHELL : Fit.ARMADILLO;
            case AxolotlModel<?> a -> Fit.AXOLOTL;
            case SnifferModel<?> a -> Fit.SNIFFER;
            case AllayModel a -> Fit.ALLAY;
            case ParrotModel a -> Fit.PARROT;
            case SnowGolemModel<?> a -> Fit.SNOW;
            default -> {
                pose.translate(0, (body == null ? 24 - Math.round(mob.getBbHeight()*14) : -4) / 16f, 0);
                yield Fit.GENERIC;
            }
        };
    }

    // UV source of truth for art/atlas.py. Each fit has a continuous cutout wrap
    // and a matching right-face light mask. No raised trim, straps or LED boxes.
    private enum Fit {
        // Width, depth, height in texels, top Y, center Z, atlas U, V.
        COW(13, 13, 12, -4.75f, -1f, 58, 39),
        FLEECE(13, 13, 12, -2.5f, -2f, 124, 39),
        SHEARED(9, 11, 8, -0.75f, -2f, 193, 67),
        PIG(11, 11, 10, -2.75f, -1f, 0, 67),
        PIG_SADDLE(12, 5, 10, -3.1f, 3.25f, 0, 107),
        CHICKEN(7, 7, 2, -5f, 0.4f, 102, 123),
        WOLF(7, 7, 8, -4.7f, 2f, 40, 107),
        HORSE(12, 7, 12, -9.75f, 1.3f, 210, 0),
        SADDLE(12, 4, 12, -9.75f, 2.8f, 139, 89),
        PACK(11, 4, 2, -9.8f, 2.8f, 133, 123),
        GOAT(12, 11, 16, -19.75f, -2.4f, 0, 39),
        LLAMA(14, 11, 12, -4.75f, -1f, 190, 39),
        LLAMA_PACK(12, 11, 2, -4.9f, -1f, 172, 107),
        CAMEL(16, 6, 14, -13.75f, 0.25f, 142, 67),
        STRIDER(17, 6, 8, -8.1f, 4.85f, 76, 107),
        RABBIT(7, 6, 6, -3.75f, -4.5f, 0, 123),
        CAT(5, 9, 7, 0.25f, 12f, 176, 89),
        FOX(7, 8, 8, -4.25f, 9.5f, 214, 89),
        PANDA(20, 17, 15, -8.25f, 1f, 118, 0),
        TURTLE(20, 15, 6, 2.25f, 13f, 56, 67),
        BEE(8, 5, 2, -6f, 2.35f, 70, 123),
        ARMADILLO(10, 8, 9, -9f, -4.25f, 0, 89),
        SHELL(11, 8, 9, -11.75f, -1f, 45, 89),
        AXOLOTL(9, 6, 5, -3.75f, -4f, 33, 123),
        SNIFFER(27, 21, 17, -16.25f, 3f, 0, 0),
        ALLAY(5, 4, 2, -2.95f, 2.25f, 168, 123),
        PARROT(4, 5, 2, -3.4f, 3f, 230, 107),
        SNOW(11, 8, 9, -6.7f, -5f, 92, 89),
        GENERIC(9, 8, 6, -1.75f, 0f, 129, 107);

        final ModelPart.Cube wrap;
        final ModelPart.Cube lamp;

        Fit(int w, int d, int h, float top, float center, int u, int v) {
            float x = -w * .5f, z = center - d * .5f;
            wrap = new ModelPart.Cube(u, v, x, top, z, w, h, d, 0, 0, 0, false,
                    256, 256, EnumSet.allOf(Direction.class));
            // Overlay uses the same coordinates as the grey, unlit window.
            lamp = new ModelPart.Cube(u + 2 * (w + d), v, x, top, z, w, h, d, 0, 0, 0, false,
                    256, 256, EnumSet.of(Direction.WEST));
        }
    }
}
