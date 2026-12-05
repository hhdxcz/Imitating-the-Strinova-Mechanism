package com.hhdxcz.strinova.gameplay;

import com.hhdxcz.strinova.config.StrinovaCommonConfig;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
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
        ALLIES.clear();
        ENEMIES.clear();
        ROUND_RESULTS.clear();
        ELIMINATED.clear();
        ORIGINAL_GAME_MODES.clear();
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
        ELIMINATED.clear();
        ORIGINAL_GAME_MODES.clear();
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
        // 战斗阶段：灭队判定优先
        if (phase == Phase.COMBAT && checkTeamWipe(server)) {
            return;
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

    /** 进入预备阶段：复活上一回合阵亡的观战玩家并传送到队伍出生点。 */
    private static void startPrep(MinecraftServer server) {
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

    /** 回合开始前重置：清阵亡标记、恢复游戏模式、满血满饱食、回满护甲并传送到出生点。 */
    private static void resetRound(MinecraftServer server) {
        ELIMINATED.clear();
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
        }
    }

    /** 传送到对应队伍出生点（未设置出生点则不传送）。 */
    private static void teleportToSpawn(MinecraftServer server, ServerPlayer player, boolean ally) {
        SpawnPoint spawn = ally ? allySpawn : enemySpawn;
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
    }
}
