package com.hhdxcz.strinova.client.hud;

import net.minecraft.network.chat.Component;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.hhdxcz.strinova.StrinovaMod;
import dev.architectury.platform.Platform;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 客户端战斗 HUD 配置。
 * 独立于服务端 strinova.json：多人服务器不会覆盖玩家本地 HUD 偏好。
 * 配置文件位置：config/strinova-client.json
 */
public final class StrinovaHudConfig {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path PATH = Platform.getConfigFolder().resolve("strinova-client.json");

    private static StrinovaHudConfig instance = new StrinovaHudConfig();

    public boolean hudEnabled = true;
    public boolean crosshairEnabled = true;
    public int crosshairColor = 0xFFEAF6FF;
    public int crosshairGap = 4;
    public int crosshairLength = 7;
    public int crosshairThickness = 2;
    public boolean crosshairDynamic = true;
    public boolean crosshairDot = true;
    public boolean damageNumbersEnabled = true;
    public boolean killFeedEnabled = true;
    public boolean vitalsEnabled = true;
    public boolean ammoEnabled = true;
    public boolean skillsEnabled = true;
    public boolean stateEnabled = true;
    public boolean matchHeaderEnabled = true;
    /** 顶部面板各部件偏移（图形编辑器拖动）。 */
    public int matchHeaderPortraitOffsetX = 0;
    public int matchHeaderPortraitOffsetY = 0;
    public int matchHeaderPlateOffsetX = 0;
    public int matchHeaderPlateOffsetY = 0;
    public int matchHeaderCenterOffsetX = 0;
    public int matchHeaderCenterOffsetY = 0;
    public boolean matchHeaderShowPortraits = true;
    public boolean matchHeaderShowPlates = true;
    public boolean matchHeaderShowCenter = true;
    /** 顶部面板逐图层变换（图形编辑器：拖动/缩放）。 */
    public java.util.LinkedHashMap<String, HeaderLayerStyle> matchHeaderLayers;

    /** 顶部面板单个图层（图片/文字/计时/头像组）的偏移与缩放。 */
    public static final class HeaderLayerStyle {
        public int offsetX = 0;
        public int offsetY = 0;
        public float scaleX = 1.0F;
        public float scaleY = 1.0F;
        public boolean visible = true;
        public float rotation = 0.0F;
        public float opacity = 1.0F;
        public boolean mirrorX = false;
        public boolean mirrorY = false;
        public int order = 0;
    }

    /**
     * 顶部面板默认布局（实机调好的一套）：左右长条加宽加高、头像行放大、计时器缩小、
     * 灰色底板缩小、比分条/比分数字外移。新环境或重置后直接用这套。
     */
    private static HeaderLayerStyle defaultHeaderLayer(String key) {
        HeaderLayerStyle style = new HeaderLayerStyle();
        switch (key) {
            case "leftTop" -> {
                style.offsetX = -84;
                style.offsetY = 5;
                style.scaleX = 2.875F;
                style.scaleY = 1.75F;
                style.order = 0;
            }
            case "rightTop" -> {
                style.offsetX = 87;
                style.offsetY = 6;
                style.scaleX = 2.8854167F;
                style.scaleY = 1.75F;
                style.order = 1;
            }
            case "portraitsLeft" -> {
                style.offsetX = 19;
                style.offsetY = -16;
                style.scaleX = 1.275F;
                style.scaleY = 1.275F;
                style.order = 2;
            }
            case "portraitsRight" -> {
                style.offsetX = -27;
                style.offsetY = -14;
                style.scaleX = 1.275F;
                style.scaleY = 1.275F;
                style.order = 3;
            }
            case "target" -> {
                style.offsetX = -2;
                style.offsetY = 9;
                style.order = 4;
            }
            case "separator" -> {
                style.offsetX = -1;
                style.offsetY = 7;
                style.order = 5;
            }
            case "timer" -> {
                style.offsetY = 3;
                style.scaleX = 0.5416667F;
                style.scaleY = 0.5416667F;
                style.order = 6;
            }
            case "leftBottom" -> {
                style.offsetX = 46;
                style.offsetY = 6;
                style.scaleY = 0.77272725F;
                style.order = 7;
            }
            case "rightBottom" -> {
                style.offsetX = -43;
                style.offsetY = 7;
                style.scaleY = 0.77272725F;
                style.order = 8;
            }
            case "leftScore" -> {
                style.offsetX = 45;
                style.offsetY = 6;
                style.order = 9;
            }
            case "rightScore" -> {
                style.offsetX = -47;
                style.offsetY = 9;
                style.order = 10;
            }
            case "extra206" -> {
                style.offsetX = 2;
                style.offsetY = -5;
                style.scaleX = 0.57575756F;
                style.scaleY = 0.57575756F;
                style.order = 0;
            }
            default -> {
            }
        }
        return style;
    }

    /** 取/建顶部面板图层样式（缺失时用调好的默认布局）。 */
    public HeaderLayerStyle matchHeaderLayer(String key) {
        if (matchHeaderLayers == null) {
            matchHeaderLayers = new java.util.LinkedHashMap<>();
        }
        return matchHeaderLayers.computeIfAbsent(key, StrinovaHudConfig::defaultHeaderLayer);
    }
    public boolean scoreboardEnabled = true;
    /** HUD/计分板是否使用微软雅黑（关闭则用原版像素字体）。 */
    /** 使用内置 HUD 字体（中文 Noto Sans SC + 数字/英文 Saira）；关闭后回退原版字体。 */
    public boolean useYaheiFont = true;
    /** 打开本模组界面时是否给游戏画面加轻量高斯模糊。 */
    public boolean uiBlurEnabled = true;
    public String selectedAgentId = "";
    public StrinovaHudLayout layout = new StrinovaHudLayout();

