package com.hhdxcz.strinova;

import com.hhdxcz.strinova.paper.StrinovaObbCollision;
import com.hhdxcz.strinova.paper.StrinovaRotatedHitbox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** OBB 移动碰撞的 SAT 相交数学测试（不依赖游戏世界）。 */
class ObbCollisionTest {

    private static StrinovaRotatedHitbox box(Vec3 center, Vec3 right, Vec3 forward,
                                             double halfRight, double halfForward) {
        return new StrinovaRotatedHitbox(center, right, new Vec3(0.0D, 1.0D, 0.0D), forward,
                halfRight, 0.5D, halfForward);
    }

    @Test
    void axisAlignedThinBoxHitsCenterBlockOnly() {
        StrinovaRotatedHitbox thin = box(Vec3.ZERO, new Vec3(1.0D, 0.0D, 0.0D), new Vec3(0.0D, 0.0D, 1.0D),
                1.0D, 0.05D);
        assertTrue(StrinovaObbCollision.intersectsAabb(thin, new AABB(-0.1D, -0.1D, -0.1D, 0.1D, 0.1D, 0.1D)));
        // 在薄片外的前后方向，原版外接 AABB 会误判，但自定 OBB 不应相交⁠​‌​​​‍​‌​​‍​​​‍‍‌‍​​‌‍‌‌​‌‌‌‌‌​‍​‌‌‍​‍‍‍‍​​​‌‍‌‍​​‌‌‌​‌​​​‍‌​‍‍​‍​​​‌‌‌‌‌​​​‌‍​​​​​‍​‌​‌‌​​​‌‌‌‌​​​‍‌​​​​‌‍‌​​​​‍‌​​​‍‌​​​‌​‌‌​‌‌​‍‌⁡
        assertFalse(StrinovaObbCollision.intersectsAabb(thin, new AABB(-0.1D, -0.1D, 0.3D, 0.1D, 0.1D, 0.5D)));
        // 薄片长轴方向仍然相交
        assertTrue(StrinovaObbCollision.intersectsAabb(thin, new AABB(0.8D, -0.1D, -0.05D, 1.0D, 0.1D, 0.05D)));
    }

    @Test
    void touchingGroundIsNotACollision() {
        // OBB 底部刚好在 y=0，地面 AABB 顶部也在 y=0：接触不应阻挡水平移动
        StrinovaRotatedHitbox standing = box(new Vec3(0.0D, 0.5D, 0.0D),
                new Vec3(1.0D, 0.0D, 0.0D), new Vec3(0.0D, 0.0D, 1.0D), 1.0D, 0.05D);
        assertFalse(StrinovaObbCollision.intersectsAabb(standing,
                new AABB(-16.0D, -1.0D, -16.0D, 16.0D, 0.0D, 16.0D)));
        // 真正下沉进地面才算碰撞
        assertTrue(StrinovaObbCollision.intersectsAabb(standing,
                new AABB(-16.0D, -1.0D, -16.0D, 16.0D, 0.02D, 16.0D)));
    }

    @Test
    void rotatedBoxDoesNotUseAxisAlignedCorners() {
        double angle = Math.PI / 4.0D;
        Vec3 right = new Vec3(Math.cos(angle), 0.0D, Math.sin(angle));
        Vec3 forward = new Vec3(-Math.sin(angle), 0.0D, Math.cos(angle));
        StrinovaRotatedHitbox rotated = box(Vec3.ZERO, right, forward, 1.0D, 0.05D);
        // 旋转盒在 +X 方向的 AABB 角点外：原版外接 AABB 会命中，但旋转盒本身不命中
        assertFalse(StrinovaObbCollision.intersectsAabb(rotated,
                new AABB(0.78D, -0.1D, -0.78D, 0.82D, 0.1D, -0.74D)));
        // 旋转盒中心处仍然命中
        assertTrue(StrinovaObbCollision.intersectsAabb(rotated,
                new AABB(-0.05D, -0.1D, -0.05D, 0.05D, 0.1D, 0.05D)));
    }
}
