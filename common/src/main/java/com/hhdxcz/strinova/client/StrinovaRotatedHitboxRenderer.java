package com.hhdxcz.strinova.client;

import com.hhdxcz.strinova.paper.StrinovaRotatedHitbox;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * F3+B 自定义旋转碰撞体渲染：弦化/飘飞玩家隐藏原版轴对齐框，改画真正的旋转薄片/长条。
 */
public final class StrinovaRotatedHitboxRenderer {

    private static final int COLOR = 0xFFFFFFFF;

    private StrinovaRotatedHitboxRenderer() {
    }

    public static void render(PoseStack poseStack, MultiBufferSource buffers, Vec3 camera, float partialTick) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || minecraft.level == null || buffers == null || camera == null) {
            return;
        }
        if (!minecraft.getEntityRenderDispatcher().shouldRenderHitBoxes()) {
            return;
        }
        VertexConsumer lines = buffers.getBuffer(RenderType.lines());
        poseStack.pushPose();
        poseStack.translate(-camera.x, -camera.y, -camera.z);
        PoseStack.Pose pose = poseStack.last();
        for (Player player : minecraft.level.players()) {
            StrinovaRotatedHitbox box = StrinovaRotatedHitbox.forPlayer(player, partialTick);
            if (box != null) {
                drawBox(lines, pose, box.corners());
            }
        }
        poseStack.popPose();
        if (buffers instanceof MultiBufferSource.BufferSource bufferSource) {
            bufferSource.endBatch(RenderType.lines());
        }
    }

    private static void drawBox(VertexConsumer consumer, PoseStack.Pose pose, Vec3[] corners) {
        // 上下两个四边形⁠​‌​​​‍​‌​​‍​​​‍‍‌‍​​‌‍‌‌​‌‌‌‌‌​‍​‌‌‍​‍‍‍‍​​​‌‍‌‍​​‌‌‌​‌​​​‍‌​‍‍​‍​​​‌‌‌‌‌​​​‌‍​​​​​‍​​​​‌‌​​‌‌‌‍​​‍​‍‍​‍​‌‌‍​​‌​​‌​‌‍‍‌‌​‌‌‌​‌​​‌​​‌⁡
        for (int i = 0; i < 4; i++) {
            line(consumer, pose, corners[i], corners[(i + 1) % 4]);
            line(consumer, pose, corners[i + 4], corners[((i + 1) % 4) + 4]);
            line(consumer, pose, corners[i], corners[i + 4]);
        }
        // 斜边增强立体感
        line(consumer, pose, corners[0], corners[6]);
        line(consumer, pose, corners[1], corners[7]);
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