    // ==================== 公告中心（进入世界自动弹出） ====================⁠​‌​​​‍​‌​​‍​​​‍‍‌‍​​‌‍‌‌​‌‌‌‌‌​‍​‌‌‍​‍‍‍‍​​​‌‍‌‍​​‌‌‌​‌​​​‍‌​‍‍​‍​​​‌‌‌‌‌​​​‌‍​​​​​‍​‍‍‌‍​​‌​​‍‍​‌‌‌‍‌​‍‌‌‍​​‌​‌‍​​​‍​‍‍​‌‌‌​‌​​‌​​‌⁡
    /** 进入世界后是否自动弹出公告/更新说明/游玩说明（设置里可关闭，默认开启）。 */
    public boolean announcementEnabled = true;
    /** 已阅读过的公告 id（同 id 不再自动弹出；模组或在线公告新增 id 后会再次弹出）。 */
    public java.util.List<String> announcementSeenIds;
    /** 在线公告地址（按顺序尝试；留空 = 使用内置 jsDelivr / GitHub raw 地址）。 */
    public java.util.List<String> announcementUrls;

    // ==================== Bug 反馈（Formspree） ====================
    /** Formspree 表单地址（留空 = 使用内置默认地址；填 https://formspree.io/f/xxxxxxxx 则发到指定表单）。 */
    public String feedbackFormspreeUrl = "";
    /** 提交反馈时是否自动附带系统信息（版本/系统/玩家名等，默认附带）。 */
    public boolean feedbackIncludeSystemInfo = true;
    /** 本地提交记录（最新在前，最多 100 条；完整记录可在 Formspree 后台查看）。 */
    public java.util.List<FeedbackRecord> feedbackHistory;

    /**
     * 武器配置（增幅网络右侧武器栏）：槽位序号 "0"~"4" → 武器显示名。
     * 主武器槽留空时跟随当前角色（wiki 数据里的主武器）。
     */
    public java.util.LinkedHashMap<String, String> weaponLoadout;

    // ==================== 选角界面 / 增幅网络（可视化自定义） ====================
    /** 「弦能增幅网络」初始能量点（/strinova_client growth points <数值> 修改，重置购买时恢复到该值）。 */
    public int growthEnergyPoints = 330;
    /** 「弦能增幅网络」布局/显隐/配色（/strinova_client growth edit）。 */
    public StrinovaGrowthUi growthUi = new StrinovaGrowthUi();
    /** 「选角界面」布局/显隐/配色（/strinova_client agent edit）。 */
    public StrinovaAgentSelectUi agentSelectUi = new StrinovaAgentSelectUi();
    /** 角色外观选择：角色 id -> 外观 preset id（默认外观不写入）。 */
    public Map<String, String> agentAppearances = new LinkedHashMap<>();

    /** 读取某角色外观 preset id；未选择返回 default。 */
    public String agentAppearanceId(String agentId) {
        if (agentId == null || agentId.isEmpty() || agentAppearances == null) {
            return "default";
        }
        String value = agentAppearances.get(agentId);
        return value == null || value.isEmpty() ? "default" : value;
    }

    /** 设置某角色外观 preset id（default 时从 map 移除，保持配置干净）。 */
    public void setAgentAppearanceId(String agentId, String presetId) {
        if (agentId == null || agentId.isEmpty()) {
            return;
        }
        if (agentAppearances == null) {
            agentAppearances = new LinkedHashMap<>();
        }
        if (presetId == null || presetId.isEmpty() || "default".equals(presetId)) {
            agentAppearances.remove(agentId);
        } else {
            agentAppearances.put(agentId, presetId);
        }
    }


    // ==================== TAB 计分板（可视化编辑器可调） ====================
    /** 面板宽度占屏幕比例。 */
    public float scoreboardWidthRatio = 0.66F;
    /** 面板高度占屏幕比例。 */
    public float scoreboardHeightRatio = 0.515F;
    /** 面板相对屏幕中心的偏移（GUI 像素）。 */
    public float scoreboardOffsetX = -0.5F;
    public float scoreboardOffsetY = -0.5F;
    /** 计分板文字缩放倍率（1.0 = 默认字号）。 */
    public float scoreboardTextScale = 1.0F;
    /** 数据行高度（GUI 像素）。 */
    public int scoreboardRowHeight = 18;

    /** 中间回合记录带「我方/敌方」单行高度（0 = 自动跟随数据行高）。 */
    public int scoreboardRoundRowHeight = 24;

    /** 头像左侧留白（拖动「头像前」的列边界调整，0~24 像素）。 */
    public int scoreboardNameLeftPadding = 0;

    /** 左侧竖栏宽度占面板宽度比例（拖动「头像前」边界可左右调整，0.05~0.25）。 */
    public float scoreboardSidebarWidthRatio = 0.0903F;

    /** 计分板整体不透明度（0.20~1.00，越小越透明）。 */
    public float scoreboardOpacity = 0.20F;

