package com.hhdxcz.strinova.mixin;

import com.hhdxcz.strinova.client.StrinovaCollisionPreviewFlyContext;
import com.hhdxcz.strinova.collision.StrinovaCollisionBoxTuning;
import com.hhdxcz.strinova.collision.StrinovaCompoundCollision;
import com.hhdxcz.strinova.paper.WaPaperState;
import dev.architectury.platform.Platform;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

// 实体碰撞箱 Mixin：拦截 setBoundingBox 和 getEyeHeight 等方法，实现弦化/飘飞/段跳状态下的碰撞箱与视角调整⁠​‌​​​‍​‌​​‍​​​‍‍‌‍​​‌‍‌‌​‌‌‌‌‌​‍​‌‌‍​‍‍‍‍​​​‌‍‌‍​​‌‌‌​‌​​​‍‌​‍‍​‍​​​‌‌‌‌‌​​​‌‍​​​​​‍​‌‍‍‍‍​​​‌​‍​‌‍‍​​​‍‍‌​‌​‍‍‍‍‌​​​​‌​​‍‌‌‍‍​‌​‌​‍⁡
@Mixin(Entity.class)
public abstract class EntitySetBoundingBoxMixin {

    @Shadow
    private AABB bb;

    @Unique
    private static final double STRINOVA_VANILLA_STANDING_EYE_HEIGHT = 1.62D;

    @Unique
    private static final String STRINOVA_TARGET_YSM_MODEL_NAME = "香奈美-世纪歌姬";

    @Unique
    private static final String STRINOVA_TARGET_YSM_MODEL_FILE = "香奈美-世纪歌姬.ysm";

    @Unique
    private static Boolean STRINOVA_YSM_LOADED;

    @Unique
    private static final ConcurrentHashMap<UUID, Long> STRINOVA_YSM_TARGET_CACHE = new ConcurrentHashMap<>();

    @Unique
    private static final ThreadLocal<Boolean> STRINOVA_DISABLE_FLY_EYE_HOOK = ThreadLocal.withInitial(() -> false);

    // 检测 YSM 模组是否已加载
    @Unique
    private static boolean strinova$isYsmLoaded() {
        Boolean loaded = STRINOVA_YSM_LOADED;
        if (loaded != null) {
            return loaded.booleanValue();
        }
        boolean v;
        try {
            v = Platform.isModLoaded("yes_steve_model");
        } catch (Throwable t) {
            v = false;
        }
        STRINOVA_YSM_LOADED = v;
        return v;
    }

    // 将 YSM 缓存信息打包为 long（高 32 位为下次检测 tick，低 32 位为匹配标志）
    @Unique
    private static long strinova$packYsmCache(int nextCheckTick, boolean matched) {
        return (((long) nextCheckTick) << 32) | (matched ? 1L : 0L);
    }

    @Unique
    private static int strinova$unpackNextCheckTick(long packed) {
        return (int) (packed >>> 32);
    }

    @Unique
    private static boolean strinova$unpackMatched(long packed) {
        return (packed & 1L) != 0L;
    }

    // 检测玩家是否使用了目标 YSM 模型（带缓存）
    @Unique
    private static boolean strinova$isTargetYsmModel(Player player) {
        if (player == null) {
            return false;
        }
        int tick = player.tickCount;
        if ((tick & 0xFF) == 0 && STRINOVA_YSM_TARGET_CACHE.size() > 1024) {
            STRINOVA_YSM_TARGET_CACHE.clear();
        }
        UUID id = player.getUUID();
        Long packed = STRINOVA_YSM_TARGET_CACHE.get(id);
        if (packed != null) {
            int nextCheckTick = strinova$unpackNextCheckTick(packed.longValue());
            if (tick < nextCheckTick) {
                return strinova$unpackMatched(packed.longValue());
            }
        }
        boolean matched = strinova$scanSynchedDataForTarget(player);
        STRINOVA_YSM_TARGET_CACHE.put(id, strinova$packYsmCache(tick + 20, matched));
        return matched;
    }

