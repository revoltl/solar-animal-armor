package com.ruivo.solar.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.ruivo.solar.*;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

@EventBusSubscriber(modid = SolarArmor.ID, value = Dist.CLIENT)
public final class CollectorPreview {
    private static final IntOpenHashSet targets = new IntOpenHashSet();
    private static ClientLevel world;
    private static Vec3 center;
    private static int ticks;

    public static void show(RangePreview packet) {
        world = Minecraft.getInstance().level;
        center = packet.center().getCenter();
        targets.clear();
        packet.entities().forEach(id -> targets.add(id.intValue()));
        ticks = 100;
    }

    public static boolean glowing(Entity mob) {
        return ticks > 0 && mob.level() == world && targets.contains(mob.getId());
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if (ticks == 0) return;
        Minecraft mc = Minecraft.getInstance();
        if (world != mc.level || (!mc.isPaused() && --ticks == 0)) {
            ticks = 0;
            targets.clear();
            world = null;
        }
    }

    // A unit sphere in 15 degree intervals. Cache vertices, not world-space positions.
    private static final float[] GRID = grid();
    private static float[] grid() {
        float[] grid = new float[23 * 72 * 3];
        int k = 0;
        for (int i = 0; i < 23; i++) {
            double a = Math.PI * (i < 12 ? i : i - 11) / 12;
            for (int n = 0; n < 72; n++) {
                double b = Math.PI * n / 36;
                if (i < 12) {
                    grid[k++] = (float)(Math.cos(a) * Math.cos(b));
                    grid[k++] = (float)Math.sin(b);
                    grid[k++] = (float)(Math.sin(a) * Math.cos(b));
                } else {
                    grid[k++] = (float)(Math.sin(a) * Math.cos(b));
                    grid[k++] = (float)Math.cos(a);
                    grid[k++] = (float)(Math.sin(a) * Math.sin(b));
                }
            }
        }
        return grid;
    }

    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if (ticks <= 0 || event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        var mc = Minecraft.getInstance();
        if (world != mc.level) return;
        var pose = event.getPoseStack();
        var offset = center.subtract(event.getCamera().getPosition());
        pose.pushPose();
        pose.translate(offset.x, offset.y, offset.z);
        float radius = CollectorEntity.RADIUS;
        pose.scale(radius, radius, radius);
        var buffers = mc.renderBuffers().bufferSource();
        var type = RenderType.lines();
        VertexConsumer lines = buffers.getBuffer(type);
        var mat = pose.last();
        for (int i = 0; i < GRID.length; i += 3) {
            int k = (i + 3) % 216 == 0 ? i - 213 : i + 3;
            float x = GRID[k] - GRID[i], y = GRID[k+1] - GRID[i+1], z = GRID[k+2] - GRID[i+2];
            lines.addVertex(mat, GRID[i], GRID[i+1], GRID[i+2]).setColor(49, 225, 255, 175).setNormal(mat, x, y, z);
            lines.addVertex(mat, GRID[k], GRID[k+1], GRID[k+2]).setColor(49, 225, 255, 175).setNormal(mat, x, y, z);
        }
        buffers.endBatch(type);
        pose.popPose();
    }
}