    /** TAB 时是否把游戏画面整体压暗（默认关闭 → 大背景透明）。 */
    public boolean scoreboardDimBackground = false;

    /** 是否显示计分板最外层的大边框（默认关闭）。 */
    public boolean scoreboardPanelBorder = false;

    /** 每个部件独立样式（可见性/字号/文字色/背景色）。 */
    public java.util.LinkedHashMap<String, ScoreboardComponentStyle> scoreboardComponents;

    /**
     * 各列宽度权重（类似 Excel 列宽）：name / kda / ultimate / growth / weapon / damage / skill / assist / ping。
     * 初值 null，由 sanitize()/scoreboardColumnWeight() 惰性补齐（避免静态初始化顺序 NPE）。
     */
    public java.util.LinkedHashMap<String, Float> scoreboardColumnWeights;

    /** 列 key（与权重 map 一一对应；编辑器拖列边界时按相邻两列调整）。 */
    public static final String[] SCOREBOARD_COLUMN_KEYS = {
            "name", "kda", "ultimate", "growth", "weapon", "damage", "skill", "assist", "ping"
    };

    /** 列的中文名（编辑器显示用）。 */
    public static String scoreboardColumnLabel(String key) {
        return switch (key) {
            case "name" -> Component.translatable("config.strinova.scoreboard.component.name").getString();
            case "kda" -> Component.translatable("config.strinova.scoreboard.component.kda").getString();
            case "ultimate" -> Component.translatable("config.strinova.scoreboard.component.ultimate").getString();
            case "growth" -> Component.translatable("config.strinova.scoreboard.component.growth").getString();
            case "weapon" -> Component.translatable("config.strinova.scoreboard.component.weapon").getString();
            case "damage" -> Component.translatable("config.strinova.scoreboard.component.damage").getString();
            case "skill" -> Component.translatable("config.strinova.scoreboard.component.skill").getString();
            case "assist" -> Component.translatable("config.strinova.scoreboard.component.assist").getString();
            case "ping" -> "PING";
            default -> key;
        };
    }

    private static java.util.LinkedHashMap<String, Float> defaultScoreboardColumnWeights() {
        java.util.LinkedHashMap<String, Float> map = new java.util.LinkedHashMap<>();
        // 默认列宽来自用户导出的调好配置（config/strinova-scoreboard.json）
        float[] defaults = {
                0.17487265F, 0.12056741F, 0.084535345F, 0.1932312F, 0.07712453F,
                0.111460865F, 0.07112326F, 0.11013797F, 0.056946784F
        };
        for (int i = 0; i < SCOREBOARD_COLUMN_KEYS.length; i++) {
            map.put(SCOREBOARD_COLUMN_KEYS[i], defaults[i]);
        }
        return map;
    }

    /** 取某列宽度权重（0.02～0.60），不存在时补默认。 */
    public float scoreboardColumnWeight(String key) {
        if (scoreboardColumnWeights == null) {
            scoreboardColumnWeights = defaultScoreboardColumnWeights();
        }
        return scoreboardColumnWeights.computeIfAbsent(key, k -> 0.08F);
    }

    public void setScoreboardColumnWeight(String key, float value) {
        if (scoreboardColumnWeights == null) {
            scoreboardColumnWeights = defaultScoreboardColumnWeights();
        }
        scoreboardColumnWeights.put(key, Math.max(0.02F, Math.min(0.60F, value)));
    }

    /** 单个计分板部件的独立样式；颜色为 0 表示用默认色。 */
    public static final class ScoreboardComponentStyle {
        public boolean visible = true;
        public float fontScale = 1.0F;
        public int textColor = 0;
        public int backgroundColor = 0;
        /** 文字水平居中（垂直方向默认就在单元格内居中）。 */
        public boolean centerH = false;
    }

    /** 计分板部件 key 列表（编辑器与覆盖层共用）。 */
    public static final String[] SCOREBOARD_COMPONENT_KEYS = {
            "panel", "sidebar", "header", "name", "kda", "ultimate", "growth", "weapon",
            "damage", "skill", "assist", "ping", "rows", "rounds", "roundAlly", "roundEnemy"
    };

    /** 部件的默认中文名（编辑器显示用）。 */
    public static String scoreboardComponentLabel(String key) {
        return switch (key) {
            case "panel" -> Component.translatable("config.strinova.scoreboard.component.panel").getString();
            case "sidebar" -> Component.translatable("config.strinova.scoreboard.component.sidebar").getString();
            case "header" -> Component.translatable("config.strinova.scoreboard.component.header").getString();
            case "name" -> Component.translatable("config.strinova.scoreboard.component.name").getString();
            case "kda" -> Component.translatable("config.strinova.scoreboard.component.kda").getString();
            case "ultimate" -> Component.translatable("config.strinova.scoreboard.component.ultimate").getString();
            case "growth" -> Component.translatable("config.strinova.scoreboard.component.growth").getString();
            case "weapon" -> Component.translatable("config.strinova.scoreboard.component.weapon").getString();
            case "damage" -> Component.translatable("config.strinova.scoreboard.component.damage").getString();
            case "skill" -> Component.translatable("config.strinova.scoreboard.component.skill").getString();
            case "assist" -> Component.translatable("config.strinova.scoreboard.component.assist").getString();
            case "ping" -> "PING";
            case "rows" -> Component.translatable("config.strinova.scoreboard.component.rows").getString();
            case "rounds" -> Component.translatable("config.strinova.scoreboard.component.rounds").getString();
            case "roundAlly" -> Component.translatable("config.strinova.scoreboard.component.round_ally").getString();
            case "roundEnemy" -> Component.translatable("config.strinova.scoreboard.component.round_enemy").getString();
            default -> key;
        };
    }

