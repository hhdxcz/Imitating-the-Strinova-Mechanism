package com.hhdxcz.strinova.gameplay;

import com.hhdxcz.strinova.client.hud.StrinovaAgentRoster;
import com.hhdxcz.strinova.config.StrinovaCommonConfig;
import com.hhdxcz.strinova.net.StrinovaNetwork;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundSource;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 对局状态管理器（服务端）：回合制爆破流程 + 比分 + 回合记录，供 HUD / 命令 / 网络层读取。
 *
 * <p>完整流程（时长/胜场可在 config/strinova.json 的 match* 字段调整）：</p>
 * <ol>
 *   <li>对局开始 → 选角阶段（默认 40 秒，客户端自动弹出选角界面）；</li>
 *   <li>预备阶段（30 秒）→ 战斗阶段（120 秒）→ 休整阶段（8 秒）；</li>
 *   <li>每回合结束记一分，先赢目标回合数的一方获胜；</li>
 *   <li>打满半场回合数进入中场：攻防互换 + 再弹一次选角界面。</li>
 * </ol>
 *
 * <p>阵亡规则：单局生命开启时，战斗阶段致命伤害不会真死，而是转为观战（保留物品），
 * 下一回合预备阶段统一复活并传送到队伍出生点；关闭单局生命则走原版死亡/重生。</p>
 * <p>并发约定：名单/回合记录使用 CopyOnWriteArrayList（读多写少），比分使用 AtomicInteger，标量字段 volatile。</p>
 */
public final class StrinovaMatchManager {

    /** 获胜所需回合数（先赢 9 回合）。 */
    public static final int TARGET_WINS = 9;
    /** 半场回合数：打满 8 回合进入中场换边。 */
    public static final int ROUNDS_PER_HALF = 8;
    /** 选角阶段时长（秒）。 */
    public static final int SELECT_SECONDS = 40;
    /** 预备阶段时长（秒）。 */
    public static final int PREP_SECONDS = 30;
    /** 战斗阶段时长（秒）。 */
    public static final int COMBAT_SECONDS = 120;
    /** 休整阶段时长（秒）。 */
    public static final int BREAK_SECONDS = 8;
    /** 对局结束（宣判胜负）展示时长（秒），到点自动停掉对局。 */
    public static final int MATCH_END_SECONDS = 15;

    /** 对局阶段。 */
    public enum Phase {
        /** 选角阶段：客户端自动弹出选角界面。 */
        SELECT,
        /** 预备阶段：倒计时结束后开始战斗。 */
        PREP,
        /** 战斗阶段：灭队或时间耗尽结束回合。 */
        COMBAT,
        /** 休整阶段：回合结算，结束后进入下一回合预备/中场。 */
        BREAK,
        /** 对局结束：已宣判胜负。 */
        MATCH_END
    }

    /** 回合记录上限（最多 17 回合）。 */
    private static final int MAX_ROUND_RESULTS = 32;
    /** 进攻方阵营 HUD 本地化键。 */
    private static final String ATTACK_TEAM_KEY = "hud.strinova.faction.scissors";
    /** 防守方阵营 HUD 本地化键。 */
    private static final String DEFEND_TEAM_KEY = "hud.strinova.faction.opal";

    /** 我方队伍名单。 */
    private static final List<UUID> ALLIES = new CopyOnWriteArrayList<>();
    /** 敌方队伍名单。 */
    private static final List<UUID> ENEMIES = new CopyOnWriteArrayList<>();
    /** 我方（玩家所在队伍）比分。 */
    private static final AtomicInteger ALLIES_SCORE = new AtomicInteger(0);
    /** 敌方比分。 */
    private static final AtomicInteger ENEMIES_SCORE = new AtomicInteger(0);
    /** 已结束回合记录：哪方赢下 + 赢法（炸弹爆炸/拆除炸弹/灭队/时间耗尽）。 */
    private static final List<RoundResult> ROUND_RESULTS = new CopyOnWriteArrayList<>();

    /** 一条回合记录：allyWon=true 表示我方赢下该回合，reasonKey 指向赢法 lang key。 */
    public record RoundResult(boolean allyWon, String reasonKey) {
    }

    /** 对局是否进行中。 */
    private static volatile boolean active = false;
    /** 当前阶段。 */
    private static volatile Phase phase = Phase.SELECT;
    /** 当前阶段剩余秒数。 */
    private static volatile int phaseSecondsLeft = SELECT_SECONDS;
    /** 当前回合数（从 1 开始）。 */
    private static volatile int round = 1;
    /** 我方是否处于进攻方（中场换边后翻转）。 */
    private static volatile boolean alliesAttacking = true;
    /** 是否已经完成中场换边。 */
    private static volatile boolean halftimeDone = false;
    /** 胜者：0 = 未决出，1 = 我方，2 = 敌方。 */
    private static volatile int winner = 0;
    /** 倒计时节流：上次处理所在的 server 秒（server tick / 20）。 */
    private static volatile int lastCountdownSecond = Integer.MIN_VALUE;

    /** 本回合已阵亡、正在观战的玩家（下一回合预备阶段复活）。 */
    private static final Set<UUID> ELIMINATED = ConcurrentHashMap.newKeySet();
    /** 对局开始前各玩家的原版游戏模式（回合开始/对局结束恢复）。 */
    private static final Map<UUID, GameType> ORIGINAL_GAME_MODES = new ConcurrentHashMap<>();
    /** 我方队伍出生点（/strinova match spawn ally 设置）。 */
    private static volatile SpawnPoint allySpawn;
    /** 敌方队伍出生点（/strinova match spawn enemy 设置）。 */
    private static volatile SpawnPoint enemySpawn;
    /** 进攻方出生点（/strinova match spawn attack 设置，中场换边后仍按进攻方使用）。 */
    private static volatile SpawnPoint attackSpawn;
    /** 防守方出生点（/strinova match spawn defend 设置）。 */
    private static volatile SpawnPoint defendSpawn;

