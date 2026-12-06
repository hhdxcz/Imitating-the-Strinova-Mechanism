package com.hhdxcz.strinova.paper;

import com.hhdxcz.strinova.collision.StrinovaCollisionBoxTuning;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 自定义旋转碰撞体（OBB）：用于弦化薄片 / 飘飞长条的精确 F3+B 显示。
 *
 * <p>Minecraft 实体碰撞箱只能是轴对齐 AABB，移动/方块碰撞仍使用外接 AABB；
 * 这里额外提供真正的旋转盒（中心 + right/up/forward 三个轴 + 半长），
 * 客户端在 F3+B 时隐藏原版方块框并绘制该 OBB，后续也可用于自定义命中检测。</p>
 */
public record StrinovaRotatedHitbox(Vec3 center, Vec3 right, Vec3 up, Vec3 forward,
                                    double halfRight, double halfUp, double halfForward) {

    /** 根据玩家当前状态构造旋转盒；不是弦化/飘飞时返回 null。 */
    public static StrinovaRotatedHitbox forPlayer(Player player) {
        return forPlayer(player, 1.0F);
    }

    /**
     * 带帧插值的构造：F3+B 渲染用 partialTick 插值位置/朝向，避免移动时 OBB 抖动。
     * 碰撞逻辑使用 {@link #forPlayer(Player)}（partialTick=1，即当前 tick）。
     */
    public static StrinovaRotatedHitbox forPlayer(Player player, float partialTick) {
        if (player == null) {
            return null;
        }
        var id = player.getUUID();
        boolean paper = WaPaperState.isPaper(id);
        boolean fly = WaPaperState.isFly(id);
        if (!paper && !fly) {
            return null;
        }
        // 贴墙状态沿用之前的碰撞箱（原版 AABB）；只有非贴墙纸片/飘飞使用旋转 OBB⁠​‌​​​‍​‌​​‍​​​‍‍‌‍​​‌‍‌‌​‌‌‌‌‌​‍​‌‌‍​‍‍‍‍​​​‌‍‌‍​​‌‌‌​‌​​​‍‌​‍‍​‍​​​‌‌‌‌‌​​​‌‍​​​​​‍​‌‍‍​‌​​‌‍‌‍​​​‌​‍​​​‍‌‍​‌‍‍‌‍​‍‍‌‌‌​‍‌‌‌‌​‌‍​‌​⁡
        if (paper && WaPaperState.isWall(id)) {
            return null;
        }
        EntityDimensions dims = player.getDimensions(player.getPose());
        // 关联“自定义碰撞箱”界面的偏移/尺寸设置（弦化用 sync，飘飞用 fly）
        StrinovaCollisionBoxTuning.Tuning tuning = paper
                ? StrinovaCollisionBoxTuning.getSync(id) : StrinovaCollisionBoxTuning.getFly(id);
        double offsetX = tuning.offsetX();
        double offsetY = tuning.offsetY();
        double offsetZ = tuning.offsetZ();
        double extraX = tuning.sizeX();
        double extraY = tuning.sizeY();
        double extraZ = tuning.sizeZ();

        float tick = Math.max(0.0F, Math.min(1.0F, partialTick));
        double x = net.minecraft.util.Mth.lerp(tick, player.xo, player.getX());
        double y = net.minecraft.util.Mth.lerp(tick, player.yo, player.getY());
        double z = net.minecraft.util.Mth.lerp(tick, player.zo, player.getZ());
        double yawRad = Math.toRadians(net.minecraft.util.Mth.rotLerp(tick, player.yRotO, player.getYRot()));
        Vec3 up = new Vec3(0.0D, 1.0D, 0.0D);
        double width = Math.max(0.05D, dims.width);
        if (paper) {
            // 非贴墙纸片：模型视觉平面相对正前方有 45° 朝向；碰撞盒同步旋转
            double planeYaw = yawRad - Math.PI / 4.0D;
            double cos = Math.cos(planeYaw);
            double sin = Math.sin(planeYaw);
            Vec3 right = new Vec3(cos, 0.0D, sin);
            Vec3 forward = new Vec3(-sin, 0.0D, cos);
            double height = Math.max(0.1D, dims.height + extraY);
            double thickness = Math.max(0.02D, width * 0.06D);
            Vec3 center = new Vec3(x + offsetX,
                    y + offsetY + height * 0.5D,
                    z + offsetZ);
            return new StrinovaRotatedHitbox(center, right, up, forward,
                    Math.max(0.05D, width * 0.5D + extraX * 0.5D), height * 0.5D,
                    Math.max(0.02D, thickness * 0.5D + extraZ * 0.5D));
        }

        double cos = Math.cos(yawRad);
        double sin = Math.sin(yawRad);
        // 飘飞长条的长轴沿视线水平方向；视觉/碰撞长度 = 身高 × 1.4 + 1 格
        Vec3 right = new Vec3(cos, 0.0D, sin);
        Vec3 forward = new Vec3(-sin, 0.0D, cos);
        double thickness = Math.max(0.02D, width * 0.2D + extraY);
        double length = Math.max(0.1D, dims.height * 1.4D + 1.0D + extraZ);
        Vec3 center = new Vec3(x + offsetX,
                y + offsetY + thickness * 0.5D,
                z + offsetZ);
        return new StrinovaRotatedHitbox(center, right, up, forward,
                width * 0.5D + extraX * 0.5D, thickness * 0.5D, length * 0.5D);
    }

    /** 平移中心，保持朝向/尺寸。 */
    public StrinovaRotatedHitbox translate(Vec3 offset) {
        return new StrinovaRotatedHitbox(center.add(offset), right, up, forward,
                halfRight, halfUp, halfForward);
    }

    /** 8 个角点（底面 4 个在前）。 */
    public Vec3[] corners() {
        Vec3 r = right.scale(halfRight);
        Vec3 u = up.scale(halfUp);
        Vec3 f = forward.scale(halfForward);
        return new Vec3[]{
                center.add(r).add(u).add(f),
                center.add(r).add(u).subtract(f),
                center.subtract(r).add(u).subtract(f),
                center.subtract(r).add(u).add(f),
                center.add(r).subtract(u).add(f),
                center.add(r).subtract(u).subtract(f),
                center.subtract(r).subtract(u).subtract(f),
                center.subtract(r).subtract(u).add(f)
        };
    }

    /** 点到旋转盒表面的距离（在盒内为 0）。 */
    public double distanceToPoint(Vec3 point) {
        Vec3 delta = point.subtract(center);
        double dx = Math.max(0.0D, Math.abs(delta.dot(right)) - halfRight);
        double dy = Math.max(0.0D, Math.abs(delta.dot(up)) - halfUp);
        double dz = Math.max(0.0D, Math.abs(delta.dot(forward)) - halfForward);
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /** 点是否在旋转盒内（局部坐标绝对值比较）。 */
    public boolean contains(Vec3 point) {
        Vec3 delta = point.subtract(center);
        return Math.abs(delta.dot(right)) <= halfRight
                && Math.abs(delta.dot(up)) <= halfUp
                && Math.abs(delta.dot(forward)) <= halfForward;
    }

    /** 线段与旋转盒的 slab 检测（用于后续射线命中）。 */
    public boolean intersectsSegment(Vec3 from, Vec3 to) {
        Vec3 direction = to.subtract(from);
        double[] origin = {from.subtract(center).dot(right), from.subtract(center).dot(up), from.subtract(center).dot(forward)};
        double[] dir = {direction.dot(right), direction.dot(up), direction.dot(forward)};
        double[] half = {halfRight, halfUp, halfForward};
        double tMin = 0.0D;
        double tMax = 1.0D;
        for (int axis = 0; axis < 3; axis++) {
            if (Math.abs(dir[axis]) < 1.0E-7D) {
                if (Math.abs(origin[axis]) > half[axis]) {
                    return false;
                }
                continue;
            }
            double inv = 1.0D / dir[axis];
            double t1 = (-half[axis] - origin[axis]) * inv;
            double t2 = (half[axis] - origin[axis]) * inv;
            if (t1 > t2) {
                double tmp = t1;
                t1 = t2;
                t2 = tmp;
            }
            tMin = Math.max(tMin, t1);
            tMax = Math.min(tMax, t2);
            if (tMin > tMax) {
                return false;
            }
        }
        return true;
    }

    /** 用旋转盒尺寸计算外接 AABB（供参考/调试）。 */
    public AABB boundingBox() {
        double hx = Math.abs(right.x) * halfRight + Math.abs(up.x) * halfUp + Math.abs(forward.x) * halfForward;
        double hy = Math.abs(right.y) * halfRight + Math.abs(up.y) * halfUp + Math.abs(forward.y) * halfForward;
        double hz = Math.abs(right.z) * halfRight + Math.abs(up.z) * halfUp + Math.abs(forward.z) * halfForward;
        return new AABB(center.x - hx, center.y - hy, center.z - hz,
                center.x + hx, center.y + hy, center.z + hz);
    }
}
