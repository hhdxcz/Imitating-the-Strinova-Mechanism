package com.hhdxcz.strinova.net;

import com.hhdxcz.strinova.StrinovaMod;
import com.hhdxcz.strinova.client.hud.StrinovaHudMockData;
import com.hhdxcz.strinova.client.hud.StrinovaHudState;
import com.hhdxcz.strinova.client.hud.StrinovaMatchState;
import com.hhdxcz.strinova.client.hud.StrinovaScoreboardState;
import com.hhdxcz.strinova.collision.StrinovaCollisionBoxTuning;
import com.hhdxcz.strinova.collision.StrinovaCompoundCollision;
import com.hhdxcz.strinova.gameplay.StrinovaAirJumpClientState;
import com.hhdxcz.strinova.gameplay.StrinovaCombatManager;
import com.hhdxcz.strinova.gameplay.StrinovaDoubleJump;
import com.hhdxcz.strinova.gameplay.StrinovaFlyRuntime;
import com.hhdxcz.strinova.gameplay.StrinovaMatchManager;
import com.hhdxcz.strinova.gameplay.StrinovaPlayerProfile;
import com.hhdxcz.strinova.gameplay.StrinovaBombSite;
import com.hhdxcz.strinova.client.hud.StrinovaBombSiteState;
import com.hhdxcz.strinova.gameplay.StrinovaSkillManager;
import com.hhdxcz.strinova.gameplay.StrinovaGrowthEffects;
import com.hhdxcz.strinova.paper.WaPaperState;
import com.hhdxcz.strinova.paper.StrinovaWallBlacklist;
import dev.architectury.event.events.common.LifecycleEvent;
import dev.architectury.event.events.common.PlayerEvent;
import dev.architectury.networking.NetworkManager;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

// 网络通信管理器：注册 C2S/S2C 数据包，处理客户端与服务端之间的状态同步⁠​‌​​​‍​‌​​‍​​​‍‍‌‍​​‌‍‌‌​‌‌‌‌‌​‍​‌‌‍​‍‍‍‍​​​‌‍‌‍​​‌‌‌​‌​​​‍‌​‍‍​‍​​​‌‌‌‌‌​​​‌‍​​​​​‍​‌‌‌‌‍​‌‌​‌‌​‍‌‌​‍​‌‍‍​‌​​​​‍​​​​‌​​​‌‍‌‍​​‌​​​‌⁡
public final class StrinovaNetwork {

    // 客户端到服务端数据包标识
    public static final ResourceLocation C2S_DOUBLE_JUMP = new ResourceLocation(StrinovaMod.MOD_ID, "c2s_double_jump");
    public static final ResourceLocation C2S_SET_WALL = new ResourceLocation(StrinovaMod.MOD_ID, "c2s_set_wall");
    public static final ResourceLocation C2S_SET_PAPER = new ResourceLocation(StrinovaMod.MOD_ID, "c2s_set_paper");
    public static final ResourceLocation C2S_SET_FLY = new ResourceLocation(StrinovaMod.MOD_ID, "c2s_set_fly");
    public static final ResourceLocation C2S_IMPORT_WALL_BLACKLIST = new ResourceLocation(StrinovaMod.MOD_ID, "c2s_import_wall_blacklist");
    public static final ResourceLocation C2S_COLLISION_CONFIG = new ResourceLocation(StrinovaMod.MOD_ID, "c2s_collision_config");
    public static final ResourceLocation C2S_PROFILE = new ResourceLocation(StrinovaMod.MOD_ID, "c2s_profile");
    /** 客户端请求释放技能（slot：0=Q 1=X 2=C）。 */
    public static final ResourceLocation C2S_CAST_SKILL = new ResourceLocation(StrinovaMod.MOD_ID, "c2s_cast_skill");
    /** 客户端请求选角（服务端权威校验后生效/挂起）。 */
    public static final ResourceLocation C2S_SELECT_AGENT = new ResourceLocation(StrinovaMod.MOD_ID, "c2s_select_agent");

    // 服务端到客户端数据包标识
    public static final ResourceLocation S2C_WALL_SYNC = new ResourceLocation(StrinovaMod.MOD_ID, "s2c_wall_sync");
    public static final ResourceLocation S2C_PAPER_SYNC = new ResourceLocation(StrinovaMod.MOD_ID, "s2c_paper_sync");
    public static final ResourceLocation S2C_FLY_SYNC = new ResourceLocation(StrinovaMod.MOD_ID, "s2c_fly_sync");
    public static final ResourceLocation S2C_AIR_JUMP_SYNC = new ResourceLocation(StrinovaMod.MOD_ID, "s2c_air_jump_sync");
    public static final ResourceLocation S2C_WALL_BLACKLIST_SYNC = new ResourceLocation(StrinovaMod.MOD_ID, "s2c_wall_blacklist_sync");
    public static final ResourceLocation S2C_COLLISION_CONFIG = new ResourceLocation(StrinovaMod.MOD_ID, "s2c_collision_config");
    public static final ResourceLocation S2C_MOD_ENABLED = new ResourceLocation(StrinovaMod.MOD_ID, "s2c_mod_enabled");
    public static final ResourceLocation S2C_MATCH_STATE = new ResourceLocation(StrinovaMod.MOD_ID, "s2c_match_state");
    /** 服务端下发技能冷却/绝招点（HUD 技能栏）。 */
    public static final ResourceLocation S2C_SKILL_STATE = new ResourceLocation(StrinovaMod.MOD_ID, "s2c_skill_state");
    /** 服务端选角结果：agentId + applied（立即生效）/ pending（下回合生效）。 */
    public static final ResourceLocation S2C_SELECT_AGENT_RESULT = new ResourceLocation(StrinovaMod.MOD_ID, "s2c_select_agent_result");
    /** 服务端下发包点区域列表（圆形/矩形），客户端用于世界高亮框。 */
    public static final ResourceLocation S2C_BOMB_SITES = new ResourceLocation(StrinovaMod.MOD_ID, "s2c_bomb_sites");

    /**
     * 客户端/服务端网络协议版本：任何数据包字段增删都要 +1。
     * 客户端与服务端不一致时会在聊天栏提示，避免"旧版本 jar 静默错乱"。
     */
    public static final int PROTOCOL_VERSION = 6;

    // 对局状态广播节流（服务端）：500ms 一次，避免每 tick 发包
    private static long strinova$lastMatchBroadcastMs;
    private static boolean strinova$lastMatchBroadcastActive;

    // 碰撞配置同步字段上限，防止恶意客户端发送超大包
    private static final int MAX_COLLISION_PARTS = 64;
    private static final int MAX_PART_NAME_LENGTH = 64;
    // 单个对局状态包最多携带的伤害事件数（防止一次包体过大；伤害数字只需最近几发）
    private static final int MAX_DAMAGE_EVENTS_PER_PACKET = 64;
    // 伤害事件最大年龄：超过 2 秒的命中不再推送（避免对局开始/上一局残留事件弹旧飘字）
    private static final long MAX_DAMAGE_EVENT_AGE_MS = 2000L;

    // 一个玩家的完整碰撞配置：碰撞类型、分体部件、两套微调参数
    private record CollisionConfig(
            StrinovaCompoundCollision.CollisionType type,
            List<StrinovaCompoundCollision.Part> syncParts,
            List<StrinovaCompoundCollision.Part> flyParts,
            StrinovaCollisionBoxTuning.Tuning syncTuning,
            StrinovaCollisionBoxTuning.Tuning flyTuning
    ) {
    }

    // 伤害数字载荷（网络层用；时间戳由客户端 HUD 收到时生成）
    private record DamageNumberPayload(float amount, boolean headshot, boolean mitigated) {
    }

    private StrinovaNetwork() {
    }

