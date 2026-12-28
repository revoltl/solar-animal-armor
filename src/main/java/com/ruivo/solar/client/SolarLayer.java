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

import java.util.*;

final class SolarLayer<T extends LivingEntity, M extends EntityModel<T>> extends RenderLayer<T,M> {
    private static final ResourceLocation[] TEXTURES = java.util.stream.Stream.of("harness","efficient","smart","quantum")
            .map(name -> SolarArmor.id("textures/entity/" + name + ".png")).toArray(ResourceLocation[]::new);
    private static final int[] LED = {0, 0xff697480, 0xff50c3ff, 0xff57ff87, 0xffff812c, 0xffff363e, 0xffffcf44};
    private final Map<Fit, Mesh> meshes = new HashMap<>();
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
        Mesh mesh = meshes.computeIfAbsent(fit, Mesh::new);
        VertexConsumer out = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURES[(display >> 7) & 3]));
        for (var box : mesh.parts) box.compile(pose.last(), out, light, OverlayTexture.NO_OVERLAY, -1);
        boolean dim = lamp == Harness.OFF || (lamp >= Harness.LOW && mob.tickCount % 20 >= 12);
        for (var box : mesh.lights) box.compile(pose.last(), out, dim ? light : LightTexture.FULL_BRIGHT,
                OverlayTexture.NO_OVERLAY, LED[dim ? 1 : lamp]);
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

        return switch (m) {
            case CowModel<?> a -> new Fit(12, 14, 9, -3, -1, Shape.COW);
            case SheepModel<?> a -> mob instanceof Sheep s && s.isSheared()
                    ? new Fit(8, 12, 6, 1, -2, Shape.SHEEP) : new Fit(12, 14, 9, -1, -2, Shape.SHEEP);
            case PigModel<?> a -> mob instanceof Pig pig && pig.isSaddled()
                    ? new Fit(11, 5, 7, -1.6f, 3.5f, Shape.PIG) : new Fit(10, 11, 8, -1, -1, Shape.PIG);
            case ChickenModel<?> a -> new Fit(6, 5, 2, -3.4f, 1, Shape.CHICKEN);
            case WolfModel<?> a -> new Fit(7, 8, 6, -3.5f, 2, Shape.WOLF);
            case HorseModel<?> a -> new Fit(10, 6, 9, -8.2f, 2, Shape.HORSE);
            case GoatModel<?> a -> new Fit(11, 11, 11, -18, 0);
            case LlamaModel<?> a -> new Fit(12, 11, 10, -3, 1);
            case CamelModel<?> a -> new Fit(15, 6, 10, -12, 0);
            case StriderModel<?> a -> new Fit(16, 6, 6, -6.5f, 5);
            case RabbitModel<?> a -> new Fit(6, 6, 4, -2, -4);
            case OcelotModel<?> a -> new Fit(4, 9, 5, 2, 12);
            case FoxModel<?> a -> new Fit(6, 8, 5, -2.5f, 10);
            case PandaModel<?> a -> new Fit(19, 17, 12, -6.5f, 1);
            case TurtleModel<?> a -> new Fit(19, 15, 4, 4, 13);
            case BeeModel<?> a -> new Fit(7, 4, 3, -4, 2);
            case ArmadilloModel a -> new Fit(9, 8, 6, -7.4f, -4);
            case AxolotlModel<?> a -> new Fit(8, 6, 4, -2.5f, -4);
            case SnifferModel<?> a -> new Fit(25, 21, 15, -14, 3);
            case AllayModel a -> new Fit(4, 4, 1, -1.3f, 2);
            case ParrotModel a -> new Fit(3, 4, 2, -1.5f, 3);
            case SnowGolemModel<?> a -> new Fit(10, 7, 4, -5, -5);
            default -> new Fit(8, 8, 4, body == null ? 24 - Math.round(mob.getBbHeight()*14) : -4, 0);
        };
    }

    enum Shape { STANDARD, COW, SHEEP, CHICKEN, PIG, WOLF, HORSE }
    record Fit(int width, int length, int height, float top, float center, Shape shape) {
        Fit(int width, int length, int height, float top, float center) {
            this(width, length, height, top, center, Shape.STANDARD);
        }
    }

    // Each 32-pixel strip of the atlas is a material. UVs stay at one texel per model pixel.
    private static final class Mesh {
        final List<ModelPart.Cube> parts = new ArrayList<>(), lights = new ArrayList<>();
        static final Set<Direction> FACES = EnumSet.allOf(Direction.class);
        static final int CELL = 0, METAL = 32, CLOTH = 64, BELT = 96, COPPER = 128, CASE = 160, WHITE = 192;
        void box(int tex, float x, float y, float z, float w, float h, float d) {
            boolean mini = tex == CELL && (w < 7 || d < 6);
            int u = mini ? 6 - (int)d % 4 : 0;
            var box = new ModelPart.Cube(u, mini ? 2 : tex, x, y, z, w, h, d, 0, 0, 0, false, 128, 256, FACES);
            (tex == WHITE ? lights : parts).add(box);
        }
        Mesh(Fit f) {
            int w = f.width, d = f.length, h = f.height;
            float left = -w / 2f, y = f.top - .15f, z = f.center - d / 2f;
            boolean tiny = w <= 7 || h <= 4;
            float edge = tiny ? .45f : 1;
            float thick = tiny ? .6f : 1;
            box(CLOTH, left - .3f, y - .45f, z, w + .6f, .5f, d);
            float inset = switch (f.shape) {
                case SHEEP, PIG -> 1;
                case WOLF -> .75f;
                default -> 0;
            };
            float top = y - thick - .45f;
            if (inset > 0) {
                // Stepped outer rails follow the fleece, flanks or shoulder guards.
                box(METAL, left, top + .5f, z, w, thick - .05f, d);
                top -= .35f;
            }
            box(METAL, left + inset, top, z, w - inset*2, thick, d);
            float panel = w - 2*(inset + edge);
            if (f.shape == Shape.COW) {
                float half = (d - edge*2 - .75f) * .5f;
                box(CELL, left + edge, top - .1f, z + edge, panel, .18f, half);
                box(COPPER, left + edge, top - .15f, f.center - .375f, panel, .2f, .75f);
                box(CELL, left + edge, top - .1f, f.center + .375f, panel, .18f, half);
            } else {
                box(CELL, left + inset + edge, top - .1f, z + edge, panel, .18f, d - edge*2);
            }
            if (f.shape == Shape.HORSE) {
                box(BELT, left + 1, top - .22f, z+d-1, w-2, .35f, 1);
                box(COPPER, -1, top - .32f, z+d-1, 2, .4f, 1);
            }
            float strap = tiny ? .75f : 1.5f;
            for (int side : new int[]{-1,1}) {
                float x = side * (w/2f + .05f);
                float depth = f.shape == Shape.CHICKEN ? .72f : h * (f.shape == Shape.COW ? .92f : .76f);
                box(CLOTH, x - .4f, y - .4f, z + .1f, .8f, depth, d - .2f);
                if (f.shape == Shape.WOLF)
                    box(METAL, x-.54f, y-.35f, z+.2f, 1.08f, h*.6f, 2.25f);
                box(COPPER, x + side * .48f - .14f, y, z + .35f, .28f, tiny ? .45f : 1, d - .7f);
                if (h > 3) {
                    for (float band : new float[]{z + .5f, z + d - strap - .5f})
                        box(BELT, x + side * .45f - .22f, y + .25f, band, .44f, h, strap);
                }
                float boxW = tiny ? .75f : 1.4f, boxH = tiny ? 1.6f : 3.5f, boxD = tiny ? 2 : Math.min(5,d - 2);
                if (f.shape == Shape.PIG || f.shape == Shape.CHICKEN) {
                    boxW *= .8f;
                    boxH *= .8f;
                }
                float by = y + (f.shape == Shape.CHICKEN ? -.95f : tiny ? -.25f : 1);
                if (side < 0) {
                    // Right-side status window, separate from the left power pack.
                    float sx = x - .68f;
                    box(CASE, sx - .25f, by, f.center - boxD/2, .5f, boxH, boxD);
                    box(WHITE, sx - .36f, by + boxH*.24f, f.center - boxD*.36f, .16f, boxH*.52f, boxD*.72f);
                    continue;
                }
                float bx = x + side * (.46f + boxW/2);
                box(CASE, bx - boxW/2, by, f.center - boxD/2, boxW, boxH, boxD);
                box(METAL, bx + side * boxW/2 - .1f, by + .2f, f.center - boxD/2 + .2f, .2f, boxH - .4f, boxD - .4f);
                box(COPPER, bx + boxW/2 + .06f, by + .1f, f.center - boxD*.12f, .16f, boxH-.2f, boxD*.24f);
            }
            if (h > 3) for (float band : new float[]{z+.5f, z+d-strap-.5f})
                box(BELT, left - .5f, y+h, band, w+1, .45f, strap);
        }
    }
}
