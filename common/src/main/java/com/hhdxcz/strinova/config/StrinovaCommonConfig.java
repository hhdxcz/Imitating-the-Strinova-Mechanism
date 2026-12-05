package com.hhdxcz.strinova.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.hhdxcz.strinova.StrinovaMod;
import com.hhdxcz.strinova.collision.StrinovaCollisionBoxTuning;
import com.hhdxcz.strinova.gameplay.StrinovaAirJumpSettings;
import com.hhdxcz.strinova.paper.StrinovaPaperDamageReduction;
import com.hhdxcz.strinova.paper.StrinovaWallBlacklist;
import dev.architectury.platform.Platform;
import net.minecraft.resources.ResourceLocation;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

// 通用配置文件管理器：负责配置的加载、保存、校验和运行时应用⁠​‌​​​‍​‌​​‍​​​‍‍‌‍​​‌‍‌‌​‌‌‌‌‌​‍​‌‌‍​‍‍‍‍​​​‌‍‌‍​​‌‌‌​‌​​​‍‌​‍‍​‍​​​‌‌‌‌‌​​​‌‍​​​​​‍​‍‌‍​‌​​‌‌​​​‍‍‍​‍​​‍‍‌​​‍‌​‍‍​​‌​‌‌​‍‍‌‍​​‍‍‌‍‌⁡
public final class StrinovaCommonConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path CONFIG_PATH = Platform.getConfigFolder().resolve(StrinovaMod.MOD_ID + ".json");
    private static ConfigData data = ConfigData.defaults();

    private StrinovaCommonConfig() {
    }

    // 初始化配置：从文件加载并应用运行时设置
    public static synchronized void init() {
        data = load();
        applyRuntime(data);
    }

    // 获取当前配置的只读副本
    public static synchronized ConfigData snapshot() {
        return data.copy();
    }

    // 更新配置：校验、保存并应用
    public static synchronized void update(ConfigData next) {
        ConfigData sanitized = sanitize(next);
        data = sanitized;
        applyRuntime(sanitized);
        save(sanitized);
    }

    public static synchronized boolean isModEnabled() {
        return data.modEnabled;
    }

    /** 是否在每次启动时自动启用模组。 */
    public static synchronized boolean isAutoEnableOnStart() {
        return data.autoEnableOnStart;
    }

    public static synchronized void setModEnabled(boolean value) {
        ConfigData next = data.copy();
        next.modEnabled = value;
        update(next);
    }

    public static synchronized int getDefaultExtraJumps() {
        return data.defaultExtraJumps;
    }

    public static synchronized boolean isTaczForceFirstPerson() {
        return data.taczForceFirstPerson;
    }

    public static synchronized boolean isTaczExitStatesOnAction() {
        return data.taczExitStatesOnAction;
    }

    public static synchronized boolean isThirdPersonCompatBypassEnabled() {
        return data.thirdPersonCompatBypass;
    }

    public static synchronized boolean isTpsExitFlyOnAction() {
        return data.tpsExitFlyOnAction;
    }

    /** 手持 TACZ 枪械时，是否把「弦能增幅网络」的 B 键让给 TACZ 的切换开火模式。 */
    public static synchronized boolean isGrowthKeyYieldToTacz() {
        return data.growthKeyYieldToTacz;
    }

    // ==================== 对局规则（/strinova match） ====================

    /** 先赢多少回合获胜。 */
    public static synchronized int getMatchTargetWins() {
        return data.matchTargetWins;
    }

    /** 半场回合数（打满后中场换边）。 */
    public static synchronized int getMatchRoundsPerHalf() {
        return data.matchRoundsPerHalf;
    }

    public static synchronized int getMatchSelectSeconds() {
        return data.matchSelectSeconds;
    }

    public static synchronized int getMatchPrepSeconds() {
        return data.matchPrepSeconds;
    }

    public static synchronized int getMatchCombatSeconds() {
        return data.matchCombatSeconds;
    }

    public static synchronized int getMatchBreakSeconds() {
        return data.matchBreakSeconds;
    }

    public static synchronized int getMatchEndSeconds() {
        return data.matchEndSeconds;
    }

    /** 对局最多参与人数（超出者不进队伍，可当观战者）。 */
    public static synchronized int getMatchMaxPlayers() {
        return data.matchMaxPlayers;
    }

    /** 是否启用单局生命：阵亡后转观战，等下一回合复活。 */
    public static synchronized boolean isMatchSingleLife() {
        return data.matchSingleLife;
    }

    /** 炸弹引爆倒计时（秒）。 */
    public static synchronized int getMatchBombSeconds() {
        return data.matchBombSeconds;
    }

    /** 下包所需秒数。 */
    public static synchronized int getMatchPlantSeconds() {
        return data.matchPlantSeconds;
    }

    /** 拆包所需秒数。 */
    public static synchronized int getMatchDefuseSeconds() {
        return data.matchDefuseSeconds;
    }

    // 获取默认的同步碰撞箱偏移/尺寸参数
    public static synchronized StrinovaCollisionBoxTuning.Tuning getDefaultSyncTuning() {
        return new StrinovaCollisionBoxTuning.Tuning(
                data.defaultSyncOffsetX, data.defaultSyncOffsetY, data.defaultSyncOffsetZ,
                data.defaultSyncSizeX, data.defaultSyncSizeY, data.defaultSyncSizeZ
        );
    }

    // 获取默认的飘飞碰撞箱偏移/尺寸参数（Y 轴固定为 0）
    public static synchronized StrinovaCollisionBoxTuning.Tuning getDefaultFlyTuning() {
        return new StrinovaCollisionBoxTuning.Tuning(
                data.defaultFlyOffsetX, 0.0D, data.defaultFlyOffsetZ,
                data.defaultFlySizeX, 0.0D, data.defaultFlySizeZ
        );
    }

    // 解析禁止贴墙方块名单
    public static synchronized List<ResourceLocation> getWallBlacklist() {
        return parseWallBlacklist(data.wallBlacklistCsv);
    }

    // 设置禁止贴墙方块名单
    public static synchronized void setWallBlacklist(List<ResourceLocation> list) {
        ConfigData next = data.copy();
        next.wallBlacklistCsv = normalizeWallBlacklistCsv(list);
        update(next);
    }

    // 从 JSON 文件加载配置，若不存在则创建默认配置
    private static ConfigData load() {
        if (!Files.exists(CONFIG_PATH)) {
            ConfigData defaults = ConfigData.defaults();
            save(defaults);
            return defaults;
        }
        try (Reader reader = Files.newBufferedReader(CONFIG_PATH)) {
            ConfigData loaded = GSON.fromJson(reader, ConfigData.class);
            ConfigData sanitized = sanitize(loaded);
            if (sanitized.configVersion < 1) {
                // 旧版配置（历史默认 modEnabled=false）升级后自动启用一次，
                // 避免升级后玩家误以为弦化/多段跳/飘飞失效（可再用 /strinova disable 关闭）。
                sanitized.configVersion = 1;
                sanitized.modEnabled = true;
                StrinovaMod.LOGGER.info("Migrated legacy Strinova config: modEnabled -> true");
                save(sanitized);
            }
            if (sanitized.configVersion < 2) {
                // v2：B 键不再默认让位给 TACZ（避免对局中按 B 打不开增幅网络）；
                // TACZ 的开火模式可用 G 键切换。
                sanitized.growthKeyYieldToTacz = false;
                sanitized.configVersion = 2;
                StrinovaMod.LOGGER.info("Migrated Strinova config: B 键恢复为增幅网络（TACZ 开火模式请用 G）");
                save(sanitized);
            }
            return sanitized;
        } catch (Exception e) {
            StrinovaMod.LOGGER.error("Failed to read config, using defaults", e);
            ConfigData defaults = ConfigData.defaults();
            save(defaults);
            return defaults;
        }
    }

    // 将配置写入 JSON 文件
    private static void save(ConfigData cfg) {
        try {
            Files.createDirectories(CONFIG_PATH.getParent());
            try (Writer writer = Files.newBufferedWriter(CONFIG_PATH)) {
                GSON.toJson(cfg, writer);
            }
        } catch (IOException e) {
            StrinovaMod.LOGGER.error("Failed to save config", e);
        }
    }

    // 校验并修正配置值，确保所有字段在合法范围内
    private static ConfigData sanitize(ConfigData raw) {
        ConfigData out = raw == null ? ConfigData.defaults() : raw.copy();
        if (out.defaultExtraJumps < 0) {
            out.defaultExtraJumps = 0;
        } else if (out.defaultExtraJumps > StrinovaAirJumpSettings.MAX_EXTRA_JUMPS) {
            out.defaultExtraJumps = StrinovaAirJumpSettings.MAX_EXTRA_JUMPS;
        }
        if (out.paperDamageReduction < 0.0D) {
            out.paperDamageReduction = 0.0D;
        } else if (out.paperDamageReduction > 1.0D) {
            out.paperDamageReduction = 1.0D;
        }
        out.defaultSyncOffsetX = clampBox(out.defaultSyncOffsetX);
        out.defaultSyncOffsetY = clampBox(out.defaultSyncOffsetY);
        out.defaultSyncOffsetZ = clampBox(out.defaultSyncOffsetZ);
        out.defaultSyncSizeX = clampBox(out.defaultSyncSizeX);
        out.defaultSyncSizeY = clampBox(out.defaultSyncSizeY);
        out.defaultSyncSizeZ = clampBox(out.defaultSyncSizeZ);
        out.defaultFlyOffsetX = clampBox(out.defaultFlyOffsetX);
        out.defaultFlyOffsetZ = clampBox(out.defaultFlyOffsetZ);
        out.defaultFlySizeX = clampBox(out.defaultFlySizeX);
        out.defaultFlySizeZ = clampBox(out.defaultFlySizeZ);
        out.wallBlacklistCsv = normalizeWallBlacklistCsv(parseWallBlacklist(out.wallBlacklistCsv));
        out.matchTargetWins = clampInt(out.matchTargetWins, 1, 30);
        out.matchRoundsPerHalf = clampInt(out.matchRoundsPerHalf, 1, 20);
        out.matchSelectSeconds = clampInt(out.matchSelectSeconds, 5, 600);
        out.matchPrepSeconds = clampInt(out.matchPrepSeconds, 3, 600);
        out.matchCombatSeconds = clampInt(out.matchCombatSeconds, 10, 3600);
        out.matchBreakSeconds = clampInt(out.matchBreakSeconds, 1, 120);
        out.matchEndSeconds = clampInt(out.matchEndSeconds, 3, 120);
        out.matchMaxPlayers = clampInt(out.matchMaxPlayers, 2, 64);
        out.matchBombSeconds = clampInt(out.matchBombSeconds, 5, 300);
        out.matchPlantSeconds = clampInt(out.matchPlantSeconds, 1, 10);
        out.matchDefuseSeconds = clampInt(out.matchDefuseSeconds, 1, 20);
        return out;
    }

    // 将配置值应用到运行时系统
    private static void applyRuntime(ConfigData cfg) {
        StrinovaPaperDamageReduction.set(cfg.paperDamageReduction);
        StrinovaWallBlacklist.replaceServerList(parseWallBlacklist(cfg.wallBlacklistCsv));
    }

    // 将整数配置限制在合法区间
    private static int clampInt(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    // 将碰撞箱参数限制在 [-8, 8] 范围内，并四舍五入到两位小数
    private static double clampBox(double value) {
        if (!Double.isFinite(value)) {
            return 0.0D;
        }
        if (value < -8.0D) {
            value = -8.0D;
        } else if (value > 8.0D) {
            value = 8.0D;
        }
        double rounded = Math.round(value * 100.0D) / 100.0D;
        return rounded == -0.0D ? 0.0D : rounded;
    }

    // 从 CSV 字符串解析方块 ID 列表
    private static List<ResourceLocation> parseWallBlacklist(String csv) {
        List<ResourceLocation> list = new ArrayList<>();
        if (csv == null || csv.isBlank()) {
            return list;
        }
        Set<String> dedup = new LinkedHashSet<>();
        String[] tokens = csv.split(",");
        for (String token : tokens) {
            if (token == null) {
                continue;
            }
            String s = token.trim().toLowerCase(Locale.ROOT);
            if (s.isEmpty()) {
                continue;
            }
            ResourceLocation id = ResourceLocation.tryParse(s);
            if (id != null) {
                dedup.add(id.toString());
            }
        }
        for (String s : dedup) {
            ResourceLocation id = ResourceLocation.tryParse(s);
            if (id != null) {
                list.add(id);
            }
        }
        return list;
    }

    // 将方块 ID 列表序列化为 CSV 字符串
    private static String normalizeWallBlacklistCsv(List<ResourceLocation> list) {
        if (list == null || list.isEmpty()) {
            return "";
        }
        Set<String> dedup = new LinkedHashSet<>();
        for (ResourceLocation id : list) {
            if (id != null) {
                dedup.add(id.toString());
            }
        }
        return String.join(",", dedup);
    }

    // 配置数据对象：包含所有可配置的字段
    public static final class ConfigData {
        /** 配置结构版本：0/缺失 = 旧版配置（曾默认关闭），加载时自动迁移为启用。 */
        public int configVersion = 2;
        public boolean modEnabled = true;
        /** 每次启动游戏/服务器时自动启用模组（相当于自动执行 /strinova enable）。 */
        public boolean autoEnableOnStart = true;
        public int defaultExtraJumps = 1;
        public double paperDamageReduction = 0.4D;
        // ---- 对局规则（/strinova match start 读取） ----
        /** 先赢多少回合获胜。 */
        public int matchTargetWins = 9;
        /** 半场回合数（打满后中场换边）。 */
        public int matchRoundsPerHalf = 8;
        /** 选角阶段秒数。 */
        public int matchSelectSeconds = 40;
        /** 预备阶段秒数。 */
        public int matchPrepSeconds = 30;
        /** 战斗阶段秒数。 */
        public int matchCombatSeconds = 120;
        /** 休整阶段秒数。 */
        public int matchBreakSeconds = 8;
        /** 对局结束展示秒数。 */
        public int matchEndSeconds = 15;
        /** 对局最多参与人数（超出者观战）。 */
        public int matchMaxPlayers = 10;
        /** 单局生命：阵亡后转观战，等下一回合复活。 */
        public boolean matchSingleLife = true;
        /** 炸弹引爆倒计时（秒）。 */
        public int matchBombSeconds = 40;
        /** 下包所需秒数。 */
        public int matchPlantSeconds = 3;
        /** 拆包所需秒数。 */
        public int matchDefuseSeconds = 5;
        public boolean taczForceFirstPerson = true;
        public boolean taczExitStatesOnAction = true;
        public boolean thirdPersonCompatBypass = true;
        public boolean tpsExitFlyOnAction = true;
        /** 手持 TACZ 枪械时，把「弦能增幅网络」的默认 B 键让给 TACZ 的切换开火模式。 */
        public boolean growthKeyYieldToTacz = false;
        public String wallBlacklistCsv = "";
        public double defaultSyncOffsetX = 0.0D;
        public double defaultSyncOffsetY = 0.0D;
        public double defaultSyncOffsetZ = 0.0D;
        public double defaultSyncSizeX = 0.0D;
        public double defaultSyncSizeY = 0.0D;
        public double defaultSyncSizeZ = 0.0D;
        public double defaultFlyOffsetX = 0.0D;
        public double defaultFlyOffsetZ = 0.0D;
        public double defaultFlySizeX = 0.0D;
        public double defaultFlySizeZ = 0.0D;

        // 创建默认配置实例
        public static ConfigData defaults() {
            return new ConfigData();
        }

        // 深拷贝当前配置
        public ConfigData copy() {
            ConfigData out = new ConfigData();
            out.configVersion = this.configVersion;
            out.modEnabled = this.modEnabled;
            out.autoEnableOnStart = this.autoEnableOnStart;
            out.defaultExtraJumps = this.defaultExtraJumps;
            out.paperDamageReduction = this.paperDamageReduction;
            out.matchTargetWins = this.matchTargetWins;
            out.matchRoundsPerHalf = this.matchRoundsPerHalf;
            out.matchSelectSeconds = this.matchSelectSeconds;
            out.matchPrepSeconds = this.matchPrepSeconds;
            out.matchCombatSeconds = this.matchCombatSeconds;
            out.matchBreakSeconds = this.matchBreakSeconds;
            out.matchEndSeconds = this.matchEndSeconds;
            out.matchMaxPlayers = this.matchMaxPlayers;
            out.matchSingleLife = this.matchSingleLife;
            out.matchBombSeconds = this.matchBombSeconds;
            out.matchPlantSeconds = this.matchPlantSeconds;
            out.matchDefuseSeconds = this.matchDefuseSeconds;
            out.taczForceFirstPerson = this.taczForceFirstPerson;
            out.taczExitStatesOnAction = this.taczExitStatesOnAction;
            out.thirdPersonCompatBypass = this.thirdPersonCompatBypass;
            out.tpsExitFlyOnAction = this.tpsExitFlyOnAction;
            out.growthKeyYieldToTacz = this.growthKeyYieldToTacz;
            out.wallBlacklistCsv = this.wallBlacklistCsv;
            out.defaultSyncOffsetX = this.defaultSyncOffsetX;
            out.defaultSyncOffsetY = this.defaultSyncOffsetY;
            out.defaultSyncOffsetZ = this.defaultSyncOffsetZ;
            out.defaultSyncSizeX = this.defaultSyncSizeX;
            out.defaultSyncSizeY = this.defaultSyncSizeY;
            out.defaultSyncSizeZ = this.defaultSyncSizeZ;
            out.defaultFlyOffsetX = this.defaultFlyOffsetX;
            out.defaultFlyOffsetZ = this.defaultFlyOffsetZ;
            out.defaultFlySizeX = this.defaultFlySizeX;
            out.defaultFlySizeZ = this.defaultFlySizeZ;
            return out;
        }
    }
}