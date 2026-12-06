package com.hhdxcz.strinova.paper;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.List;

/**
 * 弦化/飘飞的真正 OBB 移动碰撞：替换原版 Entity.collide(Vec3) 的 AABB 碰撞。
 *
 * <p>用旋转盒对周围方块/实体的 AABB 做 SAT 相交检测，逐轴（Y→X→Z）二分求最大可移动距离，
 * 从而实现任意角度朝向的移动碰撞；同时保留滑动（各轴独立阻挡）。</p>
 *
 * <p>限制：未实现台阶自动抬升/液体特殊逻辑；玩家仍需自行跳跃上台阶。</p>
 */
public final class StrinovaObbCollision {

    /** 接触容差：贴着地面/墙面的 OBB 不算碰撞，否则平地会被地面 AABB 卡住。 */
    private static final double SAT_EPSILON = 1.0E-5D;

    private static final Vec3 AXIS_X = new Vec3(1.0D, 0.0D, 0.0D);
    private static final Vec3 AXIS_Y = new Vec3(0.0D, 1.0D, 0.0D);
    private static final Vec3 AXIS_Z = new Vec3(0.0D, 0.0D, 1.0D);

    private StrinovaObbCollision() {
    }

    /** 供 Entity.collide Mixin 调用：返回 OBB 允许的移动向量。 */
    public static Vec3 collide(Player player, Vec3 movement) {
        StrinovaRotatedHitbox box = StrinovaRotatedHitbox.forPlayer(player);
        if (box == null || movement == null || movement.lengthSqr() < 1.0E-12D) {
            return movement;
        }
        List<AABB> colliders = collectColliders(player, box, movement);
        if (colliders.isEmpty()) {
            return movement;
        }

        Vec3 result = Vec3.ZERO;
        // 先处理竖直，再水平；各轴独立滑动，接近原版 collide 的逐轴结算⁠​‌​​​‍​‌​​‍​​​‍‍‌‍​​‌‍‌‌​‌‌‌‌‌​‍​‌‌‍​‍‍‍‍​​​‌‍‌‍​​‌‌‌​‌​​​‍‌​‍‍​‍​​​‌‌‌‌‌​​​‌‍​​​​​‍​‌​‍​‍​‍‌‌‍​​‍‍‌​‍​‍‍‌‍‍​‍‌​‍​​‍‍‌‌‌​‍​​‌‍​‌‍‌​‍⁡
        result = moveAxis(box, result, AXIS_Y, movement.y, colliders);
        result = moveAxis(box, result, AXIS_X, movement.x, colliders);
        result = moveAxis(box, result, AXIS_Z, movement.z, colliders);
        return result;
    }

    private static Vec3 moveAxis(StrinovaRotatedHitbox box, Vec3 current, Vec3 axis, double delta,
                                 List<AABB> colliders) {
        if (Math.abs(delta) < 1.0E-9D) {
            return current;
        }
        Vec3 full = current.add(axis.scale(delta));
        // 已经卡在方块里（切换状态/传送）：允许移动，避免永久卡住
        if (collides(box, current, colliders)) {
            return full;
        }
        if (!collides(box, full, colliders)) {
            return full;
        }
        double low = 0.0D;
        double high = 1.0D;
        for (int i = 0; i < 12; i++) {
            double mid = (low + high) * 0.5D;
            if (collides(box, current.add(axis.scale(delta * mid)), colliders)) {
                high = mid;
            } else {
                low = mid;
            }
        }
        return current.add(axis.scale(delta * low));
    }

    /** 站在地面检测：向下 0.02 格探针与 OBB 相交，用于修正 OBB collide 后的 onGround。 */
    public static boolean isStandingOnGround(Player player) {
        StrinovaRotatedHitbox box = StrinovaRotatedHitbox.forPlayer(player);
        if (box == null) {
            return false;
        }
        List<AABB> colliders = collectColliders(player, box, new Vec3(0.0D, -0.05D, 0.0D));
        if (colliders.isEmpty()) {
            return false;
        }
        return collides(box, new Vec3(0.0D, -0.02D, 0.0D), colliders);
    }