    private static java.util.LinkedHashMap<String, ScoreboardComponentStyle> defaultScoreboardComponents() {
        java.util.LinkedHashMap<String, ScoreboardComponentStyle> map = new java.util.LinkedHashMap<>();
        for (String key : SCOREBOARD_COMPONENT_KEYS) {
            map.put(key, new ScoreboardComponentStyle());
        }
        // 默认样式来自用户导出的调好配置（config/strinova-scoreboard.json）
        ScoreboardComponentStyle header = map.get("header");
        header.fontScale = 1.05F;
        header.centerH = true;
        for (String key : new String[]{"kda", "ultimate", "weapon", "damage", "skill", "assist", "ping"}) {
            map.get(key).centerH = true;
        }
        // 数据行默认字号 1.05x（/strinova_client scoreboard 编辑器的默认值）
        map.get("rows").fontScale = 1.05F;
        ScoreboardComponentStyle rounds = map.get("rounds");
        rounds.fontScale = 1.25F;
        rounds.centerH = true;
        return map;
    }

    /** 取部件样式；不存在时补默认。 */
    public ScoreboardComponentStyle scoreboardComponent(String key) {
        if (scoreboardComponents == null) {
            scoreboardComponents = defaultScoreboardComponents();
        }
        return scoreboardComponents.computeIfAbsent(key, k -> new ScoreboardComponentStyle());
    }

    /** 把某个部件恢复为内置默认样式。 */
    public void resetScoreboardComponent(String key) {
        if (scoreboardComponents == null) {
            scoreboardComponents = defaultScoreboardComponents();
        }
        ScoreboardComponentStyle defaults = defaultScoreboardComponents().get(key);
        scoreboardComponents.put(key, defaults != null ? defaults : new ScoreboardComponentStyle());
    }

    /** 把所有部件恢复为内置默认样式。 */
    public void resetScoreboardComponentDefaults() {
        scoreboardComponents = defaultScoreboardComponents();
    }

    /** 把所有列宽恢复为内置默认权重。 */
    public void resetScoreboardColumnDefaults() {
        scoreboardColumnWeights = defaultScoreboardColumnWeights();
    }

    /** 某列的内置默认权重。 */
    public float defaultScoreboardColumnWeight(String key) {
        java.util.LinkedHashMap<String, Float> defaults = defaultScoreboardColumnWeights();
        return defaults.getOrDefault(key, 0.08F);
    }

    /** 本地保存的一条 Bug 反馈提交记录。 */
    public static final class FeedbackRecord {
        /** 提交时间（yyyy-MM-dd HH:mm:ss）。 */
        public String time = "";
        /** bug / suggestion / other。 */
        public String type = "bug";
        public String title = "";
        public String description = "";
        public String steps = "";
        public String expected = "";
        public String contact = "";
        /** 是否提交成功（失败也保留，方便重试）。 */
        public boolean success;
        /** 成功时的 Formspree 响应摘要。 */
        public String response = "";
        /** 失败原因。 */
        public String error = "";
        /** 提交时客户端构建号。 */
        public String buildTag = "";
    }

    private StrinovaHudConfig() {
    }

    public static StrinovaHudConfig get() {
        return instance;
    }

    public static void load() {
        if (Files.exists(PATH)) {
            try (Reader reader = Files.newBufferedReader(PATH)) {
                StrinovaHudConfig loaded = GSON.fromJson(reader, StrinovaHudConfig.class);
                if (loaded != null) {
                    instance = loaded;
                }
            } catch (Exception e) {
                StrinovaMod.LOGGER.error("Failed to read client HUD config, using defaults", e);
                instance = new StrinovaHudConfig();
            }
        }
        instance.sanitize();
    }

    /** 某条公告是否已经读过。 */
    public boolean isAnnouncementSeen(String id) {
        if (id == null || id.isBlank()) {
            return true;
        }
        return announcementSeenIds != null && announcementSeenIds.contains(id);
    }

    /** 记录一批公告为已读并立即写盘（用于公告界面关闭时）。 */
    public void markAnnouncementsSeen(java.util.Collection<String> ids) {
        if (ids == null || ids.isEmpty()) {
            return;
        }
        if (announcementSeenIds == null) {
            announcementSeenIds = new java.util.ArrayList<>();
        }
        for (String id : ids) {
            if (id != null && !id.isBlank() && !announcementSeenIds.contains(id)) {
                announcementSeenIds.add(id);
            }
        }
        save();
    }

    /** 清除已读记录：下次进入世界会再次自动弹出公告（调试用）。 */
    public void clearAnnouncementSeen() {
        if (announcementSeenIds == null) {
            announcementSeenIds = new java.util.ArrayList<>();
        }
        announcementSeenIds.clear();
        save();
    }

    /** 过滤后的在线公告地址列表（去掉空项；为空时由 StrinovaAnnouncements 用内置地址）。 */
    public java.util.List<String> announcementUrlList() {
        java.util.List<String> result = new java.util.ArrayList<>();
        if (announcementUrls != null) {
            for (String url : announcementUrls) {
                if (url != null && !url.isBlank()) {
                    result.add(url.trim());
                }
            }
        }
        return result;
    }