    // 初始化服务端网络接收器
    public static void init() {
        // 接收二段跳请求
        NetworkManager.registerReceiver(NetworkManager.Side.C2S, C2S_DOUBLE_JUMP, (buf, context) -> {
            var p = context.getPlayer();
            if (!(p instanceof ServerPlayer player)) {
                return;
            }
            if (!StrinovaMod.isEnabled()) return;
            context.queue(() -> StrinovaDoubleJump.tryApply(player));
        });

        // 接收贴墙状态更新
        NetworkManager.registerReceiver(NetworkManager.Side.C2S, C2S_SET_WALL, (buf, context) -> {
            var p = context.getPlayer();
            if (!(p instanceof ServerPlayer player)) {
                return;
            }
            if (!StrinovaMod.isEnabled()) return;
            boolean wall = buf.readBoolean();
            boolean ignoredAxisX;
            double ignoredValue;
            double ignoredAnchorY;
            if (wall) {
                ignoredAxisX = buf.readBoolean();
                ignoredValue = buf.readDouble();
                ignoredAnchorY = buf.readDouble();
            }

            context.queue(() -> {
                UUID playerId = player.getUUID();
                MinecraftServer server = player.getServer();
                if (server == null) {
                    return;
                }

                Direction dir = player.getDirection();
                boolean canWall = wall
                        && !player.isInWater()
                        && !player.isInLava()
                        && dir.getAxis().isHorizontal()
                        && hasSolidWallInFront(player, dir);
                if (canWall) {
                    boolean axisX = dir.getAxis() == Direction.Axis.X;
                    Double valueObj = computeWallPlaneValue(player, dir);
                    if (valueObj == null) {
                        boolean wasWall = WaPaperState.isWall(playerId);
                        boolean wasCtrlPaper = WaPaperState.isCtrlPaper(playerId);
                        WaPaperState.setWall(playerId, false);
                        if (wasCtrlPaper) {
                            WaPaperState.setPaper(playerId, false);
                        }
                        if (wasWall || wasCtrlPaper) {
                            player.refreshDimensions();
                        }
                        broadcastWall(server, playerId, false, false, 0.0D, 0.0D);
                        if (wasCtrlPaper) {
                            broadcastPaper(server, playerId, false);
                        }
                        return;
                    }
                    double value = valueObj.doubleValue();
                    double anchorY = player.getY();
                    boolean keepLess = axisX ? player.getX() < value : player.getZ() < value;

                    if (WaPaperState.isFly(playerId)) {
                        WaPaperState.setFly(playerId, false);
                        player.refreshDimensions();
                        player.move(MoverType.SELF, new Vec3(0.0D, -StrinovaCollisionBoxTuning.getFlyWorldYOffset(), 0.0D));
                        broadcastFly(server, playerId, false);
                    }
                    WaPaperState.setWall(playerId, true);
                    WaPaperState.setWallPlane(playerId, axisX, value);
                    WaPaperState.setWallAnchorY(playerId, anchorY);
                    WaPaperState.setWallKeepLess(playerId, keepLess);
                    broadcastWall(server, playerId, true, axisX, value, anchorY);
                } else {
                    boolean wasWall = WaPaperState.isWall(playerId);
                    boolean wasCtrlPaper = WaPaperState.isCtrlPaper(playerId);
                    WaPaperState.setWall(playerId, false);
                    if (wasCtrlPaper) {
                        WaPaperState.setPaper(playerId, false);
                    }
                    if (wasWall || wasCtrlPaper) {
                        player.refreshDimensions();
                    }
                    broadcastWall(server, playerId, false, false, 0.0D, 0.0D);
                    if (wasCtrlPaper) {
                        broadcastPaper(server, playerId, false);
                    }
                }
            });
        });

        // 接收弦化状态更新
        NetworkManager.registerReceiver(NetworkManager.Side.C2S, C2S_SET_PAPER, (buf, context) -> {
            var p = context.getPlayer();
            if (!(p instanceof ServerPlayer player)) {
                return;
            }
            if (!StrinovaMod.isEnabled()) return;
            boolean ctrlPaper = buf.readBoolean();

            context.queue(() -> {
                UUID playerId = player.getUUID();
                MinecraftServer server = player.getServer();
                if (server == null) {
                    return;
                }
                if (WaPaperState.isWall(playerId)) {
                    return;
                }
                boolean canPaper = ctrlPaper
                        && !player.isInWater()
                        && !player.isInLava();
                boolean finalPaper = ctrlPaper && canPaper;
                WaPaperState.setPaper(playerId, finalPaper);
                player.refreshDimensions();
                StrinovaGrowthEffects.updateStringMoveSpeed(player, finalPaper);
                broadcastPaper(server, playerId, finalPaper);
            });
        });

        // 接收飘飞状态更新
        NetworkManager.registerReceiver(NetworkManager.Side.C2S, C2S_SET_FLY, (buf, context) -> {
            var p = context.getPlayer();
            if (!(p instanceof ServerPlayer player)) {
                return;
            }
            if (!StrinovaMod.isEnabled()) return;
            boolean fly = buf.readBoolean();

            context.queue(() -> {
                UUID playerId = player.getUUID();
                MinecraftServer server = player.getServer();
                if (server == null) {
                    return;
                }

                boolean prevFly = WaPaperState.isFly(playerId);
                boolean canFly = fly
                        && !player.isInWater()
                        && !player.isInLava()
                        && !player.onGround()
                        && !player.isPassenger()
                        && !WaPaperState.isWall(playerId)
                        && !StrinovaFlyRuntime.hasUsed(playerId);
                boolean finalFly = fly && canFly;
                WaPaperState.setFly(playerId, finalFly);
                if (finalFly) {
                    StrinovaFlyRuntime.markUsed(playerId);
                } else if (prevFly) {
                    StrinovaFlyRuntime.reset(playerId);
                }
                player.refreshDimensions();
                if (prevFly != finalFly) {
                    double dy = finalFly ? StrinovaCollisionBoxTuning.getFlyWorldYOffset() : -StrinovaCollisionBoxTuning.getFlyWorldYOffset();
                    if (Math.abs(dy) > 1.0E-4D) {
                        player.move(MoverType.SELF, new Vec3(0.0D, dy, 0.0D));
                    }
                }
                broadcastFly(server, playerId, finalFly);
            });
        });

        // 接收导入贴墙黑名单请求
        NetworkManager.registerReceiver(NetworkManager.Side.C2S, C2S_IMPORT_WALL_BLACKLIST, (buf, context) -> {
            var p = context.getPlayer();
            if (!(p instanceof ServerPlayer player)) {
                return;
            }
            String code = buf.readUtf();
            context.queue(() -> {
                MinecraftServer server = player.getServer();
                if (server == null) {
                    return;
                }
                if (!player.hasPermissions(2)) {
                    StrinovaMod.LOGGER.warn("Import wall blacklist rejected: {} lacks permission", player.getName().getString());
                    return;
                }
                try {
                    java.util.List<ResourceLocation> ids = StrinovaWallBlacklist.decodeShareCode(code);
                    if (ids == null) {
                        StrinovaMod.LOGGER.warn("Rejected invalid wall blacklist share code from {}",
                                player.getName().getString());
                        return;
                    }
                    int count = StrinovaWallBlacklist.get(server).replace(ids);
                    StrinovaNetwork.broadcastBlacklist(server);
                    StrinovaMod.LOGGER.info("Imported wall blacklist: {} blocks (code {} chars)", count, code.length());
                } catch (Exception e) {
                    StrinovaMod.LOGGER.error("Failed to import wall blacklist", e);
                }
            });
        });

        // 接收客户端提交的完整碰撞配置（碰撞类型 + 分体部件 + 两套微调参数）
        // 服务端规范化后写入权威状态，再广播给所有客户端，保证联机时判定与显示一致
        NetworkManager.registerReceiver(NetworkManager.Side.C2S, C2S_COLLISION_CONFIG, (buf, context) -> {
            var p = context.getPlayer();
            if (!(p instanceof ServerPlayer player)) {
                return;
            }
            if (!StrinovaMod.isEnabled()) return;
            CollisionConfig config;
            try {
                config = readCollisionConfig(buf);
            } catch (RuntimeException e) {
                StrinovaMod.LOGGER.warn("Rejected invalid collision config from {}: {}",
                        player.getName().getString(), e.getMessage());
                return;
            }
            context.queue(() -> {
                MinecraftServer server = player.getServer();
                if (server == null) {
                    return;
                }
                UUID playerId = player.getUUID();
                applyCollisionConfig(playerId, config);
                player.refreshDimensions();
                broadcastCollisionConfig(server, playerId);
            });
        });

        // 接收客户端上报的选角 / 成长等级（服务端校验角色 id、clamp 成长等级，不信任客户端）
        NetworkManager.registerReceiver(NetworkManager.Side.C2S, C2S_PROFILE, (buf, context) -> {
            var p = context.getPlayer();
            if (!(p instanceof ServerPlayer player)) {
                return;
            }
            String reportedAgentId;
            int reportedGrowthLevel;
            int reportedWeaponPoints;
            int reportedSkillPoints;
            int reportedDefensePoints;
            int reportedAwakeningMask;
            int reportedGrowthChoices = 0;
            try {
                reportedAgentId = buf.readUtf(64);
                reportedGrowthLevel = buf.readInt();
                reportedWeaponPoints = buf.readInt();
                reportedSkillPoints = buf.readInt();
                reportedDefensePoints = buf.readInt();
                reportedAwakeningMask = buf.readInt();
                if (buf.readableBytes() >= 4) {
                    reportedGrowthChoices = buf.readInt();
                }
            } catch (RuntimeException e) {
                // 超长 / 截断的恶意包：丢弃，不写档案
                StrinovaMod.LOGGER.warn("Rejected invalid profile payload from {}: {}",
                        player.getName().getString(), e.getMessage());
                return;
            }
            final String agentId = reportedAgentId == null ? "" : reportedAgentId;
            final int growthLevel = reportedGrowthLevel;
            final int weaponPoints = reportedWeaponPoints;
            final int skillPoints = reportedSkillPoints;
            final int defensePoints = reportedDefensePoints;
            final int awakeningMask = reportedAwakeningMask & 0x7;
            final int growthChoices = reportedGrowthChoices & 0xFFFF;
            context.queue(() -> {
                // 服务端权威：对局中客户端 profile 的角色字段不能绕过选角/换人流程
                String effectiveAgentId = StrinovaMatchManager.authoritativeAgentId(player.getUUID(), agentId);
                if (!effectiveAgentId.equals(agentId)) {
                    sendSelectAgentResult(player, effectiveAgentId, true, false);
                }
                if (!StrinovaPlayerProfile.set(player.getUUID(), effectiveAgentId, growthLevel,
                        weaponPoints, skillPoints, defensePoints, awakeningMask, growthChoices)) {
                    StrinovaMod.LOGGER.warn("Rejected unknown agent id '{}' reported by {}",
                            agentId, player.getName().getString());
                } else {
                    // 成长网络变化后立即刷新弦化移速（若当前处于弦化状态）
                    StrinovaGrowthEffects.updateStringMoveSpeed(player, WaPaperState.isPaper(player.getUUID()));
                }
            });
        });

        // 释放技能请求（Q/X/C）：服务端校验角色/冷却/绝招点后结算
        NetworkManager.registerReceiver(NetworkManager.Side.C2S, C2S_CAST_SKILL, (buf, context) -> {
            var p = context.getPlayer();
            if (!(p instanceof ServerPlayer player)) {
                return;
            }
            if (!StrinovaMod.isEnabled()) {
                return;
            }
            int slot = buf.readInt();
            context.queue(() -> StrinovaSkillManager.cast(player, slot));
        });

        // 选角请求：服务端校验角色/阶段，选角阶段立即生效，其它阶段挂起到下一回合
        NetworkManager.registerReceiver(NetworkManager.Side.C2S, C2S_SELECT_AGENT, (buf, context) -> {
            var p = context.getPlayer();
            if (!(p instanceof ServerPlayer player)) {
                return;
            }
            if (!StrinovaMod.isEnabled()) {
                return;
            }
            String agentId;
            try {
                agentId = buf.readUtf(64);
            } catch (RuntimeException exception) {
                return;
            }
            context.queue(() -> StrinovaMatchManager.requestAgent(player, agentId));
        });

        // 玩家加入时补发当前包点区域（在世界里画高亮框用）
        PlayerEvent.PLAYER_JOIN.register(player -> sendBombSites(player));

        // 玩家退出时清理其档案；服务器停止时整体清空（避免同一 JVM 切换存档后残留旧档案）
        PlayerEvent.PLAYER_QUIT.register(player -> {
            if (player != null) {
                StrinovaPlayerProfile.remove(player.getUUID());
            }
        });
        LifecycleEvent.SERVER_STOPPING.register(server -> {
            StrinovaPlayerProfile.removeAll();
            // 对局/战斗状态是静态字段：服务端停止时不清会漏到下一个存档（单机切世界尤其明显）
            StrinovaMatchManager.stop(server);
            StrinovaCombatManager.clearAll();
        });
        LifecycleEvent.SERVER_STARTED.register(server -> {
            // 同一 JVM 启动新服务端时也做一次兜底清理
            StrinovaMatchManager.stop(server);
            StrinovaCombatManager.clearAll();
        });
    }