    // 扫描玩家同步数据判断是否为目标 YSM 模型
    @Unique
    private static boolean strinova$scanSynchedDataForTarget(Player player) {
        try {
            SynchedEntityData data = player.getEntityData();
            Iterable<?> items = strinova$getSynchedDataItems(data);
            if (items == null) {
                return false;
            }
            for (Object item : items) {
                Object value = strinova$getDataItemValue(item);
                if (strinova$isTargetModelValue(value)) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
            return false;
        }
        return false;
    }

    // 判断值是否包含目标模型名
    @Unique
    private static boolean strinova$isTargetModelValue(Object value) {
        if (value == null) {
            return false;
        }
        if (value instanceof String s) {
            return s.contains(STRINOVA_TARGET_YSM_MODEL_NAME) || s.contains(STRINOVA_TARGET_YSM_MODEL_FILE);
        }
        String s = String.valueOf(value);
        return s.contains(STRINOVA_TARGET_YSM_MODEL_NAME) || s.contains(STRINOVA_TARGET_YSM_MODEL_FILE);
    }

    // 从 SynchedEntityData 获取所有同步数据项（兼容多种字段名）
    @Unique
    private static Iterable<?> strinova$getSynchedDataItems(SynchedEntityData data) {
        if (data == null) {
            return null;
        }
        try {
            Method m = SynchedEntityData.class.getDeclaredMethod("getAll");
            m.setAccessible(true);
            Object res = m.invoke(data);
            if (res instanceof Iterable<?> iterable) {
                return iterable;
            }
        } catch (Throwable ignored) {
        }
        try {
            Field byId = SynchedEntityData.class.getDeclaredField("itemsById");
            byId.setAccessible(true);
            Object map = byId.get(data);
            Iterable<?> values = strinova$tryGetValuesIterable(map);
            if (values != null) {
                return values;
            }
        } catch (Throwable ignored) {
        }
        try {
            Field items = SynchedEntityData.class.getDeclaredField("items");
            items.setAccessible(true);
            Object res = items.get(data);
            if (res instanceof Iterable<?> iterable) {
                return iterable;
            }
            Iterable<?> values = strinova$tryGetValuesIterable(res);
            if (values != null) {
                return values;
            }
        } catch (Throwable ignored) {
        }
        for (Field f : SynchedEntityData.class.getDeclaredFields()) {
            try {
                f.setAccessible(true);
                Object res = f.get(data);
                if (res instanceof Iterable<?> iterable) {
                    return iterable;
                }
                Iterable<?> values = strinova$tryGetValuesIterable(res);
                if (values != null) {
                    return values;
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    // 尝试从 Map 对象获取 values() 迭代器
    @Unique
    private static Iterable<?> strinova$tryGetValuesIterable(Object maybeMap) {
        if (maybeMap == null) {
            return null;
        }
        try {
            Method values = maybeMap.getClass().getMethod("values");
            Object res = values.invoke(maybeMap);
            if (res instanceof Iterable<?> iterable) {
                return iterable;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    // 获取同步数据项的值（兼容多种 API）
    @Unique
    private static Object strinova$getDataItemValue(Object item) {
        if (item == null) {
            return null;
        }
        try {
            Method m = item.getClass().getMethod("getValue");
            m.setAccessible(true);
            return m.invoke(item);
        } catch (Throwable ignored) {
        }
        try {
            Method m = item.getClass().getMethod("value");
            m.setAccessible(true);
            return m.invoke(item);
        } catch (Throwable ignored) {
        }
        try {
            Field f = item.getClass().getDeclaredField("value");
            f.setAccessible(true);
            return f.get(item);
        } catch (Throwable ignored) {
        }
        for (Field f : item.getClass().getDeclaredFields()) {
            try {
                if ((f.getModifiers() & java.lang.reflect.Modifier.STATIC) != 0) {
                    continue;
                }
                f.setAccessible(true);
                return f.get(item);
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    // 获取玩家的模型高度缩放比（基于眼睛高度与标准值的比值）
    @Unique
    private static double strinova$getModelHeightScale(Player player) {
        if (player == null) {
            return 1.0D;
        }
        STRINOVA_DISABLE_FLY_EYE_HOOK.set(true);
        float eye;
        try {
            eye = player.getEyeHeight(Pose.STANDING);
        } finally {
            STRINOVA_DISABLE_FLY_EYE_HOOK.set(false);
        }
        if (!(eye > 1.0E-4F)) {
            return 1.0D;
        }
        double scale = (double) eye / STRINOVA_VANILLA_STANDING_EYE_HEIGHT;
        if (scale < 0.25D) {
            scale = 0.25D;
        } else if (scale > 4.0D) {
            scale = 4.0D;
        }
        return Math.abs(scale - 1.0D) < 0.01D ? 1.0D : scale;
    }

    // 按缩放比例调整碰撞箱高度
    @Unique
    private static AABB strinova$scaleBoxHeight(AABB box, double scale) {
        if (box == null || scale == 1.0D) {
            return box;
        }
        double h = box.getYsize();
        if (!(h > 0.0D)) {
            return box;
        }
        double minY = box.minY;
        double maxY = minY + Math.max(0.1D, h * scale);
        return new AABB(box.minX, minY, box.minZ, box.maxX, maxY, box.maxZ);
    }

    // 弦化/飘飞移动：用自定义 OBB 替换原版 AABB collide，实现任意角度移动碰撞
    @Inject(method = "collide(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void strinova$obbCollide(Vec3 movement, CallbackInfoReturnable<Vec3> cir) {
        Object selfObj = this;
        if (!(selfObj instanceof Player player)) {
            return;
        }
        UUID playerId = player.getUUID();
        if (!WaPaperState.isPaper(playerId) && !WaPaperState.isFly(playerId)) {
            return;
        }
        // 贴墙沿用原版 AABB 碰撞箱/碰撞逻辑
        if (WaPaperState.isWall(playerId)) {
            return;
        }
        if (player.isSpectator() || player.isPassenger() || player.noPhysics) {
            return;
        }
        cir.setReturnValue(com.hhdxcz.strinova.paper.StrinovaObbCollision.collide(player, movement));
    }

    // OBB collide 之后修正 onGround：否则平地弦化会被误判为空中，导致连按 Ctrl 进入飘飞
    @Inject(method = "move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V",
            at = @At("RETURN"), require = 0)
    private void strinova$refreshObbOnGround(net.minecraft.world.entity.MoverType type, Vec3 movement,
                                             CallbackInfo ci) {
        Object selfObj = this;
        if (!(selfObj instanceof Player player)) {
            return;
        }
        UUID playerId = player.getUUID();
        if (!WaPaperState.isPaper(playerId) && !WaPaperState.isFly(playerId)) {
            return;
        }
        if (WaPaperState.isWall(playerId) || player.isSpectator() || player.isPassenger() || player.noPhysics) {
            return;
        }
        if (com.hhdxcz.strinova.paper.StrinovaObbCollision.isStandingOnGround(player)) {
            player.setOnGround(true);
        }
    }

    // 弦化/飘飞时视角改变也立即刷新 AABB，否则站着转动视角 F3+B 框不会跟随
    @Inject(method = "setYRot(F)V", at = @At("TAIL"), require = 0)
    private void strinova$refreshRotatedBoxOnYaw(float yaw, CallbackInfo ci) {
        Object selfObj = this;
        if (!(selfObj instanceof Player player)) {
            return;
        }
        UUID playerId = player.getUUID();
        if (!WaPaperState.isPaper(playerId) && !WaPaperState.isFly(playerId)) {
            return;
        }
        EntityDimensions dimensions = player.getDimensions(player.getPose());
        player.setBoundingBox(dimensions.makeBoundingBox(player.position()));
    }

    // 拦截 setBoundingBox：根据玩家状态（弦化/飘飞/同步）调整碰撞箱
    @ModifyVariable(
            method = "setBoundingBox(Lnet/minecraft/world/phys/AABB;)V",
            at = @At("HEAD"),
            argsOnly = true
    )
    private AABB strinova$adjustBoundingBox(AABB box) {
        Object selfObj = this;
        if (!(selfObj instanceof Player self)) {
            return box;
        }
        var playerId = self.getUUID();
        if (box == null) {
            return null;
        }

        boolean targetYsmModel = strinova$isTargetYsmModel(self);

        double heightScale = strinova$getModelHeightScale(self);
        if (heightScale != 1.0D) {
            box = strinova$scaleBoxHeight(box, heightScale);
        }

        if (WaPaperState.isPaper(playerId)) {
            double sizeX = box.getXsize();
            double sizeZ = box.getZsize();
            if (sizeX <= 0.0D || sizeZ <= 0.0D) {
                return box;
            }

            boolean wall = WaPaperState.isWall(playerId);
            double finalSizeX;
            double finalSizeZ;

            double factor = 0.06D;
            double wide = Math.max(sizeX, sizeZ);
            double thin = wide * factor;

            if (wall) {
                WaPaperState.WallPlane plane = WaPaperState.getWallPlane(playerId);
                boolean thinX = plane != null && plane.axisX;
                finalSizeX = thinX ? thin : wide;
                finalSizeZ = thinX ? wide : thin;
            } else {
                // 平滑旋转：弦化是一块随视角转的薄板，但 MC 碰撞箱只能轴对齐，
                // 这里用旋转矩形的外接 AABB（|cos|/|sin| 投影）代替 90° 跳变，
                // 视角连续转动时 F3+B 框也会连续变化。
                double yawRad = Math.toRadians(self.getYRot());
                double absCos = Math.abs(Math.cos(yawRad));
                double absSin = Math.abs(Math.sin(yawRad));
                finalSizeX = absCos * wide + absSin * thin;
                finalSizeZ = absSin * wide + absCos * thin;
            }

            double centerX = (box.minX + box.maxX) * 0.5D;
            double centerZ = (box.minZ + box.maxZ) * 0.5D;
            double minY = box.minY;
            double maxY = box.maxY + (targetYsmModel ? 1.0D : 0.0D);

            double halfX = finalSizeX * 0.5D;
            double halfZ = finalSizeZ * 0.5D;

            StrinovaCollisionBoxTuning.Tuning syncTuning = StrinovaCollisionBoxTuning.getSync(playerId);
            if (syncTuning.offsetY() != 0.0D || syncTuning.sizeY() != 0.0D) {
                double tunedMinY = minY + Math.min(0.0D, syncTuning.offsetY());
                double tunedHeight = Math.max(0.05D, (maxY - minY) + syncTuning.sizeY());
                minY = tunedMinY;
                maxY = tunedMinY + tunedHeight;
            }

            return new AABB(
                    centerX - halfX, minY, centerZ - halfZ,
                    centerX + halfX, maxY, centerZ + halfZ
            );
        }

        if (targetYsmModel && self.onGround()) {
            box = new AABB(box.minX, box.minY, box.minZ, box.maxX, box.maxY + 1.0D, box.maxZ);
        }

        if (WaPaperState.isFly(playerId)) {

            double sizeX = box.getXsize();
            double sizeY = box.getYsize();
            double sizeZ = box.getZsize();
            if (sizeX <= 0.0D || sizeY <= 0.0D || sizeZ <= 0.0D) {
                return box;
            }

            float yawDeg = self.getYRot();
            double yawRad = Math.toRadians(yawDeg);
            double centerX = (box.minX + box.maxX) * 0.5D;
            double centerZ = (box.minZ + box.maxZ) * 0.5D;
            EntityDimensions standing = self.getDimensions(Pose.STANDING);
            double standingHeight = Math.max(sizeY, standing.height * heightScale);
            double standingWidth = Math.max(Math.max(sizeX, sizeZ), standing.width);

            double length = standingHeight;
            double factor = 0.2D;
            double height = Math.max(0.02D, standingWidth * factor);
            double bodyWidth = standingWidth;

            double longHalf = Math.max(0.25D, length * 0.5D);
            double shortHalf = Math.max(0.05D, bodyWidth * 0.5D);

            // 平滑旋转：飘飞是“长轴沿视线方向”的扁平盒，用旋转矩形外接 AABB 连续变化，
            // 斜着飞时不再按 90° 轴对齐跳变。
            double absCos = Math.abs(Math.cos(yawRad));
            double absSin = Math.abs(Math.sin(yawRad));

            StrinovaCollisionBoxTuning.Tuning flyTuning = StrinovaCollisionBoxTuning.getFly(playerId);
            centerX += flyTuning.offsetX();
            centerZ += flyTuning.offsetZ();

            // long 轴沿 forward=(-sin, cos)，short 轴沿 right=(cos, sin)
            double baseHalfX = absSin * longHalf + absCos * shortHalf;
            double baseHalfZ = absCos * longHalf + absSin * shortHalf;

            double halfX = Math.max(0.05D, baseHalfX + flyTuning.sizeX() * 0.5D);
            double halfZ = Math.max(0.05D, baseHalfZ + flyTuning.sizeZ() * 0.5D);
            double finalHeight = Math.max(0.02D, height + flyTuning.sizeY());
            double minY = box.minY + flyTuning.offsetY();
            double maxY = minY + finalHeight;

            return new AABB(
                    centerX - halfX, minY, centerZ - halfZ,
                    centerX + halfX, maxY, centerZ + halfZ
            );
        }

        double sizeX = box.getXsize();
        double sizeZ = box.getZsize();
        if (sizeX <= 0.0D || sizeZ <= 0.0D) {
            return box;
        }

        List<StrinovaCompoundCollision.Part> parts = StrinovaCompoundCollision.getSyncParts(playerId);
        if (parts == null) {

            StrinovaCollisionBoxTuning.Tuning syncTuning = StrinovaCollisionBoxTuning.getSync(playerId);
            double cx = (box.minX + box.maxX) * 0.5D + syncTuning.offsetX();
            double cz = (box.minZ + box.maxZ) * 0.5D + syncTuning.offsetZ();
            double my = box.minY + Math.min(0.0D, syncTuning.offsetY());
            double hx = Math.max(0.05D, (box.getXsize() * 0.5D) + syncTuning.sizeX() * 0.5D);
            double hz = Math.max(0.05D, (box.getZsize() * 0.5D) + syncTuning.sizeZ() * 0.5D);
            double mxy = my + Math.max(0.05D, box.getYsize() + syncTuning.sizeY());
            return new AABB(cx - hx, my, cz - hz, cx + hx, mxy, cz + hz);
        }

        {
            double ex = (box.minX + box.maxX) * 0.5D;
            double ey = box.minY;
            double ez = (box.minZ + box.maxZ) * 0.5D;
            parts = StrinovaCompoundCollision.applyCrouchScale(parts, self);
            AABB compound = StrinovaCompoundCollision.unionAABBYaw(parts, ex, ey, ez, (float) Math.toRadians(self.getYRot()));
            if (targetYsmModel && self.onGround()) {
                compound = new AABB(compound.minX, compound.minY, compound.minZ,
                        compound.maxX, compound.maxY + 1.0D, compound.maxZ);
            }

            StrinovaCollisionBoxTuning.Tuning syncTuning = StrinovaCollisionBoxTuning.getSync(playerId);
            if (syncTuning.offsetX() != 0.0D || syncTuning.offsetY() != 0.0D || syncTuning.offsetZ() != 0.0D
                    || syncTuning.sizeX() != 0.0D || syncTuning.sizeY() != 0.0D || syncTuning.sizeZ() != 0.0D) {
                double cx = (compound.minX + compound.maxX) * 0.5D + syncTuning.offsetX();
                double cz = (compound.minZ + compound.maxZ) * 0.5D + syncTuning.offsetZ();
                double my = compound.minY + Math.min(0.0D, syncTuning.offsetY());
                double hx = Math.max(0.05D, (compound.getXsize() * 0.5D) + syncTuning.sizeX() * 0.5D);
                double hz = Math.max(0.05D, (compound.getZsize() * 0.5D) + syncTuning.sizeZ() * 0.5D);
                double mxy = my + Math.max(0.05D, compound.getYsize() + syncTuning.sizeY());
                compound = new AABB(cx - hx, my, cz - hz, cx + hx, mxy, cz + hz);
            }
            return compound;
        }
    }

    // 判断是否需要调整飘飞状态下的眼睛高度
    @Unique
    private static boolean strinova$shouldAdjustFlyEye(Object selfObj) {
        if (!(selfObj instanceof Player player)) {
            return false;
        }
        if (STRINOVA_DISABLE_FLY_EYE_HOOK.get().booleanValue()) {
            return false;
        }
        return WaPaperState.isFly(player.getUUID())
                || StrinovaCollisionPreviewFlyContext.isPreviewFly(player.getUUID());
    }

    // 计算飘飞状态下的眼睛 Y 坐标
    @Unique
    private static double strinova$getFlyEyeY(Player player) {
        AABB box = player.getBoundingBox();
        double minY = box.minY;
        double maxY = box.maxY;
        if (!Double.isFinite(minY) || !Double.isFinite(maxY) || maxY < minY) {
            return player.getY() + STRINOVA_VANILLA_STANDING_EYE_HEIGHT;
        }
        return (minY + maxY) * 0.5D + 0.02D;
    }

    // 注入 getEyeY()：飘飞时返回自定义眼睛高度
    @Inject(method = "getEyeY()D", at = @At("HEAD"), cancellable = true, require = 0)
    private void strinova$flyEyeY(CallbackInfoReturnable<Double> cir) {
        Object selfObj = this;
        if (!strinova$shouldAdjustFlyEye(selfObj)) {
            return;
        }
        Player player = (Player) selfObj;
        cir.setReturnValue(strinova$getFlyEyeY(player));
    }

    // 注入 getEyePosition()：飘飞时返回自定义眼睛位置
    @Inject(method = "getEyePosition()Lnet/minecraft/world/phys/Vec3;", at = @At("HEAD"), cancellable = true, require = 0)
    private void strinova$flyEyePosition(CallbackInfoReturnable<Vec3> cir) {
        Object selfObj = this;
        if (!strinova$shouldAdjustFlyEye(selfObj)) {
            return;
        }
        Player player = (Player) selfObj;
        double y = strinova$getFlyEyeY(player);
        cir.setReturnValue(new Vec3(player.getX(), y, player.getZ()));
    }

    // 注入 getEyePosition(float)：飘飞时返回自定义眼睛位置
    @Inject(method = "getEyePosition(F)Lnet/minecraft/world/phys/Vec3;", at = @At("HEAD"), cancellable = true, require = 0)
    private void strinova$flyEyePosition(float partialTick, CallbackInfoReturnable<Vec3> cir) {
        Object selfObj = this;
        if (!strinova$shouldAdjustFlyEye(selfObj)) {
            return;
        }
        Player player = (Player) selfObj;
        double y = strinova$getFlyEyeY(player);
        cir.setReturnValue(new Vec3(player.getX(), y, player.getZ()));
    }

    // 注入 getEyeHeight()：飘飞时返回自定义眼睛高度
    @Inject(method = "getEyeHeight()F", at = @At("HEAD"), cancellable = true, require = 0)
    private void strinova$flyEyeHeight(CallbackInfoReturnable<Float> cir) {
        Object selfObj = this;
        if (!strinova$shouldAdjustFlyEye(selfObj)) {
            return;
        }
        Player player = (Player) selfObj;
        float eyeHeight = (float) (strinova$getFlyEyeY(player) - player.getY());
        cir.setReturnValue(Math.max(0.0F, eyeHeight));
    }

    // 注入 getEyeHeight(Pose)：飘飞时返回自定义眼睛高度
    @Inject(method = "getEyeHeight(Lnet/minecraft/world/entity/Pose;)F", at = @At("HEAD"), cancellable = true, require = 0)
    private void strinova$flyEyeHeight(Pose pose, CallbackInfoReturnable<Float> cir) {
        Object selfObj = this;
        if (!strinova$shouldAdjustFlyEye(selfObj)) {
            return;
        }
        Player player = (Player) selfObj;
        float eyeHeight = (float) (strinova$getFlyEyeY(player) - player.getY());
        cir.setReturnValue(Math.max(0.0F, eyeHeight));
    }

    // 注入 getEyeHeight(Pose, EntityDimensions)：飘飞时返回自定义眼睛高度
    @Inject(method = "getEyeHeight(Lnet/minecraft/world/entity/Pose;Lnet/minecraft/world/entity/EntityDimensions;)F", at = @At("HEAD"), cancellable = true, require = 0)
    private void strinova$flyEyeHeight(Pose pose, EntityDimensions dims, CallbackInfoReturnable<Float> cir) {
        Object selfObj = this;
        if (!strinova$shouldAdjustFlyEye(selfObj)) {
            return;
        }
        Player player = (Player) selfObj;
        float eyeHeight = (float) (strinova$getFlyEyeY(player) - player.getY());
        cir.setReturnValue(Math.max(0.0F, eyeHeight));
    }
}