    /** 可安放炸弹的包点。 */
    private static final List<StrinovaBombSite> BOMB_SITES = new CopyOnWriteArrayList<>();
    /** 自定义炸弹物品的 NBT 标记。 */
    private static final String BOMB_TAG = "strinova_bomb";
    /** 已安放炸弹：坐标/维度/实体/倒计时。 */
    private static volatile boolean bombPlanted;
    private static volatile ResourceKey<Level> bombDimension;
    private static volatile Vec3 bombPosition;
    private static volatile UUID bombEntityId;
    private static volatile int bombSecondsLeft;
    /** 对局中换角色挂起：下一回合预备阶段应用（服务端权威）。 */
    private static final Map<UUID, String> PENDING_AGENTS = new ConcurrentHashMap<>();
    /** 正在下包/拆包的玩家与已进行秒数。 */
    private static volatile UUID plantingPlayer;
    private static volatile int plantingSeconds;
    private static volatile UUID defusingPlayer;
    private static volatile int defusingSeconds;

    /** 一个队伍出生点（维度 + 坐标 + 朝向）。 */
    public record SpawnPoint(ResourceKey<Level> dimension, Vec3 position, float yaw, float pitch) {
    }

    private StrinovaMatchManager() {
    }

    // 开始对局：按在线玩家列表顺序交替分配两队，比分 0:0，round=1，进入选角阶段⁠​‌​​​‍​‌​​‍​​​‍‍‌‍​​‌‍‌‌​‌‌‌‌‌​‍​‌‌‍​‍‍‍‍​​​‌‍‌‍​​‌‌‌​‌​​​‍‌​‍‍​‍​​​‌‌‌‌‌​​​‌‍​​​​​‍‌​​‌​​​​​‍‍‌​‍​‍‍​​​‍​‌​​‍‌‌​‌​‍‍‍​‌​‌‌‍‌‍​​​‍‌‍⁡
    public static void start(MinecraftServer server) {
        if (server == null) {
            return;
        }
        // 新对局从头开始：清掉上一局的 KDA/护甲/绝招点/延迟伤害事件
        StrinovaCombatManager.clearAll();
        StrinovaSkillManager.clearAll();
        ALLIES.clear();
        ENEMIES.clear();
        ROUND_RESULTS.clear();
        ELIMINATED.clear();
        ORIGINAL_GAME_MODES.clear();
        PENDING_AGENTS.clear();
        int maxPlayers = StrinovaCommonConfig.getMatchMaxPlayers();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player == null || player.isSpectator()) {
                continue;
            }
            if (ALLIES.size() + ENEMIES.size() >= maxPlayers) {
                break;
            }
            UUID playerId = player.getUUID();
            if (playerId == null) {
                continue;
            }
            GameType mode = player.gameMode.getGameModeForPlayer();
            if (mode == GameType.SPECTATOR) {
                continue;
            }
            ORIGINAL_GAME_MODES.put(playerId, mode);
            if (ALLIES.size() <= ENEMIES.size()) {
                ALLIES.add(playerId);
            } else {
                ENEMIES.add(playerId);
            }
        }
        // 超出人数上限/未编队的在线玩家统一观战，避免干扰对局；对局结束后恢复原游戏模式
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player == null || player.isSpectator()) {
                continue;
            }
            UUID playerId = player.getUUID();
            if (playerId == null || ALLIES.contains(playerId) || ENEMIES.contains(playerId)) {
                continue;
            }
            GameType mode = player.gameMode.getGameModeForPlayer();
            if (mode == GameType.SPECTATOR) {
                continue;
            }
            ORIGINAL_GAME_MODES.putIfAbsent(playerId, mode);
            player.setGameMode(GameType.SPECTATOR);
            player.sendSystemMessage(Component.translatable("hud.strinova.match.join_spectate"));
        }
        ALLIES_SCORE.set(0);
        ENEMIES_SCORE.set(0);
        round = 1;
        alliesAttacking = true;
        halftimeDone = false;
        winner = 0;
        phase = Phase.SELECT;
        phaseSecondsLeft = StrinovaCommonConfig.getMatchSelectSeconds();
        // 以开始对局时的 server 秒为基准，避免 start 后首个 tick 立刻扣掉 1 秒
        lastCountdownSecond = server.getTickCount() / 20;
        active = true;
    }

    // 停止对局并清空队伍/比分/回合记录，回到初始状态（不带服务器时只清状态，不恢复游戏模式）
    public static void stop() {
        stop(null);
    }

    // 停止对局：恢复所有参与者的原版游戏模式，再清空队伍/比分/回合记录
    public static void stop(MinecraftServer server) {
        if (server != null) {
            for (Map.Entry<UUID, GameType> entry : ORIGINAL_GAME_MODES.entrySet()) {
                ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
                if (player == null) {
                    continue;
                }
                player.setGameMode(entry.getValue());
                player.removeTag("strinova$death_recorded");
            }
        }
        clearBomb(server);
        removeBombItemsFromOnline(server);
        StrinovaSkillManager.clearAll();
        ELIMINATED.clear();
        ORIGINAL_GAME_MODES.clear();
        PENDING_AGENTS.clear();
        active = false;
        ALLIES.clear();
        ENEMIES.clear();
        ROUND_RESULTS.clear();
        ALLIES_SCORE.set(0);
        ENEMIES_SCORE.set(0);
        round = 1;
        alliesAttacking = true;
        halftimeDone = false;
        winner = 0;
        phase = Phase.SELECT;
        phaseSecondsLeft = StrinovaCommonConfig.getMatchSelectSeconds();
        lastCountdownSecond = Integer.MIN_VALUE;
    }

    // 查询对局是否进行中
    public static boolean isActive() {
        return active;
    }

    // 调试用：让当前阶段立即结束（下一秒 tick 时推进）
    public static void skipPhase() {
        if (active) {
            phaseSecondsLeft = 1;
        }
    }

    // 每 server tick 调用：内部按 server 秒节流，每秒推进一次阶段倒计时/结算
    public static void tick(MinecraftServer server) {
        if (server == null || !active) {
            return;
        }
        int serverSecond = server.getTickCount() / 20;
        if (serverSecond == lastCountdownSecond) {
            return; // 同一秒内只处理一次，兼容"每 tick 调用"与"每秒调用"两种接入方式
        }
        lastCountdownSecond = serverSecond;

        if (phase == Phase.MATCH_END) {
            // 宣判胜负后展示一段时间，到点自动结束对局（客户端 HUD 恢复）
            if (phaseSecondsLeft > 0) {
                phaseSecondsLeft--;
                if (phaseSecondsLeft <= 0) {
                    stop(server);
                }
            }
            return;
        }
        // 战斗阶段：已下包时只走炸弹倒计时；未下包时才判灭队/走战斗超时
        if (phase == Phase.COMBAT) {
            if (bombPlanted) {
                tickBomb(server);
                return;
            }
            if (checkTeamWipe(server)) {
                return;
            }
            tickPlantProgress(server);
            if (bombPlanted) {
                return;
            }
        }

        int remaining = phaseSecondsLeft - 1;
        if (remaining > 0) {
            phaseSecondsLeft = remaining;
            return;
        }
        switch (phase) {
            case SELECT -> startPrep(server);
            case PREP -> startCombat();
            case COMBAT -> {
                // 时间耗尽：本回合防守方获胜
                finishRound(!alliesAttacking, "hud.strinova.match.reason.timeout");
            }
            case BREAK -> {
                // 半场：打满半场回合数后中场换边并重新选角
                if (round > StrinovaCommonConfig.getMatchRoundsPerHalf() && !halftimeDone) {
                    enterHalftime();
                } else {
                    startPrep(server);
                }
            }
            default -> {
            }
        }
    }

    /** 进入预备阶段：先应用挂起的换角色请求，再复活/传送/重置回合。 */
    private static void startPrep(MinecraftServer server) {
        applyPendingAgents(server);
        resetRound(server);
        phase = Phase.PREP;
        phaseSecondsLeft = StrinovaCommonConfig.getMatchPrepSeconds();
    }

    /** 进入战斗阶段。 */
    private static void startCombat() {
        phase = Phase.COMBAT;
        phaseSecondsLeft = StrinovaCommonConfig.getMatchCombatSeconds();
    }

    /** 中场：攻防互换 + 重新选角。 */
    private static void enterHalftime() {
        halftimeDone = true;
        alliesAttacking = !alliesAttacking;
        phase = Phase.SELECT;
        phaseSecondsLeft = StrinovaCommonConfig.getMatchSelectSeconds();
    }

    /** 回合开始前重置：清阵亡/炸弹标记、恢复游戏模式、满血满饱食、回满护甲、传送并重新发炸弹。 */
    private static void resetRound(MinecraftServer server) {
        ELIMINATED.clear();
        clearBomb(server);
        if (server == null) {
            return;
        }
        for (UUID playerId : allParticipants()) {
            ServerPlayer player = server.getPlayerList().getPlayer(playerId);
            if (player == null) {
                continue;
            }
            GameType original = ORIGINAL_GAME_MODES.getOrDefault(playerId, GameType.SURVIVAL);
            player.setGameMode(original);
            player.removeTag("strinova$death_recorded");
            StrinovaCombatManager.respawn(player);
            player.setHealth(player.getMaxHealth());
            player.getFoodData().setFoodLevel(20);
            player.clearFire();
            player.removeAllEffects();
            teleportToSpawn(server, player, ALLIES.contains(playerId));
            // 每回合重新发炸弹：进攻方每人一把 C4，防守方清掉旧炸弹物品
            removeBombItems(player);
            if (ALLIES.contains(playerId) == alliesAttacking) {
                giveBombItem(player);
            }
        }
        StrinovaSkillManager.resetRound(server);
    }

    /** 传送到对应出生点：优先用进攻/防守方出生点，未设置时退回队伍出生点。 */
    private static void teleportToSpawn(MinecraftServer server, ServerPlayer player, boolean ally) {
        boolean attacker = ally == alliesAttacking;
        SpawnPoint spawn = attacker ? attackSpawn : defendSpawn;
        if (spawn == null) {
            spawn = ally ? allySpawn : enemySpawn;
        }
        if (spawn == null) {
            return;
        }
        ServerLevel level = server.getLevel(spawn.dimension());
        if (level == null) {
            return;
        }
        player.teleportTo(level, spawn.position().x, spawn.position().y, spawn.position().z,
                spawn.yaw(), spawn.pitch());
    }

    /** 设置某队出生点到玩家当前位置（/strinova match spawn ally|enemy）。 */
    public static boolean setSpawn(ServerPlayer player, boolean ally) {
        if (player == null) {
            return false;
        }
        SpawnPoint spawn = new SpawnPoint(player.level().dimension(),
                new Vec3(player.getX(), player.getY(), player.getZ()),
                player.getYRot(), player.getXRot());
        if (ally) {
            allySpawn = spawn;
        } else {
            enemySpawn = spawn;
        }
        return true;
    }

    /** 清除某队出生点。 */
    public static void clearSpawn(boolean ally) {
        if (ally) {
            allySpawn = null;
        } else {
            enemySpawn = null;
        }
    }

    public static boolean hasSpawn(boolean ally) {
        return ally ? allySpawn != null : enemySpawn != null;
    }

    /** 设置进攻/防守方出生点（中场换边后仍按进攻/防守方使用）。 */
    public static boolean setRoleSpawn(ServerPlayer player, boolean attacker) {
        if (player == null) {
            return false;
        }
        SpawnPoint spawn = new SpawnPoint(player.level().dimension(),
                new Vec3(player.getX(), player.getY(), player.getZ()),
                player.getYRot(), player.getXRot());
        if (attacker) {
            attackSpawn = spawn;
        } else {
            defendSpawn = spawn;
        }
        return true;
    }

    /** 清除进攻/防守方出生点。 */
    public static void clearRoleSpawn(boolean attacker) {
        if (attacker) {
            attackSpawn = null;
        } else {
            defendSpawn = null;
        }
    }

    // ==================== 爆破目标点 ====================

    /** 添加圆形包点：以玩家当前位置为圆心（重复名字会覆盖）。 */
    public static boolean addBombSite(String name, ServerPlayer player, double radius) {
        if (name == null || name.isBlank() || player == null) {
            return false;
        }
        String key = name.trim().toLowerCase(java.util.Locale.ROOT);
        BOMB_SITES.removeIf(site -> site.name().equals(key));
        BOMB_SITES.add(StrinovaBombSite.circle(key, player.level().dimension(),
                new Vec3(player.getX(), player.getY(), player.getZ()),
                Math.max(1.0D, Math.min(32.0D, radius))));
        return true;
    }

    /** 添加矩形包点：以玩家当前位置为中心，宽/深为玩家左右/前后方向，朝向取当前 yaw。 */
    public static boolean addRectBombSite(String name, ServerPlayer player, double width, double depth) {
        if (name == null || name.isBlank() || player == null) {
            return false;
        }
        String key = name.trim().toLowerCase(java.util.Locale.ROOT);
        BOMB_SITES.removeIf(site -> site.name().equals(key));
        BOMB_SITES.add(StrinovaBombSite.rectangle(key, player.level().dimension(),
                new Vec3(player.getX(), player.getY(), player.getZ()),
                Math.max(0.5D, Math.min(64.0D, width)) / 2.0D,
                Math.max(0.5D, Math.min(64.0D, depth)) / 2.0D,
                player.getYRot()));
        return true;
    }

    /** 删除包点。 */
    public static boolean removeBombSite(String name) {
        if (name == null) {
            return false;
        }
        return BOMB_SITES.removeIf(site -> site.name().equals(name.trim().toLowerCase(java.util.Locale.ROOT)));
    }

    /** 当前包点名字（按添加顺序）。 */
    public static List<String> bombSiteNames() {
        return BOMB_SITES.stream().map(StrinovaBombSite::name).toList();
    }

    /** 当前包点快照（供网络层同步给客户端做高亮框）。 */
    public static List<StrinovaBombSite> bombSites() {
        return List.copyOf(BOMB_SITES);
    }

    /** 清空全部包点。 */
    public static void clearBombSites() {
        BOMB_SITES.clear();
    }

    /** 玩家所在包点；不在任何包点返回 null。 */
    private static StrinovaBombSite siteAt(ServerPlayer player) {
        for (StrinovaBombSite site : BOMB_SITES) {
            if (!site.dimension().equals(player.level().dimension())) {
                continue;
            }
            if (site.contains(player.position())) {
                return site;
            }
        }
        return null;
    }

    /** 玩家是否属于进攻方（按当前攻防关系）。 */
    private static boolean inAttackerTeam(UUID playerId) {
        return playerId != null && (ALLIES.contains(playerId) == alliesAttacking);
    }

    /** 自定义炸弹物品判断（原版 TNT + NBT 标记）。 */
    public static boolean isBombItem(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.getItem() == Items.TNT
                && stack.hasTag() && stack.getTag() != null && stack.getTag().getBoolean(BOMB_TAG);
    }

    /** 发一把 C4 给玩家。 */
    private static void giveBombItem(ServerPlayer player) {
        if (player == null) {
            return;
        }
        ItemStack stack = new ItemStack(Items.TNT);
        stack.setHoverName(Component.translatable("item.strinova.bomb"));
        stack.getOrCreateTag().putBoolean(BOMB_TAG, true);
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
    }

    /** 清掉玩家背包里的 C4（防止跨回合/跨对局残留）。 */
    private static void removeBombItems(ServerPlayer player) {
        if (player == null) {
            return;
        }
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            if (isBombItem(player.getInventory().getItem(slot))) {
                player.getInventory().setItem(slot, ItemStack.EMPTY);
            }
        }
    }

    /** 清掉全部在线玩家的 C4。 */
    private static void removeBombItemsFromOnline(MinecraftServer server) {
        if (server == null) {
            return;
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            removeBombItems(player);
        }
    }

    /**
     * 处理右键（下包/拆包）。调用方（Fabric/Forge 交互事件）在返回 true 时应取消原版交互，
     * 防止炸弹物品被当成 TNT 放置。
     */
    public static boolean handleBombInteraction(ServerPlayer player) {
        if (player == null || player.level().isClientSide) {
            return false;
        }
        ItemStack held = player.getMainHandItem();
        if (isBombItem(held)) {
            if (active && phase == Phase.COMBAT && plantingPlayer == null && !bombPlanted
                    && inAttackerTeam(player.getUUID())) {
                if (siteAt(player) == null) {
                    player.displayClientMessage(Component.translatable("hud.strinova.match.need_site"), true);
                } else {
                    plantingPlayer = player.getUUID();
                    plantingSeconds = 0;
                    player.displayClientMessage(Component.translatable("hud.strinova.match.planting",
                            StrinovaCommonConfig.getMatchPlantSeconds()), true);
                }
            }
            return true;
        }
        if (bombPlanted && active && phase == Phase.COMBAT && defusingPlayer == null
                && !inAttackerTeam(player.getUUID()) && player.isShiftKeyDown()
                && isNearBomb(player, 4.5D)) {
            defusingPlayer = player.getUUID();
            defusingSeconds = 0;
            player.displayClientMessage(Component.translatable("hud.strinova.match.defusing",
                    StrinovaCommonConfig.getMatchDefuseSeconds()), true);
            return true;
        }
        return false;
    }

    /** 每 second 推进下包进度。 */
    private static void tickPlantProgress(MinecraftServer server) {
        if (plantingPlayer == null) {
            return;
        }
        ServerPlayer planter = server.getPlayerList().getPlayer(plantingPlayer);
        if (planter == null || planter.isSpectator() || planter.isDeadOrDying() || siteAt(planter) == null) {
            plantingPlayer = null;
            plantingSeconds = 0;
            return;
        }
        plantingSeconds++;
        int need = StrinovaCommonConfig.getMatchPlantSeconds();
        if (plantingSeconds >= need) {
            completePlant(server, planter);
        } else {
            planter.displayClientMessage(Component.translatable("hud.strinova.match.planting",
                    need - plantingSeconds), true);
        }
    }

    /** 下包完成：生成炸弹物品实体、启动引爆倒计时。 */
    private static void completePlant(MinecraftServer server, ServerPlayer planter) {
        plantingPlayer = null;
        plantingSeconds = 0;
        ServerLevel level = (ServerLevel) planter.level();
        removeBombItemsFromOnline(server);
        bombPlanted = true;
        bombDimension = level.dimension();
        bombPosition = planter.position();
        bombEntityId = null;
        bombSecondsLeft = StrinovaCommonConfig.getMatchBombSeconds();
        phaseSecondsLeft = bombSecondsLeft;
        ItemStack visual = new ItemStack(Items.TNT);
        visual.setHoverName(Component.translatable("item.strinova.bomb"));
        visual.getOrCreateTag().putBoolean(BOMB_TAG, true);
        ItemEntity entity = new ItemEntity(level, planter.getX(), planter.getY() + 0.1D, planter.getZ(), visual);
        entity.setPickUpDelay(32767);
        level.addFreshEntity(entity);
        bombEntityId = entity.getUUID();
        broadcastToParticipants(server, Component.translatable("hud.strinova.match.bomb_planted", bombSecondsLeft));
    }

    /** 每 second 推进炸弹倒计时/拆包进度。调用前 phase 必为 COMBAT 且已下包。 */
    private static void tickBomb(MinecraftServer server) {
        if (!bombPlanted) {
            return;
        }
        if (defusingPlayer != null) {
            ServerPlayer defuser = server.getPlayerList().getPlayer(defusingPlayer);
            boolean valid = defuser != null && !defuser.isSpectator() && !defuser.isDeadOrDying()
                    && !inAttackerTeam(defuser.getUUID()) && isNearBomb(defuser, 4.5D);
            if (!valid) {
                defusingPlayer = null;
                defusingSeconds = 0;
            } else {
                defusingSeconds++;
                int need = StrinovaCommonConfig.getMatchDefuseSeconds();
                if (defusingSeconds >= need) {
                    completeDefuse(server);
                    return;
                }
                defuser.displayClientMessage(Component.translatable("hud.strinova.match.defusing",
                        need - defusingSeconds), true);
            }
        }
        bombSecondsLeft--;
        phaseSecondsLeft = Math.max(0, bombSecondsLeft);
        for (UUID playerId : allParticipants()) {
            ServerPlayer player = server.getPlayerList().getPlayer(playerId);
            if (player != null && bombSecondsLeft > 0) {
                player.displayClientMessage(Component.translatable("hud.strinova.match.bomb_timer",
                        bombSecondsLeft), true);
            }
        }
        if (bombSecondsLeft <= 0) {
            explodeBomb(server);
        }
    }

    /** 拆包完成：防守方赢下回合。 */
    private static void completeDefuse(MinecraftServer server) {
        clearBomb(server);
        broadcastToParticipants(server, Component.translatable("hud.strinova.match.bomb_defused"));
        finishRound(!alliesAttacking, "hud.strinova.match.reason.defuse");
    }

    /** 炸弹爆炸：进攻方赢下回合（只做特效+胜负，不破坏地形，避免毁坏服务器地图）。 */
    private static void explodeBomb(MinecraftServer server) {
        ServerLevel level = bombDimension == null ? null : server.getLevel(bombDimension);
        Vec3 position = bombPosition;
        clearBomb(server);
        broadcastToParticipants(server, Component.translatable("hud.strinova.match.bomb_exploded"));
        finishRound(alliesAttacking, "hud.strinova.match.reason.explode");
        if (level != null && position != null) {
            level.sendParticles(ParticleTypes.EXPLOSION, position.x, position.y, position.z,
                    6, 1.2D, 1.2D, 1.2D, 0.0D);
            level.playSound(null, position.x, position.y, position.z,
                    SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 4.0F, 1.0F);
        }
    }

    /** 清除炸弹状态与视觉实体。 */
    private static void clearBomb(MinecraftServer server) {
        if (server != null && bombEntityId != null && bombDimension != null) {
            ServerLevel level = server.getLevel(bombDimension);
            if (level != null) {
                net.minecraft.world.entity.Entity entity = level.getEntity(bombEntityId);
                if (entity != null) {
                    entity.discard();
                }
            }
        }
        bombPlanted = false;
        bombDimension = null;
        bombPosition = null;
        bombEntityId = null;
        bombSecondsLeft = 0;
        plantingPlayer = null;
        plantingSeconds = 0;
        defusingPlayer = null;
        defusingSeconds = 0;
    }

    private static boolean isNearBomb(ServerPlayer player, double radius) {
        if (!bombPlanted || bombPosition == null || player == null) {
            return false;
        }
        if (!player.level().dimension().equals(bombDimension)) {
            return false;
        }
        return player.position().distanceToSqr(bombPosition) <= radius * radius;
    }

    private static void broadcastToParticipants(MinecraftServer server, Component message) {
        if (server == null) {
            return;
        }
        for (UUID playerId : allParticipants()) {
            ServerPlayer player = server.getPlayerList().getPlayer(playerId);
            if (player != null) {
                player.sendSystemMessage(message);
            }
        }
    }

    public static boolean isBombPlanted() {
        return bombPlanted;
    }

    public static int bombSecondsLeft() {
        return bombSecondsLeft;
    }

    // 回合结束：记录赢家/赢法、加分；达到目标回合数直接宣判胜负，否则进入休整阶段
    private static void finishRound(boolean allyWon, String reasonKey) {
        if (phase == Phase.MATCH_END) {
            return;
        }
        ROUND_RESULTS.add(new RoundResult(allyWon, reasonKey));
        while (ROUND_RESULTS.size() > MAX_ROUND_RESULTS) {
            ROUND_RESULTS.remove(0);
        }
        int allyScore = allyWon ? ALLIES_SCORE.incrementAndGet() : ALLIES_SCORE.get();
        int enemyScore = allyWon ? ENEMIES_SCORE.get() : ENEMIES_SCORE.incrementAndGet();
        int targetWins = StrinovaCommonConfig.getMatchTargetWins();
        if (allyScore >= targetWins || enemyScore >= targetWins) {
            winner = allyScore >= targetWins ? 1 : 2;
            phase = Phase.MATCH_END;
            phaseSecondsLeft = StrinovaCommonConfig.getMatchEndSeconds();
            return;
        }
        round++;
        phase = Phase.BREAK;
        phaseSecondsLeft = StrinovaCommonConfig.getMatchBreakSeconds();
    }

    /** 灭队判定：某队在线且未阵亡的玩家为 0、另一队还有存活时直接结束回合。 */
    private static boolean checkTeamWipe(MinecraftServer server) {
        // 炸弹已安放：回合由炸弹倒计时决定，不再因灭队提前结束
        if (bombPlanted) {
            return false;
        }
        if (ALLIES.isEmpty() || ENEMIES.isEmpty()) {
            return false;
        }
        int alliesAlive = 0;
        int enemiesAlive = 0;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player == null) {
                continue;
            }
            UUID playerId = player.getUUID();
            if (playerId == null) {
                continue;
            }
            boolean alive = !player.isSpectator() && !player.isDeadOrDying()
                    && !ELIMINATED.contains(playerId);
            if (ALLIES.contains(playerId)) {
                if (alive) {
                    alliesAlive++;
                }
            } else if (ENEMIES.contains(playerId)) {
                if (alive) {
                    enemiesAlive++;
                }
            }
        }
        if (alliesAlive == 0 && enemiesAlive == 0) {
            boolean anyOnline = false;
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                if (player == null) {
                    continue;
                }
                UUID playerId = player.getUUID();
                if (playerId != null && (ALLIES.contains(playerId) || ENEMIES.contains(playerId))) {
                    anyOnline = true;
                    break;
                }
            }
            if (anyOnline) {
                // 极端情况双方同时全灭：按时间耗尽处理，避免对局直接中断
                finishRound(!alliesAttacking, "hud.strinova.match.reason.timeout");
            } else {
                // 参与者全部离线：直接收掉对局
                stop(server);
            }
            return true;
        }
        if (alliesAlive == 0) {
            finishRound(false, "hud.strinova.match.reason.elimination");
            return true;
        }
        if (enemiesAlive == 0) {
            finishRound(true, "hud.strinova.match.reason.elimination");
            return true;
        }
        return false;
    }

    /** 战斗阶段致命伤害拦截：满足单局生命规则时把玩家转为观战，返回 true 表示伤害应被取消。 */
    public static boolean tryEliminate(ServerPlayer victim, Entity killer, net.minecraft.world.damagesource.DamageSource source,
                                       float actualDamage) {
        if (victim == null || !active || phase != Phase.COMBAT
                || !StrinovaCommonConfig.isMatchSingleLife()) {
            return false;
        }
        UUID playerId = victim.getUUID();
        if (playerId == null || ELIMINATED.contains(playerId)) {
            return false;
        }
        if (!ALLIES.contains(playerId) && !ENEMIES.contains(playerId)) {
            return false;
        }
        float health = victim.getHealth() + victim.getAbsorptionAmount();
        if (actualDamage < health) {
            return false;
        }
        ELIMINATED.add(playerId);
        // 伤害被取消、玩家不算真正死亡：这里手动结算击杀/阵亡与击杀播报
        StrinovaCombatManager.recordDeath(victim, killer,
                StrinovaCombatManager.isHeadshotDamageSource(source));
        if (!victim.isSpectator()) {
            victim.setGameMode(GameType.SPECTATOR);
        }
        victim.sendSystemMessage(Component.translatable("hud.strinova.match.eliminated"));
        return true;
    }

    /** 兜底：绕过伤害路径的阵亡（/kill 等）标记为观战，重生时再切成旁观。 */
    public static void onCombatDeath(ServerPlayer player) {
        if (player == null || !active || phase != Phase.COMBAT
                || !StrinovaCommonConfig.isMatchSingleLife()) {
            return;
        }
        UUID playerId = player.getUUID();
        if (playerId != null && (ALLIES.contains(playerId) || ENEMIES.contains(playerId))) {
            ELIMINATED.add(playerId);
        }
    }

    /** 重生钩子：本回合已阵亡的玩家重生后保持观战，等下一回合复活。 */
    public static void handleRespawn(ServerPlayer player) {
        if (player == null || !active || !StrinovaCommonConfig.isMatchSingleLife()) {
            return;
        }
        if (phase != Phase.COMBAT && phase != Phase.BREAK && phase != Phase.MATCH_END) {
            return;
        }
        UUID playerId = player.getUUID();
        if (playerId != null && ELIMINATED.contains(playerId) && !player.isSpectator()) {
            player.setGameMode(GameType.SPECTATOR);
        }
    }

    /** 对局中中途加入：按人数较少的一队补位；战斗/结算阶段先观战到下一回合。 */
    public static void onPlayerJoin(ServerPlayer player) {
        if (player == null || !active || player.isSpectator()) {
            return;
        }
        UUID playerId = player.getUUID();
        if (playerId == null || ALLIES.contains(playerId) || ENEMIES.contains(playerId)) {
            return;
        }
        if (ALLIES.size() + ENEMIES.size() >= StrinovaCommonConfig.getMatchMaxPlayers()) {
            if (!player.isSpectator()) {
                GameType mode = player.gameMode.getGameModeForPlayer();
                if (mode != GameType.SPECTATOR) {
                    ORIGINAL_GAME_MODES.putIfAbsent(playerId, mode);
                }
                player.setGameMode(GameType.SPECTATOR);
            }
            player.sendSystemMessage(Component.translatable("hud.strinova.match.join_spectate"));
            return;
        }
        GameType mode = player.gameMode.getGameModeForPlayer();
        if (mode == GameType.SPECTATOR) {
            return;
        }
        ORIGINAL_GAME_MODES.put(playerId, mode);
        if (ALLIES.size() <= ENEMIES.size()) {
            ALLIES.add(playerId);
        } else {
            ENEMIES.add(playerId);
        }
        boolean waiting = phase == Phase.COMBAT || phase == Phase.BREAK || phase == Phase.MATCH_END;
        if (waiting) {
            ELIMINATED.add(playerId);
            player.setGameMode(GameType.SPECTATOR);
            player.sendSystemMessage(Component.translatable("hud.strinova.match.join_spectate"));
        } else {
            resetSinglePlayer(player, ALLIES.contains(playerId));
        }
    }

    /** 对局中单个玩家的重置（中途加入时用）：满状态并传送到队伍出生点。 */
    private static void resetSinglePlayer(ServerPlayer player, boolean ally) {
        if (player == null) {
            return;
        }
        StrinovaCombatManager.respawn(player);
        player.setHealth(player.getMaxHealth());
        player.getFoodData().setFoodLevel(20);
        player.clearFire();
        player.removeAllEffects();
        if (active) {
            MinecraftServer server = player.getServer();
            if (server != null) {
                teleportToSpawn(server, player, ally);
            }
        }
    }

    /** 当前对局所有参与者快照（两队合并）。 */
    public static List<UUID> allParticipants() {
        List<UUID> result = new java.util.ArrayList<>(ALLIES);
        result.addAll(ENEMIES);
        return result;
    }

    public static boolean isEliminated(UUID playerId) {
        return playerId != null && ELIMINATED.contains(playerId);
    }

    // ==================== 服务端权威选角 ====================

    /**
     * 客户端请求选角（服务端决定是否生效）。
     * 选角阶段立即生效；其他阶段挂起到下一回合预备阶段生效；非参与者/未知角色拒绝。
     */
    public static void requestAgent(ServerPlayer player, String agentId) {
        if (player == null || agentId == null || agentId.isBlank()) {
            return;
        }
        UUID playerId = player.getUUID();
        if (playerId == null || !active || !isParticipant(playerId)
                || phase == Phase.MATCH_END) {
            StrinovaNetwork.sendSelectAgentResult(player, "", false, false);
            return;
        }
        if (phase == Phase.SELECT) {
            PENDING_AGENTS.remove(playerId);
            if (applyAgentProfile(player, agentId)) {
                StrinovaNetwork.sendSelectAgentResult(player, agentId, true, false);
            } else {
                StrinovaNetwork.sendSelectAgentResult(player, "", false, false);
            }
            return;
        }
        // 预选/战斗/休整：挂起，下一回合预备阶段生效
        if (!applyAgentCheck(agentId)) {
            StrinovaNetwork.sendSelectAgentResult(player, "", false, false);
            return;
        }
        PENDING_AGENTS.put(playerId, agentId);
        StrinovaNetwork.sendSelectAgentResult(player, agentId, false, true);
    }

    /**
     * 对局中客户端 profile 里的角色字段以服务端为准：非选角阶段只保留当前生效角色，
     * 防止玩家通过改本地配置/重连绕过换人流程；选角阶段/尚未选角时允许上报。
     */
    public static String authoritativeAgentId(UUID playerId, String reportedAgentId) {
        if (playerId == null || !active || !isParticipant(playerId)) {
            return reportedAgentId;
        }
        if (phase == Phase.SELECT) {
            return reportedAgentId;
        }
        String current = StrinovaPlayerProfile.get(playerId).agentId();
        if (current == null || current.isEmpty()) {
            return reportedAgentId;
        }
        return current;
    }

    /** 挂起请求在下一回合 PREP 应用。 */
    private static void applyPendingAgents(MinecraftServer server) {
        if (server == null || PENDING_AGENTS.isEmpty()) {
            return;
        }
        for (Map.Entry<UUID, String> entry : PENDING_AGENTS.entrySet()) {
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            if (player == null) {
                continue;
            }
            if (applyAgentProfile(player, entry.getValue())) {
                StrinovaNetwork.sendSelectAgentResult(player, entry.getValue(), true, false);
            }
        }
        PENDING_AGENTS.clear();
    }

    /** 校验角色 id 是否有效（不写入档案）。 */
    private static boolean applyAgentCheck(String agentId) {
        return agentId != null && StrinovaAgentRoster.byId(agentId) != null;
    }

    /** 把选角结果写入服务端档案（保留成长/觉醒/选择）。 */
    private static boolean applyAgentProfile(ServerPlayer player, String agentId) {
        if (player == null || agentId == null || !applyAgentCheck(agentId)) {
            return false;
        }
        UUID playerId = player.getUUID();
        if (playerId == null) {
            return false;
        }
        StrinovaPlayerProfile.Profile profile = StrinovaPlayerProfile.get(playerId);
        return StrinovaPlayerProfile.set(playerId, agentId, profile.growthLevel(),
                profile.weaponPoints(), profile.skillPoints(), profile.defensePoints(),
                profile.awakeningMask(), profile.growthChoices());
    }

    /** 是否为本局参与者（两队之一）。 */
    public static boolean isParticipant(UUID playerId) {
        return playerId != null && (ALLIES.contains(playerId) || ENEMIES.contains(playerId));
    }

    // 查询某玩家是否属于我方（服务端视角的 ALLIES 队伍）；null/不在名单内返回 false
    public static boolean isAlly(UUID playerId) {
        return playerId != null && ALLIES.contains(playerId);
    }

    // 查询某玩家是否属于敌方（服务端视角的 ENEMIES 队伍）
    public static boolean isEnemy(UUID playerId) {
        return playerId != null && ENEMIES.contains(playerId);
    }

    // 两名玩家是否在同一队（用于按客户端视角下发「队友」标记）
    public static boolean sameTeam(UUID a, UUID b) {
        if (a == null || b == null) {
            return false;
        }
        return (ALLIES.contains(a) && ALLIES.contains(b))
                || (ENEMIES.contains(a) && ENEMIES.contains(b));
    }

    // 我方名单快照（只读，取快照后不受后续对局状态变化影响）
    public static List<UUID> allies() {
        return List.copyOf(ALLIES);
    }

    // 敌方名单快照（只读）
    public static List<UUID> enemies() {
        return List.copyOf(ENEMIES);
    }

    public static int alliesScore() {
        return ALLIES_SCORE.get();
    }

    public static int enemiesScore() {
        return ENEMIES_SCORE.get();
    }

    public static int round() {
        return round;
    }

    /** 当前阶段剩余秒数（HUD 倒计时显示这个值）。 */
    public static int secondsLeft() {
        return phaseSecondsLeft;
    }

    public static int phaseSecondsLeft() {
        return phaseSecondsLeft;
    }

    public static Phase phase() {
        return phase;
    }

    public static boolean alliesAttacking() {
        return alliesAttacking;
    }

    public static int targetWins() {
        return StrinovaCommonConfig.getMatchTargetWins();
    }

    /** 胜者：0 = 未决出，1 = 我方，2 = 敌方。 */
    public static int winner() {
        return winner;
    }

    /** 我方阵营 HUD 队伍本地化键（进攻时剪刀手 / 防守时欧泊）。 */
    public static String alliesTeamKey() {
        return alliesAttacking ? ATTACK_TEAM_KEY : DEFEND_TEAM_KEY;
    }

    /** 敌方阵营 HUD 队伍本地化键。 */
    public static String enemiesTeamKey() {
        return alliesAttacking ? DEFEND_TEAM_KEY : ATTACK_TEAM_KEY;
    }

    // 回合记录快照（左侧竖栏「我方/敌方 + 赢法」用）
    public static List<RoundResult> roundResults() {
        return List.copyOf(ROUND_RESULTS);
    }

    /** 玩家退出（带实体）：先把对局中切成的观战模式还原，避免下次登录还是旁观者。 */
    public static void onPlayerQuit(ServerPlayer player) {
        if (player != null) {
            UUID playerId = player.getUUID();
            if (playerId != null) {
                GameType original = ORIGINAL_GAME_MODES.get(playerId);
                if (original != null && player.gameMode.getGameModeForPlayer() != original) {
                    player.setGameMode(original);
                }
            }
            onPlayerQuit(player.getUUID());
        }
    }

    // 玩家退出：从两队名单中移除（其余玩家继续，人数为 0 的队伍会在下一 tick 判负）
    public static void onPlayerQuit(UUID playerId) {
        if (playerId == null) {
            return;
        }
        ALLIES.remove(playerId);
        ENEMIES.remove(playerId);
        ELIMINATED.remove(playerId);
        ORIGINAL_GAME_MODES.remove(playerId);
        PENDING_AGENTS.remove(playerId);
        StrinovaSkillManager.clearPlayer(playerId);
    }
}