    // 检测玩家前方是否有固体方块（用于贴墙判定）
    private static boolean hasSolidWallInFront(ServerPlayer player, Direction dir) {
        if (player == null || dir == null || !dir.getAxis().isHorizontal()) {
            return false;
        }
        Level level = player.level();
        if (level == null) {
            return false;
        }

        BlockPos base = BlockPos.containing(player.getX(), player.getY() + 0.5D, player.getZ());
        BlockPos front = base.relative(dir);
        return isSolid(level, front) || isSolid(level, front.above());
    }

    // 判断方块是否为固体（非空气且有碰撞形状）
    private static boolean isSolid(Level level, BlockPos pos) {
        if (level == null || pos == null) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        if (state.isAir()) {
            return false;
        }
        return !state.getCollisionShape(level, pos).isEmpty();
    }

    // 计算贴墙平面的坐标值
    private static Double computeWallPlaneValue(ServerPlayer player, Direction dir) {
        if (player == null || dir == null || !dir.getAxis().isHorizontal()) {
            return null;
        }
        Level level = player.level();
        if (level == null) {
            return null;
        }
        BlockPos base = player.blockPosition();
        BlockPos front = base.relative(dir);
        Double surface = findNearestSurface(level, front, dir, player.getX(), player.getZ());
        if (surface == null) {
            surface = findNearestSurface(level, front.above(), dir, player.getX(), player.getZ());
        }
        if (surface == null) {
            return null;
        }
        double gap = WaPaperState.WALL_GAP;
        boolean towardPositive = dir == Direction.EAST || dir == Direction.SOUTH;
        return surface + (towardPositive ? gap : -gap);
    }

    // 查找方块在指定方向上最近的碰撞表面
    private static Double findNearestSurface(Level level, BlockPos pos, Direction dir, double playerX, double playerZ) {
        if (level == null || pos == null || dir == null || !dir.getAxis().isHorizontal()) {
            return null;
        }
        if (StrinovaWallBlacklist.isBlocked(level, pos)) {
            return null;
        }
        BlockState state = level.getBlockState(pos);
        if (state.isAir()) {
            return null;
        }
        VoxelShape shape = state.getCollisionShape(level, pos);
        if (shape.isEmpty()) {
            return null;
        }
        double bestDist = Double.POSITIVE_INFINITY;
        double bestSurface = 0.0D;
        for (AABB aabb : shape.toAabbs()) {
            double surface;
            double dist;
            switch (dir) {
                case EAST -> {
                    surface = pos.getX() + aabb.minX;
                    dist = surface - playerX;
                }
                case WEST -> {
                    surface = pos.getX() + aabb.maxX;
                    dist = playerX - surface;
                }
                case SOUTH -> {
                    surface = pos.getZ() + aabb.minZ;
                    dist = surface - playerZ;
                }
                case NORTH -> {
                    surface = pos.getZ() + aabb.maxZ;
                    dist = playerZ - surface;
                }
                default -> {
                    continue;
                }
            }
            if (dist < -1.0E-6D) {
                continue;
            }
            if (dist < bestDist) {
                bestDist = dist;
                bestSurface = surface;
            }
        }
        if (bestDist == Double.POSITIVE_INFINITY) {
            return null;
        }
        return bestSurface;
    }