    /** 最近一次反馈记录列表（空列表兜底，不返回 null）。 */
    public java.util.List<FeedbackRecord> feedbackRecords() {
        if (feedbackHistory == null) {
            feedbackHistory = new java.util.ArrayList<>();
        }
        return feedbackHistory;
    }

    /** 新增一条反馈记录（最新在前），自动写盘。 */
    public void addFeedbackRecord(FeedbackRecord record) {
        if (record == null) {
            return;
        }
        feedbackRecords().add(0, record);
        while (feedbackHistory.size() > 100) {
            feedbackHistory.remove(feedbackHistory.size() - 1);
        }
        save();
    }

    /** 清空本地反馈记录并写盘。 */
    public void clearFeedbackRecords() {
        feedbackRecords().clear();
        save();
    }

    /** 删除指定下标（负下标忽略）的反馈记录并写盘。 */
    public void removeFeedbackRecord(int index) {
        if (index < 0 || index >= feedbackRecords().size()) {
            return;
        }
        feedbackHistory.remove(index);
        save();
    }

    public void save() {
        sanitize();
        try {
            Files.createDirectories(PATH.getParent());
            try (Writer writer = Files.newBufferedWriter(PATH)) {
                GSON.toJson(this, writer);
            }
        } catch (Exception e) {
            StrinovaMod.LOGGER.error("Failed to save client HUD config", e);
        }
    }

    /** 读取某槽位配置的武器名（空串 = 未配置；主武器槽则由角色决定）。 */
    public String weaponLoadoutName(int slot) {
        if (weaponLoadout == null) {
            return "";
        }
        String value = weaponLoadout.get(String.valueOf(slot));
        return value == null ? "" : value;
    }

    /** 设置某槽位的武器并立即写盘。 */
    public void setWeaponLoadout(int slot, String name) {
        if (slot < 0 || slot > 4) {
            return;
        }
        if (weaponLoadout == null) {
            weaponLoadout = new java.util.LinkedHashMap<>();
        }
        if (name == null || name.isBlank()) {
            weaponLoadout.remove(String.valueOf(slot));
        } else {
            weaponLoadout.put(String.valueOf(slot), name);
        }
        save();
    }

