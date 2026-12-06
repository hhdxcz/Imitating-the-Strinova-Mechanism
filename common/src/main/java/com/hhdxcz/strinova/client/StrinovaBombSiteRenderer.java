package com.hhdxcz.strinova.client;

import com.hhdxcz.strinova.client.hud.StrinovaBombSiteState;
import com.hhdxcz.strinova.gameplay.StrinovaBombSite;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * 包点区域世界高亮：圆形画上下圆环 + 竖直支柱，矩形画上下边框 + 竖直支柱。
 * 只使用 RenderType.lines，不写入存档、不影响碰撞；客户端根据服务端下发的区域绘制。
 */
public final class StrinovaBombSiteRenderer {

    private static final float LINE_HEIGHT = 2.0F;
    private static final int SEGMENTS = 64;
    private static final int COLOR = 0xCCFFD24A;

    private StrinovaBombSiteRenderer() {
    }

    /** 在主世界渲染阶段调用；camera 为当前相机世界坐标。 */
    public static void render(PoseStack poseStack, MultiBufferSource buffers, Vec3 camera) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || minecraft.level == null || buffers == null || camera == null) {
            return;
        }
        List<StrinovaBombSite> sites = StrinovaBombSiteState.sites();
        if (sites.isEmpty()) {
            return;
        }
        Level level = minecraft.level;
        VertexConsumer lines = buffers.getBuffer(RenderType.lines());
        poseStack.pushPose();
        poseStack.translate(-camera.x, -camera.y, -camera.z);
        PoseStack.Pose pose = poseStack.last();
        for (StrinovaBombSite site : sites) {
            if (site == null || site.center() == null || !site.dimension().equals(level.dimension())) {
                continue;
            }
            if (site.shape() == StrinovaBombSite.Shape.CIRCLE) {
                renderCircle(lines, pose, site);
            } else {
                renderRectangle(lines, pose, site);
            }
        }
        poseStack.popPose();
        if (buffers instanceof MultiBufferSource.BufferSource bufferSource) {
            bufferSource.endBatch(RenderType.lines());
        }
    }

    private static void renderCircle(VertexConsumer lines, PoseStack.Pose pose, StrinovaBombSite site) {
        Vec3 center = site.center();
        double radius = site.radius();
        for (int ring = 0; ring <= 1; ring++) {
            double y = center.y + 0.03D + (ring == 0 ? 0.0D : LINE_HEIGHT);
            Vec3 previous = null;
            for (int i = 0; i <= SEGMENTS; i++) {
                double angle = Math.PI * 2.0D * i / SEGMENTS;
                Vec3 point = new Vec3(center.x + Math.cos(angle) * radius, y, center.z + Math.sin(angle) * radius);
                if (previous != null) {
                    line(lines, pose, previous, point);
                }
                previous = point;
                if (i % 8 == 0 && i < SEGMENTS) {
                    line(lines, pose, point, new Vec3(point.x, center.y + 0.03D, point.z));
                }
            }
        }
        // 中心十字标记⁠​‌​​​‍​‌​​‍​​​‍‍‌‍​​‌‍‌‌​‌‌‌‌‌​‍​‌‌‍​‍‍‍‍​​​‌‍‌‍​​‌‌‌​‌​​​‍‌​‍‍​‍​​​‌‌‌‌‌​​​‌‍​​​​​‍​​​‍‍​​‍‌‍​‌​​​‌​​​‌‌‌‌‌​‌​‍​​​‌‍​‍‌​​‍‍‍​​‍‍‍‌‌⁡
        line(lines, pose, new Vec3(center.x - 0.6D, center.y + 0.03D, center.z),
                new Vec3(center.x + 0.6D, center.y + 0.03D, center.z));
        line(lines, pose, new Vec3(center.x, center.y + 0.03D, center.z - 0.6D),
                new Vec3(center.x, center.y + 0.03D, center.z + 0.6D));
    }

    private static void renderRectangle(VertexConsumer lines, PoseStack.Pose pose, StrinovaBombSite site) {
        Vec3[] corners = site.corners();
        if (corners.length != 4) {
            return;
        }
        for (int i = 0; i < 4; i++) {
            Vec3 bottomA = corners[i];
            Vec3 bottomB = corners[(i + 1) % 4];
            Vec3 topA = bottomA.add(0.0D, LINE_HEIGHT, 0.0D);
            Vec3 topB = bottomB.add(0.0D, LINE_HEIGHT, 0.0D);
            line(lines, pose, bottomA, bottomB);
            line(lines, pose, topA, topB);
            line(lines, pose, bottomA, topA);
        }
        // 对角线，方便斜视角识别区域
        line(lines, pose, corners[0], corners[2]);
        line(lines, pose, corners[1], corners[3]);
    }

    private static void line(VertexConsumer consumer, PoseStack.Pose pose, Vec3 from, Vec3 to) {
        consumer.vertex(pose.pose(), (float) from.x, (float) from.y, (float) from.z)
                .color((COLOR >> 16) & 0xFF, (COLOR >> 8) & 0xFF, COLOR & 0xFF, (COLOR >>> 24) & 0xFF)
                .normal(pose.normal(), 0.0F, 1.0F, 0.0F)
                .endVertex();
        consumer.vertex(pose.pose(), (float) to.x, (float) to.y, (float) to.z)
                .color((COLOR >> 16) & 0xFF, (COLOR >> 8) & 0xFF, COLOR & 0xFF, (COLOR >>> 24) & 0xFF)
                .normal(pose.normal(), 0.0F, 1.0F, 0.0F)
                .endVertex();
    }
}