    // 初始化客户端网络接收器
    public static void initClient() {
        // 接收贴墙状态同步
        NetworkManager.registerReceiver(NetworkManager.Side.S2C, S2C_WALL_SYNC, (buf, context) -> {
            UUID playerId = buf.readUUID();
            boolean wall = buf.readBoolean();
            boolean axisX = false;
            double value = 0.0D;
            double anchorY = 0.0D;
            boolean keepLess = false;
            if (wall) {
                axisX = buf.readBoolean();
                value = buf.readDouble();
                anchorY = buf.readDouble();
                keepLess = buf.readBoolean();
            }

            boolean finalAxisX = axisX;
            double finalValue = value;
            double finalAnchorY = anchorY;
            boolean finalKeepLess = keepLess;
            context.queue(() -> {
                WaPaperState.setWall(playerId, wall);
                if (wall) {
                    WaPaperState.setWallPlane(playerId, finalAxisX, finalValue);
                    WaPaperState.setWallAnchorY(playerId, finalAnchorY);
                    // 贴墙侧由服务端权威下发，客户端不再用坐标比较自行推断，避免预测与权威分歧
                    WaPaperState.setWallKeepLess(playerId, finalKeepLess);
                }
            });
        });

        // 接收贴墙黑名单同步
        NetworkManager.registerReceiver(NetworkManager.Side.S2C, S2C_WALL_BLACKLIST_SYNC, (buf, context) -> {
            int size = buf.readVarInt();
            java.util.List<ResourceLocation> list = new java.util.ArrayList<>(size);
            for (int i = 0; i < size; i++) {
                list.add(buf.readResourceLocation());
            }
            context.queue(() -> {
                StrinovaWallBlacklist.updateClient(list);
            });
        });

        // 接收弦化状态同步
        NetworkManager.registerReceiver(NetworkManager.Side.S2C, S2C_PAPER_SYNC, (buf, context) -> {
            UUID playerId = buf.readUUID();
            boolean ctrlPaper = buf.readBoolean();
            context.queue(() -> WaPaperState.setPaper(playerId, ctrlPaper));
        });

        // 接收飘飞状态同步
        NetworkManager.registerReceiver(NetworkManager.Side.S2C, S2C_FLY_SYNC, (buf, context) -> {
            UUID playerId = buf.readUUID();
            boolean fly = buf.readBoolean();
            context.queue(() -> WaPaperState.setFly(playerId, fly));
        });

        // 接收空中段跳次数同步
        NetworkManager.registerReceiver(NetworkManager.Side.S2C, S2C_AIR_JUMP_SYNC, (buf, context) -> {
            UUID playerId = buf.readUUID();
            int extraJumps = buf.readInt();
            context.queue(() -> StrinovaAirJumpClientState.setExtraJumps(playerId, extraJumps));
        });

        // 接收完整碰撞配置同步（碰撞类型 + 分体部件 + 两套微调参数）
        NetworkManager.registerReceiver(NetworkManager.Side.S2C, S2C_COLLISION_CONFIG, (buf, context) -> {
            UUID playerId = buf.readUUID();
            CollisionConfig config;
            try {
                config = readCollisionConfig(buf);
            } catch (RuntimeException e) {
                StrinovaMod.LOGGER.warn("Received invalid collision config for {}: {}", playerId, e.getMessage());
                return;
            }
            context.queue(() -> {
                applyCollisionConfig(playerId, config);
                strinova$tryRefreshClientPlayerDimensions(playerId);
            });
        });

        // 接收模组启用状态同步（服务端权威）+ 协议版本校验
        NetworkManager.registerReceiver(NetworkManager.Side.S2C, S2C_MOD_ENABLED, (buf, context) -> {
            boolean enabled = buf.readBoolean();
            int remoteProtocol = -1;
            try {
                if (buf.readableBytes() >= 4) {
                    remoteProtocol = buf.readInt();
                }
            } catch (Throwable ignored) {
                // 旧版服务端没有协议字段
            }
            if (remoteProtocol != PROTOCOL_VERSION) {
                StrinovaMod.LOGGER.warn("Strinova protocol mismatch: server={} client={}",
                        remoteProtocol, PROTOCOL_VERSION);
            }
            final int remote = remoteProtocol;
            final boolean enabledFlag = enabled;
            context.queue(() -> {
                try {
                    if (remote != PROTOCOL_VERSION) {
                        com.hhdxcz.strinova.client.StrinovaClientNotices.notifyProtocolMismatch(
                                remote, PROTOCOL_VERSION);
                    }
                    if (!enabledFlag) {
                        com.hhdxcz.strinova.client.StrinovaClientNotices.notifyModDisabled();
                    }
                    StrinovaMod.applyRemoteEnabled(enabledFlag);
                } catch (Throwable ignored) {
                }
            });
        });

        // 接收对局状态同步（顶部比分 / TAB 计分板 / 血甲 / 击杀播报的真实数据源）
        NetworkManager.registerReceiver(NetworkManager.Side.S2C, S2C_MATCH_STATE, (buf, context) -> {
            // 手动开启模拟数据时忽略服务端对局包，避免 mock 与真实数据互相覆盖
            if (StrinovaHudMockData.isEnabled()) {
                return;
            }
            boolean active = buf.readBoolean();
            if (!active) {
                context.queue(() -> {
                    StrinovaMatchState.clear();
                    StrinovaScoreboardState.clear();
                    StrinovaHudState.setServerMatchActive(false);
                    StrinovaHudState.clearServerSync();
                });
                return;
            }
            String modeKey = buf.readUtf(128);
            int round = buf.readInt();
            int secondsLeft = buf.readInt();
            int alliesScore = buf.readInt();
            int enemiesScore = buf.readInt();
            String alliesTeamKey = buf.readUtf(128);
            String enemiesTeamKey = buf.readUtf(128);
            // 阶段（选角/预备/战斗/休整/结束）、攻防方、目标回合数、胜者
            int phaseOrdinal = buf.readVarInt();
            boolean alliesAttacking = buf.readBoolean();
            int targetWins = buf.readInt();
            int winner = buf.readVarInt();

            // 回合记录（左侧竖栏「我方/敌方」那几行）
            int resultCount = Math.min(32, Math.max(0, buf.readVarInt()));
            List<StrinovaMatchState.RoundResult> roundResults = new ArrayList<>(resultCount);
            for (int i = 0; i < resultCount; i++) {
                boolean allyWon = buf.readBoolean();
                String reasonKey = buf.readUtf(128);
                roundResults.add(new StrinovaMatchState.RoundResult(allyWon, reasonKey));
            }

            int killCount = Math.min(64, Math.max(0, buf.readVarInt()));
            List<StrinovaHudState.KillFeedEntry> killEvents = new ArrayList<>(killCount);
            long now = StrinovaHudState.now();
            for (int i = 0; i < killCount; i++) {
                String killer = buf.readUtf(64);
                String weapon = buf.readUtf(64);
                String victim = buf.readUtf(64);
                boolean headshot = buf.readBoolean();
                killEvents.add(new StrinovaHudState.KillFeedEntry(killer, weapon, victim, headshot, now));
            }

            int playerCount = Math.min(64, Math.max(0, buf.readVarInt()));
            List<StrinovaScoreboardState.Entry> entries = new ArrayList<>(playerCount);
            UUID localId = strinova$clientPlayerId();
            float selfHealth = -1.0F;
            float selfArmor = 0.0F;
            int selfUltimate = 0;
            int selfUltimateMax = 7;
            for (int i = 0; i < playerCount; i++) {
                UUID playerId = buf.readUUID();
                String name = buf.readUtf(64);
                // 角色名（服务端由 C2S_PROFILE 档案下发；未选角为空串）
                String agentName = buf.readUtf(64);
                boolean ally = buf.readBoolean();
                int kills = buf.readInt();
                int deaths = buf.readInt();
                int assists = buf.readInt();
                float health = buf.readFloat();
                float armor = buf.readFloat();
                int ultimatePoints = buf.readInt();
                int ultimateMax = buf.readInt();
                boolean alive = buf.readBoolean();
                String weaponName = buf.readUtf(64);
                int growthLevel = buf.readInt();
                int damageScore = buf.readInt();
                int skillScore = buf.readInt();
                int assistScore = buf.readInt();
                int ping = buf.readInt();
                int weaponPoints = buf.readInt();
                int skillPoints = buf.readInt();
                int defensePoints = buf.readInt();
                int awakeningMask = buf.readInt();
                boolean self = localId != null && localId.equals(playerId);
                entries.add(new StrinovaScoreboardState.Entry(name, agentName, ally, self,
                        kills, deaths, assists, health, armor,
                        alive ? StrinovaScoreboardState.Status.ALIVE : StrinovaScoreboardState.Status.DEAD,
                        ultimatePoints, Math.max(1, ultimateMax), growthLevel, weaponName,
                        damageScore, skillScore, assistScore, ping,
                        weaponPoints, skillPoints, defensePoints, awakeningMask));
                if (self) {
                    selfHealth = health;
                    selfArmor = armor;
                    selfUltimate = ultimatePoints;
                    selfUltimateMax = Math.max(1, ultimateMax);
                }
            }

            // 伤害数字事件（服务端只发「本地玩家造成的命中」）：在 players 列表之后追加读取
            int damageEventCount = Math.min(MAX_DAMAGE_EVENTS_PER_PACKET, Math.max(0, buf.readVarInt()));
            List<DamageNumberPayload> damageNumbers = new ArrayList<>(damageEventCount);
            for (int i = 0; i < damageEventCount; i++) {
                float amount = buf.readFloat();
                boolean headshot = buf.readBoolean();
                boolean mitigated = buf.readBoolean();
                damageNumbers.add(new DamageNumberPayload(amount, headshot, mitigated));
            }

            float finalSelfHealth = selfHealth;
            float finalSelfArmor = selfArmor;
            int finalSelfUltimate = selfUltimate;
            int finalSelfUltimateMax = selfUltimateMax;
            context.queue(() -> {
                StrinovaMatchState.setActive(true);
                StrinovaMatchState.setModeKey(modeKey);
                StrinovaMatchState.setPhase(StrinovaMatchState.Phase.byOrdinal(phaseOrdinal));
                StrinovaMatchState.setRound(round);
                StrinovaMatchState.setRoundSecondsLeft(secondsLeft);
                StrinovaMatchState.setScores(alliesScore, enemiesScore);
                StrinovaMatchState.setAlliesTeamKey(alliesTeamKey);
                StrinovaMatchState.setEnemiesTeamKey(enemiesTeamKey);
                StrinovaMatchState.setAlliesAttacking(alliesAttacking);
                StrinovaMatchState.setTargetWins(targetWins);
                StrinovaMatchState.setWinner(winner);
                StrinovaMatchState.setRoundResults(roundResults);
                StrinovaScoreboardState.setEntries(entries);
                StrinovaHudState.setServerMatchActive(true);
                if (finalSelfHealth >= 0.0F) {
                    StrinovaHudState.setHealth(finalSelfHealth, 150.0F);
                    StrinovaHudState.setArmor(finalSelfArmor, 80.0F);
                    StrinovaHudState.setUltimate(finalSelfUltimate, finalSelfUltimateMax);
                }
                for (StrinovaHudState.KillFeedEntry event : killEvents) {
                    StrinovaHudState.pushKillFeed(event.killer(), event.weapon(), event.victim(), event.headshot());
                }
                // 伤害数字：飘字时间戳在客户端主线程生成，避免网络线程与渲染线程竞争
                for (DamageNumberPayload number : damageNumbers) {
                    StrinovaHudState.pushDamageNumber(number.amount(), number.headshot(), number.mitigated());
                }
            });
        });

        // 技能冷却/绝招点同步：驱动 HUD 技能栏 Q/X/C
        NetworkManager.registerReceiver(NetworkManager.Side.S2C, S2C_SKILL_STATE, (buf, context) -> {
            float qCooldown = buf.readFloat();
            float cCooldown = buf.readFloat();
            boolean qReady = buf.readBoolean();
            boolean cReady = buf.readBoolean();
            int ultimatePoints = buf.readInt();
            int ultimateMax = buf.readInt();
            context.queue(() -> {
                StrinovaHudState.setSkills(new float[]{qCooldown, 0.0F, cCooldown},
                        new boolean[]{qReady, true, cReady});
                StrinovaHudState.setUltimate(ultimatePoints, ultimateMax);
            });
        });

        // 服务端选角结果：客户端只根据服务端确认结果更新本地配置/挂起状态
        NetworkManager.registerReceiver(NetworkManager.Side.S2C, S2C_SELECT_AGENT_RESULT, (buf, context) -> {
            String agentId;
            boolean applied;
            boolean pending;
            try {
                agentId = buf.readUtf(64);
                applied = buf.readBoolean();
                pending = buf.readBoolean();
            } catch (RuntimeException exception) {
                return;
            }
            context.queue(() -> com.hhdxcz.strinova.client.StrinovaSelectionClient.handleResult(
                    agentId, applied, pending));
        });

        // 包点区域同步：客户端保存后由 StrinovaBombSiteRenderer 在世界里画高亮框
        NetworkManager.registerReceiver(NetworkManager.Side.S2C, S2C_BOMB_SITES, (buf, context) -> {
            int count = Math.min(64, Math.max(0, buf.readVarInt()));
            List<StrinovaBombSite> sites = new ArrayList<>(count);
            try {
                for (int i = 0; i < count; i++) {
                    String name = buf.readUtf(32);
                    ResourceLocation dimensionId = buf.readResourceLocation();
                    Vec3 center = new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
                    int shapeOrdinal = buf.readVarInt();
                    double radius = buf.readDouble();
                    double halfWidth = buf.readDouble();
                    double halfDepth = buf.readDouble();
                    float yaw = buf.readFloat();
                    StrinovaBombSite.Shape shape = shapeOrdinal == 1
                            ? StrinovaBombSite.Shape.RECTANGLE : StrinovaBombSite.Shape.CIRCLE;
                    sites.add(new StrinovaBombSite(name,
                            net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION,
                                    dimensionId), center, shape, radius, halfWidth, halfDepth, yaw));
                }
            } catch (RuntimeException exception) {
                return;
            }
            context.queue(() -> StrinovaBombSiteState.setSites(sites));
        });
    }

    // 刷新客户端本地玩家的碰撞箱尺寸
    private static void strinova$tryRefreshClientPlayerDimensions(UUID playerId) {
        if (playerId == null) {
            return;
        }
        try {
            Class<?> mcClass = Class.forName("net.minecraft.client.Minecraft");
            Object mc = mcClass.getMethod("getInstance").invoke(null);
            if (mc == null) {
                return;
            }
            var playerField = mcClass.getDeclaredField("player");
            playerField.setAccessible(true);
            Object player = playerField.get(mc);
            if (!(player instanceof net.minecraft.world.entity.player.Player p)) {
                return;
            }
            if (!playerId.equals(p.getUUID())) {
                return;
            }
            p.refreshDimensions();
        } catch (Throwable ignored) {
        }
    }

    // 发送二段跳请求到服务端
    public static void sendDoubleJump() {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        NetworkManager.sendToServer(C2S_DOUBLE_JUMP, buf);
    }

    // 发送贴墙状态到服务端
    public static void sendWall(boolean wall, boolean axisX, double value, double anchorY) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeBoolean(wall);
        if (wall) {
            buf.writeBoolean(axisX);
            buf.writeDouble(value);
            buf.writeDouble(anchorY);
        }
        NetworkManager.sendToServer(C2S_SET_WALL, buf);
    }

    // 发送弦化状态到服务端
    public static void sendPaper(boolean ctrlPaper) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeBoolean(ctrlPaper);
        NetworkManager.sendToServer(C2S_SET_PAPER, buf);
    }

    // 发送飘飞状态到服务端
    public static void sendFly(boolean fly) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeBoolean(fly);
        NetworkManager.sendToServer(C2S_SET_FLY, buf);
    }

    // 发送取消贴墙请求到服务端
    public static void sendWallOff() {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeBoolean(false);
        NetworkManager.sendToServer(C2S_SET_WALL, buf);
    }

    // 发送导入贴墙黑名单请求到服务端
    public static void sendImportWallBlacklist(String code) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeUtf(code);
        NetworkManager.sendToServer(C2S_IMPORT_WALL_BLACKLIST, buf);
    }

    // 向所有在线玩家广播贴墙状态
    public static void broadcastWall(MinecraftServer server, UUID playerId, boolean wall, boolean axisX, double value, double anchorY) {
        if (server == null || playerId == null) {
            return;
        }
        for (ServerPlayer target : server.getPlayerList().getPlayers()) {
            sendWallSync(target, playerId, wall, axisX, value, anchorY);
        }
    }

    // 向所有在线玩家广播贴墙黑名单
    public static void broadcastBlacklist(MinecraftServer server) {
        if (server == null) {
            return;
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            sendWallBlacklist(player);
        }
    }

    // 向指定玩家发送当前贴墙黑名单（用于登录时同步，避免客户端黑名单为空）
    public static void sendWallBlacklist(ServerPlayer target) {
        if (target == null) {
            return;
        }
        MinecraftServer server = target.getServer();
        if (server == null) {
            return;
        }
        java.util.List<ResourceLocation> list = StrinovaWallBlacklist.get(server).list();
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeVarInt(list.size());
        for (ResourceLocation id : list) {
            buf.writeResourceLocation(id);
        }
        NetworkManager.sendToPlayer(target, S2C_WALL_BLACKLIST_SYNC, buf);
    }

    // 向指定玩家发送贴墙状态同步包
    public static void sendWallSync(ServerPlayer target, UUID playerId, boolean wall, boolean axisX, double value, double anchorY) {
        if (target == null || playerId == null) {
            return;
        }
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeUUID(playerId);
        buf.writeBoolean(wall);
        if (wall) {
            buf.writeBoolean(axisX);
            buf.writeDouble(value);
            buf.writeDouble(anchorY);
            // 贴墙侧（保留较小坐标侧）由服务端权威决定并同步给所有客户端
            buf.writeBoolean(Boolean.TRUE.equals(WaPaperState.getWallKeepLess(playerId)));
        }
        NetworkManager.sendToPlayer(target, S2C_WALL_SYNC, buf);
    }

    // 向所有在线玩家广播弦化状态
    public static void broadcastPaper(MinecraftServer server, UUID playerId, boolean ctrlPaper) {
        if (server == null || playerId == null) {
            return;
        }
        for (ServerPlayer target : server.getPlayerList().getPlayers()) {
            sendPaperSync(target, playerId, ctrlPaper);
        }
    }

    // 向指定玩家发送弦化状态同步包
    public static void sendPaperSync(ServerPlayer target, UUID playerId, boolean ctrlPaper) {
        if (target == null || playerId == null) {
            return;
        }
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeUUID(playerId);
        buf.writeBoolean(ctrlPaper);
        NetworkManager.sendToPlayer(target, S2C_PAPER_SYNC, buf);
    }

    // 向所有在线玩家广播飘飞状态
    public static void broadcastFly(MinecraftServer server, UUID playerId, boolean fly) {
        if (server == null || playerId == null) {
            return;
        }
        for (ServerPlayer target : server.getPlayerList().getPlayers()) {
            sendFlySync(target, playerId, fly);
        }
    }

    // 向指定玩家发送飘飞状态同步包
    public static void sendFlySync(ServerPlayer target, UUID playerId, boolean fly) {
        if (target == null || playerId == null) {
            return;
        }
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeUUID(playerId);
        buf.writeBoolean(fly);
        NetworkManager.sendToPlayer(target, S2C_FLY_SYNC, buf);
    }

    // 向指定玩家发送空中段跳次数同步包
    public static void sendAirJumpSync(ServerPlayer target, UUID playerId, int extraJumps) {
        if (target == null || playerId == null) {
            return;
        }
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeUUID(playerId);
        buf.writeInt(extraJumps);
        NetworkManager.sendToPlayer(target, S2C_AIR_JUMP_SYNC, buf);
    }

    // 客户端把自己的完整碰撞配置上报给服务端
    public static void sendCollisionConfig(UUID localPlayerId) {
        if (localPlayerId == null) {
            return;
        }
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        writeCollisionConfig(buf, localPlayerId);
        NetworkManager.sendToServer(C2S_COLLISION_CONFIG, buf);
    }

    // 客户端把自己的选角 / 成长等级上报给服务端（服务端会再做校验与 clamp）
    public static void sendProfile(String agentId, int growthLevel,
                                   int weaponPoints, int skillPoints, int defensePoints,
                                   int awakeningMask, int growthChoices) {
        String safeAgentId = agentId == null ? "" : agentId;
        if (safeAgentId.length() > 64) {
            safeAgentId = safeAgentId.substring(0, 64);
        }
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeUtf(safeAgentId, 64);
        buf.writeInt(StrinovaPlayerProfile.clampGrowthLevel(growthLevel));
        buf.writeInt(StrinovaPlayerProfile.clampGrowthPoints(weaponPoints));
        buf.writeInt(StrinovaPlayerProfile.clampGrowthPoints(skillPoints));
        buf.writeInt(StrinovaPlayerProfile.clampGrowthPoints(defensePoints));
        buf.writeInt(awakeningMask & 0x7);
        buf.writeInt(growthChoices & 0xFFFF);
        NetworkManager.sendToServer(C2S_PROFILE, buf);
    }

    /** 客户端：请求释放技能（slot：0=Q 战术 / 1=X 绝招 / 2=C 主动）。 */
    public static void sendCastSkill(int slot) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeInt(slot);
        NetworkManager.sendToServer(C2S_CAST_SKILL, buf);
    }

    /** 客户端：请求选角（服务端校验后回发 S2C_SELECT_AGENT_RESULT）。 */
    public static void sendSelectAgent(String agentId) {
        String safe = agentId == null ? "" : agentId;
        if (safe.length() > 64) {
            safe = safe.substring(0, 64);
        }
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeUtf(safe, 64);
        NetworkManager.sendToServer(C2S_SELECT_AGENT, buf);
    }

    /** 服务端：回发选角结果（applied=已生效；pending=挂起到下一回合）。 */
    public static void sendSelectAgentResult(ServerPlayer target, String agentId,
                                            boolean applied, boolean pending) {
        if (target == null) {
            return;
        }
        String safe = agentId == null ? "" : agentId;
        if (safe.length() > 64) {
            safe = safe.substring(0, 64);
        }
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeUtf(safe, 64);
        buf.writeBoolean(applied);
        buf.writeBoolean(pending);
        NetworkManager.sendToPlayer(target, S2C_SELECT_AGENT_RESULT, buf);
    }

    /** 服务端：下发技能冷却与绝招点（冷却用「剩余秒数 / 30」的 HUD 约定值）。 */
    public static void sendSkillState(ServerPlayer target, float qCooldown, float cCooldown,
                                      boolean qReady, boolean cReady, int ultimatePoints, int ultimateMax) {
        if (target == null) {
            return;
        }
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeFloat(qCooldown);
        buf.writeFloat(cCooldown);
        buf.writeBoolean(qReady);
        buf.writeBoolean(cReady);
        buf.writeInt(ultimatePoints);
        buf.writeInt(ultimateMax);
        NetworkManager.sendToPlayer(target, S2C_SKILL_STATE, buf);
    }

    // 向所有在线玩家广播某玩家的完整碰撞配置
    public static void broadcastCollisionConfig(MinecraftServer server, UUID playerId) {
        if (server == null || playerId == null) {
            return;
        }
        for (ServerPlayer target : server.getPlayerList().getPlayers()) {
            sendCollisionConfig(target, playerId);
        }
    }

    // 向指定玩家发送某玩家的完整碰撞配置
    public static void sendCollisionConfig(ServerPlayer target, UUID playerId) {
        if (target == null || playerId == null) {
            return;
        }
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeUUID(playerId);
        writeCollisionConfig(buf, playerId);
        NetworkManager.sendToPlayer(target, S2C_COLLISION_CONFIG, buf);
    }

    // 向指定玩家发送模组启用状态
    public static void sendModEnabled(ServerPlayer target, boolean enabled) {
        if (target == null) {
            return;
        }
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeBoolean(enabled);
        buf.writeInt(PROTOCOL_VERSION);
        NetworkManager.sendToPlayer(target, S2C_MOD_ENABLED, buf);
    }

    // 向所有在线玩家广播模组启用状态
    public static void broadcastModEnabled(MinecraftServer server, boolean enabled) {
        if (server == null) {
            return;
        }
        for (ServerPlayer target : server.getPlayerList().getPlayers()) {
            sendModEnabled(target, enabled);
        }
    }

    // ==================== 包点区域同步 ====================

    /** 服务端：向所有在线玩家广播当前包点区域。 */
    public static void broadcastBombSites(MinecraftServer server) {
        if (server == null) {
            return;
        }
        for (ServerPlayer target : server.getPlayerList().getPlayers()) {
            sendBombSites(target);
        }
    }

    /** 服务端：向指定玩家发送当前包点区域。 */
    public static void sendBombSites(ServerPlayer target) {
        if (target == null) {
            return;
        }
        List<StrinovaBombSite> sites = StrinovaMatchManager.bombSites();
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeVarInt(sites.size());
        for (StrinovaBombSite site : sites) {
            buf.writeUtf(site.name(), 32);
            buf.writeResourceLocation(site.dimension().location());
            buf.writeDouble(site.center().x);
            buf.writeDouble(site.center().y);
            buf.writeDouble(site.center().z);
            buf.writeVarInt(site.shape().ordinal());
            buf.writeDouble(site.radius());
            buf.writeDouble(site.halfWidth());
            buf.writeDouble(site.halfDepth());
            buf.writeFloat(site.yaw());
        }
        NetworkManager.sendToPlayer(target, S2C_BOMB_SITES, buf);
    }

    // ==================== M1：对局/战斗状态同步 ====================

    /** 服务端：立即强制广播一次对局状态（对局开始/停止时调用，绕过节流）。 */
    public static void forceBroadcastMatchState(MinecraftServer server) {
        strinova$lastMatchBroadcastMs = 0L;
        broadcastMatchState(server);
    }

    /**
     * 服务端：广播对局状态（内部 500ms 节流）。
     * 由平台 server tick 钩子每 tick 调用即可；对局从未激活时不发包，停止时补发一次 inactive。
     */
    public static void broadcastMatchState(MinecraftServer server) {
        if (server == null) {
            return;
        }
        boolean active = StrinovaMatchManager.isActive();
        long now = System.currentTimeMillis();
        if (!active && !strinova$lastMatchBroadcastActive) {
            return;
        }
        long interval = active ? 500L : 200L;
        if (now - strinova$lastMatchBroadcastMs < interval) {
            return;
        }
        strinova$lastMatchBroadcastMs = now;
        strinova$lastMatchBroadcastActive = active;

        if (!active) {
            for (ServerPlayer target : server.getPlayerList().getPlayers()) {
                FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
                buf.writeBoolean(false);
                NetworkManager.sendToPlayer(target, S2C_MATCH_STATE, buf);
            }
            return;
        }

        List<StrinovaCombatManager.KillEvent> kills = StrinovaCombatManager.drainKillEvents();
        for (ServerPlayer target : server.getPlayerList().getPlayers()) {
            sendMatchStateInternal(target, server, kills);
        }
    }

    /** 向指定玩家发送一次对局状态（登录时调用）。 */
    public static void sendMatchState(ServerPlayer target) {
        if (target == null) {
            return;
        }
        MinecraftServer server = target.getServer();
        if (server == null) {
            return;
        }
        sendMatchStateInternal(target, server, List.of());
    }

    private static void sendMatchStateInternal(ServerPlayer target, MinecraftServer server,
                                               List<StrinovaCombatManager.KillEvent> kills) {
        if (target == null || server == null) {
            return;
        }
        // 伤害数字：只把「造成伤害的玩家自己」的命中事件发给他，且对局未激活时不 drain（避免丢事件）
        List<StrinovaCombatManager.DamageEvent> damageEvents = List.of();
        if (StrinovaMatchManager.isActive()) {
            try {
                List<StrinovaCombatManager.DamageEvent> drained =
                        StrinovaCombatManager.drainDamageEvents(target.getUUID());
                if (drained != null && !drained.isEmpty()) {
                    // 只保留最近 2 秒的命中：丢弃对局开始前/上一局残留的旧事件，避免开局弹旧飘字
                    long now = System.currentTimeMillis();
                    List<StrinovaCombatManager.DamageEvent> fresh = new ArrayList<>(drained.size());
                    for (StrinovaCombatManager.DamageEvent event : drained) {
                        if (event == null) {
                            continue;
                        }
                        long age = event.timeMs() <= 0L ? 0L : now - event.timeMs();
                        if (age <= MAX_DAMAGE_EVENT_AGE_MS) {
                            fresh.add(event);
                        }
                    }
                    damageEvents = fresh;
                }
            } catch (Throwable t) {
                StrinovaMod.LOGGER.warn("Failed to drain damage events for {}: {}",
                        target.getUUID(), t.toString());
            }
        }
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        writeMatchState(buf, server, target, kills, damageEvents);
        NetworkManager.sendToPlayer(target, S2C_MATCH_STATE, buf);
    }

    // 写入对局快照：对局信息 + 击杀事件 + 所有在线玩家战斗数据 + 目标玩家本人的伤害数字事件
    // 注意：所有队伍相关字段都按「目标玩家自己的队伍」翻转后再写，保证每个客户端只看到自己的队友/选角内容
    private static void writeMatchState(FriendlyByteBuf buf, MinecraftServer server, ServerPlayer target,
                                        List<StrinovaCombatManager.KillEvent> kills,
                                        List<StrinovaCombatManager.DamageEvent> damageEvents) {
        boolean active = StrinovaMatchManager.isActive();
        buf.writeBoolean(active);
        if (!active) {
            return;
        }
        UUID targetId = target == null ? null : target.getUUID();
        boolean selectPhase = StrinovaMatchManager.phase() == StrinovaMatchManager.Phase.SELECT;
        // 目标玩家在服务端的敌方队伍里 -> 需要把「我方/敌方」整体对调
        boolean flip = StrinovaMatchManager.isEnemy(targetId);
        boolean targetInTeam = flip || StrinovaMatchManager.isAlly(targetId);
        int allyScore = flip ? StrinovaMatchManager.enemiesScore() : StrinovaMatchManager.alliesScore();
        int enemyScore = flip ? StrinovaMatchManager.alliesScore() : StrinovaMatchManager.enemiesScore();
        String allyTeamKey = flip ? StrinovaMatchManager.enemiesTeamKey() : StrinovaMatchManager.alliesTeamKey();
        String enemyTeamKey = flip ? StrinovaMatchManager.alliesTeamKey() : StrinovaMatchManager.enemiesTeamKey();
        boolean allyAttacking = flip
                ? !StrinovaMatchManager.alliesAttacking()
                : StrinovaMatchManager.alliesAttacking();
        int winner = StrinovaMatchManager.winner();
        if (flip && winner != 0) {
            winner = winner == 1 ? 2 : 1;
        }
        buf.writeUtf(StrinovaMatchState.getModeKey(), 128);
        buf.writeInt(StrinovaMatchManager.round());
        buf.writeInt(StrinovaMatchManager.secondsLeft());
        buf.writeInt(allyScore);
        buf.writeInt(enemyScore);
        buf.writeUtf(allyTeamKey, 128);
        buf.writeUtf(enemyTeamKey, 128);
        // 阶段（选角/预备/战斗/休整/结束）、攻防方、目标回合数、胜者
        buf.writeVarInt(StrinovaMatchManager.phase().ordinal());
        buf.writeBoolean(allyAttacking);
        buf.writeInt(StrinovaMatchManager.targetWins());
        buf.writeVarInt(winner);

        // 回合记录：哪方赢下 + 赢法（炸弹爆炸/拆除/灭队/时间耗尽）
        List<StrinovaMatchManager.RoundResult> results = StrinovaMatchManager.roundResults();
        buf.writeVarInt(results.size());
        for (StrinovaMatchManager.RoundResult result : results) {
            // 回合胜负同样按客户端视角翻转
            buf.writeBoolean(flip != result.allyWon());
            buf.writeUtf(result.reasonKey() == null ? "" : result.reasonKey(), 128);
        }

        List<StrinovaCombatManager.KillEvent> safeKills = kills == null ? List.of() : kills;
        buf.writeVarInt(safeKills.size());
        for (StrinovaCombatManager.KillEvent event : safeKills) {
            buf.writeUtf(event.killer() == null ? "" : event.killer(), 64);
            buf.writeUtf(event.weapon() == null ? "" : event.weapon(), 64);
            buf.writeUtf(event.victim() == null ? "" : event.victim(), 64);
            buf.writeBoolean(event.headshot());
        }

        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        buf.writeVarInt(players.size());
        for (ServerPlayer player : players) {
            UUID playerId = player.getUUID();
            StrinovaCombatManager.PlayerState state = StrinovaCombatManager.state(playerId);
            float maxHealth = Math.max(1.0F, player.getMaxHealth());
            float displayHealth = player.getHealth() / maxHealth * 150.0F;
            String weaponName = player.getMainHandItem().isEmpty()
                    ? net.minecraft.network.chat.Component.translatable("hud.strinova.weapon.melee").getString()
                    : player.getMainHandItem().getHoverName().getString();
            buf.writeUUID(playerId);
            buf.writeUtf(player.getGameProfile().getName(), 64);
            // 「队友」标记按目标玩家自己的队伍算：只有和自己同队的玩家才是 ally
            boolean sameTeam = targetInTeam
                    ? StrinovaMatchManager.sameTeam(targetId, playerId)
                    : StrinovaMatchManager.isAlly(playerId);
            // 角色名：由客户端 C2S_PROFILE 上报 -> StrinovaPlayerProfile（未选角为空串）；
            // 选角阶段敌方玩家的选角内容不下发（两队选角互不可见）
            String agentName = StrinovaPlayerProfile.agentName(playerId);
            if (selectPhase && !sameTeam) {
                agentName = "";
            }
            buf.writeUtf(agentName, 64);
            buf.writeBoolean(sameTeam);
            buf.writeInt(state.kills());
            buf.writeInt(state.deaths());
            buf.writeInt(state.assists());
            buf.writeFloat(displayHealth);
            buf.writeFloat(state.armor());
            buf.writeInt(state.ultimatePoints());
            buf.writeInt(state.ultimateMax());
            buf.writeBoolean(!player.isDeadOrDying() && player.isAlive());
            buf.writeUtf(weaponName, 64);
            // 成长等级：客户端上报的增幅网络等级（默认 1，clamp 0~9）
            buf.writeInt(StrinovaPlayerProfile.growthLevel(playerId));
            // 输出分 / 技能分：服务端真实统计（StrinovaCombatManager）
            buf.writeInt(StrinovaCombatManager.damageDealt(playerId));
            buf.writeInt(StrinovaCombatManager.skillDamage(playerId));
            // 协作分保留 KDA 派生值
            buf.writeInt(state.assists() * 75);
            // PING：玩家真实网络延迟（毫秒，1.20.1 ServerPlayer.latency 由 keep-alive 维护）
            buf.writeInt(Math.max(0, player.latency));
            // 三类增幅点数（客户端上报：蓝方块=武器网络 / 黄圆=主动+被动技能 / 绿三角=护甲+弦化）
            buf.writeInt(StrinovaPlayerProfile.weaponPoints(playerId));
            buf.writeInt(StrinovaPlayerProfile.skillPoints(playerId));
            buf.writeInt(StrinovaPlayerProfile.defensePoints(playerId));
            buf.writeInt(StrinovaPlayerProfile.awakeningMask(playerId));
        }

        // 伤害数字事件（只包含接收者本人造成的命中）：在 players 列表之后追加
        // 客户端读取顺序必须与此一致：varint count -> {float amount, boolean headshot, boolean mitigated} × count
        List<StrinovaCombatManager.DamageEvent> safeEvents = damageEvents == null ? List.of() : damageEvents;
        int damageEventCount = Math.min(MAX_DAMAGE_EVENTS_PER_PACKET, safeEvents.size());
        buf.writeVarInt(damageEventCount);
        for (int i = 0; i < damageEventCount; i++) {
            StrinovaCombatManager.DamageEvent event = safeEvents.get(i);
            buf.writeFloat(event.amount());
            buf.writeBoolean(event.headshot());
            buf.writeBoolean(event.mitigated());
        }
    }

    // 读取客户端本地玩家 UUID（仅客户端调用，反射避免服务端加载客户端类）
    private static UUID strinova$clientPlayerId() {
        try {
            Class<?> mcClass = Class.forName("net.minecraft.client.Minecraft");
            Object mc = mcClass.getMethod("getInstance").invoke(null);
            if (mc == null) {
                return null;
            }
            var playerField = mcClass.getDeclaredField("player");
            playerField.setAccessible(true);
            Object player = playerField.get(mc);
            if (player instanceof net.minecraft.world.entity.player.Player p) {
                return p.getUUID();
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    // 将指定玩家的完整碰撞配置写入包体（碰撞类型 + 分体部件 + 两套微调参数）
    private static void writeCollisionConfig(FriendlyByteBuf buf, UUID playerId) {
        StrinovaCompoundCollision.CollisionType type = StrinovaCompoundCollision.getCollisionType(playerId);
        buf.writeByte(type.ordinal());
        writeParts(buf, StrinovaCompoundCollision.getSyncParts(playerId));
        writeParts(buf, StrinovaCompoundCollision.getFlyParts(playerId));
        writeTuning(buf, StrinovaCollisionBoxTuning.getSync(playerId));
        writeTuning(buf, StrinovaCollisionBoxTuning.getFly(playerId));
    }

    // 从包体读取完整碰撞配置（带边界校验，拒绝恶意超长数据）
    private static CollisionConfig readCollisionConfig(FriendlyByteBuf buf) {
        int ordinal = buf.readUnsignedByte();
        StrinovaCompoundCollision.CollisionType[] types = StrinovaCompoundCollision.CollisionType.values();
        if (ordinal >= types.length) {
            throw new IllegalArgumentException("unknown collision type " + ordinal);
        }
        StrinovaCompoundCollision.CollisionType type = types[ordinal];
        List<StrinovaCompoundCollision.Part> syncParts = readParts(buf);
        List<StrinovaCompoundCollision.Part> flyParts = readParts(buf);
        StrinovaCollisionBoxTuning.Tuning sync = readTuning(buf);
        StrinovaCollisionBoxTuning.Tuning fly = readTuning(buf);
        return new CollisionConfig(type, syncParts, flyParts, sync, fly);
    }

    // 应用碰撞配置：服务端与客户端共用，写入时会由存储层再做范围规范化
    private static void applyCollisionConfig(UUID playerId, CollisionConfig config) {
        if (playerId == null || config == null) {
            return;
        }
        StrinovaCompoundCollision.setCollisionType(playerId, config.type());
        StrinovaCompoundCollision.setSyncParts(playerId,
                config.type() == StrinovaCompoundCollision.CollisionType.GENERIC ? null : config.syncParts());
        StrinovaCompoundCollision.setFlyParts(playerId, config.flyParts());

        StrinovaCollisionBoxTuning.Tuning sync = config.syncTuning();
        StrinovaCollisionBoxTuning.Tuning fly = config.flyTuning();
        StrinovaCollisionBoxTuning.setSyncOffset(playerId, sync.offsetX(), sync.offsetY(), sync.offsetZ());
        StrinovaCollisionBoxTuning.setSyncSize(playerId, sync.sizeX(), sync.sizeY(), sync.sizeZ());
        StrinovaCollisionBoxTuning.setFlyOffset(playerId, fly.offsetX(), fly.offsetY(), fly.offsetZ());
        StrinovaCollisionBoxTuning.setFlySize(playerId, fly.sizeX(), fly.sizeY(), fly.sizeZ());
    }

    // 写入分体碰撞部件列表
    private static void writeParts(FriendlyByteBuf buf, List<StrinovaCompoundCollision.Part> parts) {
        if (parts == null || parts.isEmpty()) {
            buf.writeVarInt(0);
            return;
        }
        buf.writeVarInt(parts.size());
        for (StrinovaCompoundCollision.Part part : parts) {
            buf.writeUtf(part.name() == null ? "" : part.name(), MAX_PART_NAME_LENGTH);
            buf.writeDouble(part.offsetX());
            buf.writeDouble(part.offsetY());
            buf.writeDouble(part.offsetZ());
            buf.writeDouble(part.sizeX());
            buf.writeDouble(part.sizeY());
            buf.writeDouble(part.sizeZ());
            boolean hasBone = part.ysmBoneName() != null && !part.ysmBoneName().isEmpty();
            buf.writeBoolean(hasBone);
            if (hasBone) {
                buf.writeUtf(part.ysmBoneName(), MAX_PART_NAME_LENGTH);
            }
        }
    }

    // 读取分体碰撞部件列表
    private static List<StrinovaCompoundCollision.Part> readParts(FriendlyByteBuf buf) {
        int size = buf.readVarInt();
        if (size < 0 || size > MAX_COLLISION_PARTS) {
            throw new IllegalArgumentException("invalid collision part count " + size);
        }
        List<StrinovaCompoundCollision.Part> parts = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            String name = buf.readUtf(MAX_PART_NAME_LENGTH);
            double offsetX = buf.readDouble();
            double offsetY = buf.readDouble();
            double offsetZ = buf.readDouble();
            double sizeX = buf.readDouble();
            double sizeY = buf.readDouble();
            double sizeZ = buf.readDouble();
            String bone = buf.readBoolean() ? buf.readUtf(MAX_PART_NAME_LENGTH) : null;
            parts.add(new StrinovaCompoundCollision.Part(name, offsetX, offsetY, offsetZ, sizeX, sizeY, sizeZ, bone));
        }
        return parts;
    }

    // 写入一组碰撞箱微调参数
    private static void writeTuning(FriendlyByteBuf buf, StrinovaCollisionBoxTuning.Tuning tuning) {
        StrinovaCollisionBoxTuning.Tuning safe = tuning == null
                ? new StrinovaCollisionBoxTuning.Tuning(0.0D, 0.0D, 0.0D, 0.0D, 0.0D, 0.0D)
                : tuning;
        buf.writeDouble(safe.offsetX());
        buf.writeDouble(safe.offsetY());
        buf.writeDouble(safe.offsetZ());
        buf.writeDouble(safe.sizeX());
        buf.writeDouble(safe.sizeY());
        buf.writeDouble(safe.sizeZ());
    }

    // 读取一组碰撞箱微调参数
    private static StrinovaCollisionBoxTuning.Tuning readTuning(FriendlyByteBuf buf) {
        double offsetX = buf.readDouble();
        double offsetY = buf.readDouble();
        double offsetZ = buf.readDouble();
        double sizeX = buf.readDouble();
        double sizeY = buf.readDouble();
        double sizeZ = buf.readDouble();
        return new StrinovaCollisionBoxTuning.Tuning(offsetX, offsetY, offsetZ, sizeX, sizeY, sizeZ);
    }
}