    private void sanitize() {
        if (layout == null) {
            layout = new StrinovaHudLayout();
        }
        if (weaponLoadout == null) {
            weaponLoadout = new java.util.LinkedHashMap<>();
        }
        // 只保留 0~4 槽位；缺省槽位补官方默认装备（主武器槽留空 = 跟随角色）
        weaponLoadout.keySet().removeIf(key -> key == null || !key.matches("[0-4]"));
        for (int slot = 1; slot < 5; slot++) {
            String key = String.valueOf(slot);
            String value = weaponLoadout.get(key);
            if (value == null || value.isBlank()) {
                String fallback = StrinovaWeaponCatalog.defaultNameForSlot(slot);
                if (!fallback.isEmpty()) {
                    weaponLoadout.put(key, fallback);
                }
            }
        }
        layout.ensureDefaults();
        matchHeaderPortraitOffsetX = clamp(matchHeaderPortraitOffsetX, -300, 300);
        matchHeaderPortraitOffsetY = clamp(matchHeaderPortraitOffsetY, -300, 300);
        matchHeaderPlateOffsetX = clamp(matchHeaderPlateOffsetX, -300, 300);
        matchHeaderPlateOffsetY = clamp(matchHeaderPlateOffsetY, -300, 300);
        matchHeaderCenterOffsetX = clamp(matchHeaderCenterOffsetX, -300, 300);
        matchHeaderCenterOffsetY = clamp(matchHeaderCenterOffsetY, -300, 300);
        if (matchHeaderLayers == null) {
            matchHeaderLayers = new java.util.LinkedHashMap<>();
        }
        for (HeaderLayerStyle style : matchHeaderLayers.values()) {
            if (style == null) {
                continue;
            }
            style.offsetX = clamp(style.offsetX, -400, 400);
            style.offsetY = clamp(style.offsetY, -400, 400);
            style.scaleX = Math.max(0.2F, Math.min(3.0F, style.scaleX));
            style.scaleY = Math.max(0.2F, Math.min(3.0F, style.scaleY));
            style.rotation = Math.max(-360.0F, Math.min(360.0F, style.rotation));
            style.opacity = Math.max(0.0F, Math.min(1.0F, style.opacity));
            style.order = Math.max(-100, Math.min(100, style.order));
        }
        crosshairGap = clamp(crosshairGap, 0, 12);
        crosshairLength = clamp(crosshairLength, 4, 16);
        crosshairThickness = clamp(crosshairThickness, 1, 4);
        scoreboardWidthRatio = clampf(scoreboardWidthRatio, 0.30F, 1.00F);
        scoreboardHeightRatio = clampf(scoreboardHeightRatio, 0.25F, 0.95F);
        scoreboardOffsetX = clampf(scoreboardOffsetX, -600.0F, 600.0F);
        scoreboardOffsetY = clampf(scoreboardOffsetY, -400.0F, 400.0F);
        scoreboardTextScale = clampf(scoreboardTextScale, 0.6F, 1.8F);
        scoreboardRowHeight = clamp(scoreboardRowHeight, 14, 30);
        scoreboardRoundRowHeight = clamp(scoreboardRoundRowHeight, 0, 24);
        scoreboardNameLeftPadding = clamp(scoreboardNameLeftPadding, 0, 24);
        scoreboardSidebarWidthRatio = clampf(scoreboardSidebarWidthRatio, 0.05F, 0.25F);
        scoreboardOpacity = clampf(scoreboardOpacity, 0.20F, 1.0F);
        if (scoreboardComponents == null) {
            scoreboardComponents = defaultScoreboardComponents();
        }
        for (String key : SCOREBOARD_COMPONENT_KEYS) {
            ScoreboardComponentStyle style = scoreboardComponent(key);
            style.fontScale = clampf(style.fontScale, 0.5F, 2.0F);
        }
        // 旧默认 0.85 / 0.90 → 新默认 1.05（仅当用户没有自定义过该值时才迁移）
        ScoreboardComponentStyle rowsStyle = scoreboardComponent("rows");
        if (Math.abs(rowsStyle.fontScale - 0.85F) < 0.0001F
                || Math.abs(rowsStyle.fontScale - 0.90F) < 0.0001F) {
            rowsStyle.fontScale = 1.05F;
        }
        // 旧默认 0.95 → 新默认 0.20（不透明度 20%）；自定义过的值保留
        if (Math.abs(scoreboardOpacity - 0.95F) < 0.0001F) {
            scoreboardOpacity = 0.20F;
        }
        if (scoreboardColumnWeights == null) {
            scoreboardColumnWeights = defaultScoreboardColumnWeights();
        }
        for (String key : SCOREBOARD_COLUMN_KEYS) {
            float value = scoreboardColumnWeight(key);
            scoreboardColumnWeights.put(key, Math.max(0.02F, Math.min(0.60F, value)));
        }
        growthEnergyPoints = clamp(growthEnergyPoints, 0, 9999);
        if (growthUi == null) {
            growthUi = new StrinovaGrowthUi();
        }
        growthUi.sanitize();
        if (agentSelectUi == null) {
            agentSelectUi = new StrinovaAgentSelectUi();
        }
        agentSelectUi.sanitize();
        // 公告中心：已读 id / 远程地址列表可能来自旧配置（字段缺失 = null）
        if (announcementSeenIds == null) {
            announcementSeenIds = new java.util.ArrayList<>();
        }
        announcementSeenIds.removeIf(id -> id == null || id.isBlank());
        // 只保留最近 500 条，避免配置无限增长
        while (announcementSeenIds.size() > 500) {
            announcementSeenIds.remove(0);
        }
        if (announcementUrls == null) {
            announcementUrls = new java.util.ArrayList<>();
        }
        announcementUrls.removeIf(url -> url == null || url.isBlank());
        while (announcementUrls.size() > 8) {
            announcementUrls.remove(announcementUrls.size() - 1);
        }
        // Bug 反馈：Formspree 地址 / 本地提交记录
        if (feedbackFormspreeUrl == null) {
            feedbackFormspreeUrl = "";
        }
        feedbackFormspreeUrl = feedbackFormspreeUrl.trim();
        if (feedbackFormspreeUrl.length() > 300) {
            feedbackFormspreeUrl = feedbackFormspreeUrl.substring(0, 300);
        }
        if (feedbackHistory == null) {
            feedbackHistory = new java.util.ArrayList<>();
        }
        feedbackHistory.removeIf(record -> record == null);
        for (FeedbackRecord record : feedbackHistory) {
            record.time = record.time == null ? "" : record.time.trim();
            record.type = record.type == null || record.type.isBlank() ? "bug" : record.type.trim();
            record.title = record.title == null ? "" : record.title;
            record.description = record.description == null ? "" : record.description;
            record.steps = record.steps == null ? "" : record.steps;
            record.expected = record.expected == null ? "" : record.expected;
            record.contact = record.contact == null ? "" : record.contact;
            record.response = record.response == null ? "" : record.response;
            record.error = record.error == null ? "" : record.error;
            record.buildTag = record.buildTag == null ? "" : record.buildTag;
        }
        while (feedbackHistory.size() > 100) {
            feedbackHistory.remove(feedbackHistory.size() - 1);
        }
    }