    private static boolean collides(StrinovaRotatedHitbox box, Vec3 offset, List<AABB> colliders) {
        StrinovaRotatedHitbox moved = box.translate(offset);
        for (AABB collider : colliders) {
            if (intersectsAabb(moved, collider)) {
                return true;
            }
        }
        return false;
    }

    private static List<AABB> collectColliders(Player player, StrinovaRotatedHitbox box, Vec3 movement) {
        AABB broad = box.boundingBox().expandTowards(movement).inflate(0.10D);
        List<AABB> colliders = new ArrayList<>();
        for (VoxelShape shape : player.level().getBlockCollisions(player, broad)) {
            for (AABB aabb : shape.toAabbs()) {
                if (aabb != null && !aabb.hasNaN()) {
                    colliders.add(aabb);
                }
            }
        }
        for (VoxelShape shape : player.level().getEntityCollisions(player, broad)) {
            for (AABB aabb : shape.toAabbs()) {
                if (aabb != null && !aabb.hasNaN()) {
                    colliders.add(aabb);
                }
            }
        }
        return colliders;
    }

    /** OBB 与 AABB 的分离轴（SAT）相交检测：3 个 AABB 轴 + 3 个 OBB 轴 + 9 个叉积轴。 */
    public static boolean intersectsAabb(StrinovaRotatedHitbox box, AABB aabb) {
        return intersects(box.center(), box.right(), box.up(), box.forward(),
                box.halfRight(), box.halfUp(), box.halfForward(), aabb);
    }

    private static boolean intersects(Vec3 center, Vec3 right, Vec3 up, Vec3 forward,
                                      double hRight, double hUp, double hForward, AABB aabb) {
        Vec3 aabbCenter = aabb.getCenter();
        Vec3 delta = center.subtract(aabbCenter);
        double aabbHx = aabb.getXsize() * 0.5D;
        double aabbHy = aabb.getYsize() * 0.5D;
        double aabbHz = aabb.getZsize() * 0.5D;
        Vec3[] obbAxes = {right, up, forward};
        double[] obbHalf = {hRight, hUp, hForward};
        Vec3[] aabbAxes = {AXIS_X, AXIS_Y, AXIS_Z};
        double[] aabbHalf = {aabbHx, aabbHy, aabbHz};

        // AABB 的三个面法线
        for (int i = 0; i < 3; i++) {
            Vec3 axis = aabbAxes[i];
            double projection = Math.abs(delta.dot(axis));
            double radius = aabbHalf[i];
            for (int j = 0; j < 3; j++) {
                radius += obbHalf[j] * Math.abs(obbAxes[j].dot(axis));
            }
            if (projection >= radius - SAT_EPSILON) {
                return false;
            }
        }
        // OBB 的三个轴
        for (int i = 0; i < 3; i++) {
            Vec3 axis = obbAxes[i];
            double projection = Math.abs(delta.dot(axis));
            double radius = obbHalf[i];
            for (int j = 0; j < 3; j++) {
                radius += aabbHalf[j] * Math.abs(aabbAxes[j].dot(axis));
            }
            if (projection >= radius - SAT_EPSILON) {
                return false;
            }
        }
        // 9 个叉积轴
        for (Vec3 aabbAxis : aabbAxes) {
            for (Vec3 obbAxis : obbAxes) {
                Vec3 cross = aabbAxis.cross(obbAxis);
                double lengthSqr = cross.lengthSqr();
                if (lengthSqr < 1.0E-12D) {
                    continue;
                }
                Vec3 axis = cross.scale(1.0D / Math.sqrt(lengthSqr));
                double projection = Math.abs(delta.dot(axis));
                double radius = 0.0D;
                for (int i = 0; i < 3; i++) {
                    radius += obbHalf[i] * Math.abs(obbAxes[i].dot(axis));
                    radius += aabbHalf[i] * Math.abs(aabbAxes[i].dot(axis));
                }
                if (projection >= radius - SAT_EPSILON) {
                    return false;
                }
            }
        }
        return true;
    }
}
