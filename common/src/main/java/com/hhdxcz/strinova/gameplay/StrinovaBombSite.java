package com.hhdxcz.strinova.gameplay;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 可下包的包点区域：圆形（半径）或矩形（宽/深 + 朝向）。
 *
 * <p>服务端用于下包判定，客户端用于世界高亮框渲染（{@code StrinovaBombSiteRenderer}）。
 * 矩形以放置时玩家位置为中心，宽沿玩家左右方向、深沿玩家前后方向，朝向取放置时 yaw。</p>
 */
public record StrinovaBombSite(String name, ResourceKey<Level> dimension, Vec3 center,
                               Shape shape, double radius, double halfWidth, double halfDepth,
                               float yaw) {

    /** 包点形状。 */
    public enum Shape {
        CIRCLE,
        RECTANGLE
    }

    /** 圆形包点。 */
    public static StrinovaBombSite circle(String name, ResourceKey<Level> dimension, Vec3 center, double radius) {
        return new StrinovaBombSite(name, dimension, center, Shape.CIRCLE,
                Math.max(1.0D, radius), 0.0D, 0.0D, 0.0F);
    }

    /** 矩形包点：halfWidth/halfDepth 为半宽/半深。 */
    public static StrinovaBombSite rectangle(String name, ResourceKey<Level> dimension, Vec3 center,
                                            double halfWidth, double halfDepth, float yaw) {
        return new StrinovaBombSite(name, dimension, center, Shape.RECTANGLE,
                0.0D, Math.max(0.5D, halfWidth), Math.max(0.5D, halfDepth), yaw);
    }

    /** 世界坐标是否落在该包点内（水平区域 + 垂直容差）。 */
    public boolean contains(Vec3 position) {
        if (position == null || center == null) {
            return false;
        }
        if (Math.abs(position.y - center.y) > 8.0D) {
            return false;
        }
        double dx = position.x - center.x;
        double dz = position.z - center.z;
        if (shape == Shape.CIRCLE) {
            return dx * dx + dz * dz <= radius * radius;
        }
        double radians = Math.toRadians(yaw);
        double cos = Math.cos(radians);
        double sin = Math.sin(radians);
        // right = (cos, sin)，forward = (-sin, cos)⁠​‌​​​‍​‌​​‍​​​‍‍‌‍​​‌‍‌‌​‌‌‌‌‌​‍​‌‌‍​‍‍‍‍​​​‌‍‌‍​​‌‌‌​‌​​​‍‌​‍‍​‍​​​‌‌‌‌‌​​​‌‍​​​​​‍​‍‍‌​‌​‍​‌‌‍​​‌‍‍​​‌‌‍​‍​​‍‌‍​​‌​​‍‍​‍​​‍‍​​​‌​​⁡
        double localX = dx * cos + dz * sin;
        double localZ = -dx * sin + dz * cos;
        return Math.abs(localX) <= halfWidth && Math.abs(localZ) <= halfDepth;
    }

    /** 矩形的四个角（y 使用包点中心高度）；圆形返回空数组。 */
    public Vec3[] corners() {
        if (shape != Shape.RECTANGLE) {
            return new Vec3[0];
        }
        double radians = Math.toRadians(yaw);
        double cos = Math.cos(radians);
        double sin = Math.sin(radians);
        Vec3 right = new Vec3(cos, 0.0D, sin).scale(halfWidth);
        Vec3 forward = new Vec3(-sin, 0.0D, cos).scale(halfDepth);
        return new Vec3[]{
                center.add(right).add(forward),
                center.add(right).subtract(forward),
                center.subtract(right).subtract(forward),
                center.subtract(right).add(forward)
        };
    }
}