    private static float clampf(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    public StrinovaHudLayout layout() {
        if (layout == null) {
            layout = new StrinovaHudLayout();
        }
        return layout;
    }

    /** 当前计分板调整值（一行文本，便于发反馈）。 */
    public String scoreboardValuesSummary() {
        return String.format(java.util.Locale.ROOT,
                "scoreboardWidthRatio=%.3f, scoreboardHeightRatio=%.3f, scoreboardOffsetX=%.1f, "
                        + "scoreboardOffsetY=%.1f, scoreboardTextScale=%.2f, scoreboardRowHeight=%d, "
                        + "scoreboardRoundRowHeight=%d, nameLeftPadding=%d, sidebarWidthRatio=%.3f, columns=[%s]",
                scoreboardWidthRatio, scoreboardHeightRatio, scoreboardOffsetX,
                scoreboardOffsetY, scoreboardTextScale, scoreboardRowHeight,
                scoreboardRoundRowHeight, scoreboardNameLeftPadding, scoreboardSidebarWidthRatio,
                columnWeightsText());
    }

    /** 导出计分板全部自定义配置为 JSON（尺寸/位置/字号/行高/列宽/逐部件样式）。 */
    /** 顶部面板布局导出 JSON（只包含图层偏移/缩放/旋转/透明度/镜像/层级/显隐）。 */
    public String matchHeaderExportJson() {
        JsonObject root = new JsonObject();
        root.addProperty("_type", "strinova_match_header");
        root.add("layers", GSON.toJsonTree(matchHeaderLayers));
        return GSON.toJson(root);
    }

    /** 从 JSON 导入顶部面板布局；成功返回 true。 */
    public boolean matchHeaderImportJson(String json) {
        if (json == null || json.isBlank()) {
            return false;
        }
        try {
            JsonObject root = JsonParser.parseString(json.trim()).getAsJsonObject();
            JsonObject layers = root.getAsJsonObject("layers");
            if (layers == null) {
                return false;
            }
            LinkedHashMap<String, HeaderLayerStyle> imported = new LinkedHashMap<>();
            for (Map.Entry<String, JsonElement> entry : layers.entrySet()) {
                HeaderLayerStyle style = GSON.fromJson(entry.getValue(), HeaderLayerStyle.class);
                if (style != null) {
                    imported.put(entry.getKey(), style);
                }
            }
            if (imported.isEmpty()) {
                return false;
            }
            matchHeaderLayers = imported;
            sanitize();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** 顶部面板布局导出文件：config/strinova-match-header.json。 */
    public static Path matchHeaderExportPath() {
        return Platform.getConfigFolder().resolve("strinova-match-header.json");
    }

    public String scoreboardExportJson() {
        sanitize();
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("_type", "strinova_scoreboard");
        map.put("version", 1);
        map.put("widthRatio", scoreboardWidthRatio);
        map.put("heightRatio", scoreboardHeightRatio);
        map.put("offsetX", scoreboardOffsetX);
        map.put("offsetY", scoreboardOffsetY);
        map.put("textScale", scoreboardTextScale);
        map.put("rowHeight", scoreboardRowHeight);
        map.put("roundRowHeight", scoreboardRoundRowHeight);
        map.put("nameLeftPadding", scoreboardNameLeftPadding);
        map.put("sidebarWidthRatio", scoreboardSidebarWidthRatio);
        map.put("opacity", scoreboardOpacity);
        map.put("dimBackground", scoreboardDimBackground);
        map.put("panelBorder", scoreboardPanelBorder);
        Map<String, Float> weights = new LinkedHashMap<>();
        for (String key : SCOREBOARD_COLUMN_KEYS) {
            weights.put(key, scoreboardColumnWeight(key));
        }
        map.put("columns", weights);
        map.put("components", scoreboardComponents);
        return GSON.toJson(map);
    }

    /** 从导出的 JSON 导入计分板配置；成功返回 true（不自动保存，由调用方决定）。 */
    public boolean scoreboardImportJson(String json) {
        if (json == null || json.isBlank()) {
            return false;
        }
        try {
            JsonElement root = JsonParser.parseString(json.trim());
            if (!root.isJsonObject()) {
                return false;
            }
            JsonObject object = root.getAsJsonObject();
            if (object.has("widthRatio")) {
                scoreboardWidthRatio = object.get("widthRatio").getAsFloat();
            }
            if (object.has("heightRatio")) {
                scoreboardHeightRatio = object.get("heightRatio").getAsFloat();
            }
            if (object.has("offsetX")) {
                scoreboardOffsetX = object.get("offsetX").getAsFloat();
            }
            if (object.has("offsetY")) {
                scoreboardOffsetY = object.get("offsetY").getAsFloat();
            }
            if (object.has("textScale")) {
                scoreboardTextScale = object.get("textScale").getAsFloat();
            }
            if (object.has("rowHeight")) {
                scoreboardRowHeight = object.get("rowHeight").getAsInt();
            }
            if (object.has("roundRowHeight")) {
                scoreboardRoundRowHeight = object.get("roundRowHeight").getAsInt();
            }
            if (object.has("nameLeftPadding")) {
                scoreboardNameLeftPadding = object.get("nameLeftPadding").getAsInt();
            }
            if (object.has("sidebarWidthRatio")) {
                scoreboardSidebarWidthRatio = object.get("sidebarWidthRatio").getAsFloat();
            }
            if (object.has("opacity")) {
                scoreboardOpacity = object.get("opacity").getAsFloat();
            }
            if (object.has("dimBackground")) {
                scoreboardDimBackground = object.get("dimBackground").getAsBoolean();
            }
            if (object.has("panelBorder")) {
                scoreboardPanelBorder = object.get("panelBorder").getAsBoolean();
            }
            if (object.has("columns") && object.get("columns").isJsonObject()) {
                JsonObject columns = object.getAsJsonObject("columns");
                for (String key : SCOREBOARD_COLUMN_KEYS) {
                    if (columns.has(key)) {
                        setScoreboardColumnWeight(key, columns.get(key).getAsFloat());
                    }
                }
            }
            if (object.has("components") && object.get("components").isJsonObject()) {
                JsonObject components = object.getAsJsonObject("components");
                for (String key : SCOREBOARD_COMPONENT_KEYS) {
                    if (!components.has(key) || !components.get(key).isJsonObject()) {
                        continue;
                    }
                    JsonObject comp = components.getAsJsonObject(key);
                    ScoreboardComponentStyle style = scoreboardComponent(key);
                    if (comp.has("visible")) {
                        style.visible = comp.get("visible").getAsBoolean();
                    }
                    if (comp.has("fontScale")) {
                        style.fontScale = comp.get("fontScale").getAsFloat();
                    }
                    if (comp.has("textColor")) {
                        style.textColor = comp.get("textColor").getAsInt();
                    }
                    if (comp.has("backgroundColor")) {
                        style.backgroundColor = comp.get("backgroundColor").getAsInt();
                    }
                    if (comp.has("centerH")) {
                        style.centerH = comp.get("centerH").getAsBoolean();
                    }
                }
            }
            sanitize();
            return true;
        } catch (Exception e) {
            StrinovaMod.LOGGER.warn("导入计分板配置失败: {}", e.toString());
            return false;
        }
    }

    /** 计分板导出文件的默认路径：config/strinova-scoreboard.json。 */
    public static Path scoreboardExportPath() {
        return Platform.getConfigFolder().resolve("strinova-scoreboard.json");
    }

    // ==================== 选角界面 / 增幅网络：导出 / 导入 / 路径 ====================

    /** 「弦能增幅网络」界面配置导出为 JSON。 */
    public String growthExportJson() {
        growthUi.sanitize();
        return GSON.toJson(growthUi);
    }

    /** 从 JSON 导入「弦能增幅网络」界面配置（成功返回 true，不自动保存）。 */
    public boolean growthImportJson(String json) {
        if (json == null || json.isBlank()) {
            return false;
        }
        try {
            StrinovaGrowthUi imported = GSON.fromJson(json.trim(), StrinovaGrowthUi.class);
            if (imported == null) {
                return false;
            }
            growthUi = imported;
            growthUi.sanitize();
            return true;
        } catch (Exception e) {
            StrinovaMod.LOGGER.warn("导入增幅网络界面配置失败: {}", e.toString());
            return false;
        }
    }

    /** 增幅网络界面配置的默认导出路径：config/strinova-growth-ui.json。 */
    public static Path growthExportPath() {
        return Platform.getConfigFolder().resolve("strinova-growth-ui.json");
    }

    /** 「选角界面」配置导出为 JSON。 */
    public String agentSelectExportJson() {
        agentSelectUi.sanitize();
        return GSON.toJson(agentSelectUi);
    }

    /** 从 JSON 导入「选角界面」配置（成功返回 true，不自动保存）。 */
    public boolean agentSelectImportJson(String json) {
        if (json == null || json.isBlank()) {
            return false;
        }
        try {
            StrinovaAgentSelectUi imported = GSON.fromJson(json.trim(), StrinovaAgentSelectUi.class);
            if (imported == null) {
                return false;
            }
            agentSelectUi = imported;
            agentSelectUi.sanitize();
            return true;
        } catch (Exception e) {
            StrinovaMod.LOGGER.warn("导入选角界面配置失败: {}", e.toString());
            return false;
        }
    }

    /** 选角界面配置的默认导出路径：config/strinova-agent-select-ui.json。 */
    public static Path agentSelectExportPath() {
        return Platform.getConfigFolder().resolve("strinova-agent-select-ui.json");
    }

    /** 列宽权重文本（如 name=0.20,kda=0.12,...）。 */
    private String columnWeightsText() {
        StringBuilder sb = new StringBuilder();
        for (String key : SCOREBOARD_COLUMN_KEYS) {
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append(String.format(java.util.Locale.ROOT, "%s=%.2f", key, scoreboardColumnWeight(key)));
        }
        return sb.toString();
    }

    /** 当前计分板调整值（JSON 片段，可直接贴回配置）。 */
    public String scoreboardValuesJson() {
        return String.format(java.util.Locale.ROOT,
                "\"scoreboardWidthRatio\": %.3f, \"scoreboardHeightRatio\": %.3f, "
                        + "\"scoreboardOffsetX\": %.1f, \"scoreboardOffsetY\": %.1f, "
                        + "\"scoreboardTextScale\": %.2f, \"scoreboardRowHeight\": %d",
                scoreboardWidthRatio, scoreboardHeightRatio, scoreboardOffsetX,
                scoreboardOffsetY, scoreboardTextScale, scoreboardRowHeight);
    }

    public boolean isElementEnabled(StrinovaHudLayout.Element element) {
        return switch (element) {
            case HEALTH_ARMOR -> vitalsEnabled;
            case AMMO -> ammoEnabled;
            case SKILLS -> skillsEnabled;
            case STATE -> stateEnabled;
            case CROSSHAIR -> crosshairEnabled;
            case KILL_FEED -> killFeedEnabled;
            case DAMAGE_NUMBERS -> damageNumbersEnabled;
            case MATCH_HEADER -> matchHeaderEnabled;
        };
    }

    public void setElementEnabled(StrinovaHudLayout.Element element, boolean enabled) {
        switch (element) {
            case HEALTH_ARMOR -> vitalsEnabled = enabled;
            case AMMO -> ammoEnabled = enabled;
            case SKILLS -> skillsEnabled = enabled;
            case STATE -> stateEnabled = enabled;
            case CROSSHAIR -> crosshairEnabled = enabled;
            case KILL_FEED -> killFeedEnabled = enabled;
            case DAMAGE_NUMBERS -> damageNumbersEnabled = enabled;
            case MATCH_HEADER -> matchHeaderEnabled = enabled;
        }
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
