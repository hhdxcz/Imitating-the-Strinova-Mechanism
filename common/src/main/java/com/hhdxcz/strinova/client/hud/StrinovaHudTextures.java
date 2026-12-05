package com.hhdxcz.strinova.client.hud;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.opengl.GL11;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * HUD 贴图资源索引：官方 UI 贴图 → 模组资源路径。
 *
 * <p>素材来源：skowt.cc 的 Strinova 资产包（用户本地 dump，见 docs/ui-assets/README.md）。
 * 已接入的贴图都在 {@code assets/strinova/textures/gui/hud/} 下：</p>
 * <ul>
 *   <li>{@code growth_*.png}：TAB 成长形状（T_UI_HUD_Square/Circle/Triangle）</li>
 *   <li>{@code digits.png}：DP_Num 七段数码数字表</li>
 *   <li>{@code avatars/<agentId>.png}：顶部面板/计分板头像（T_Dynamic_RoleScoreboard_* 56×32）</li>
 *   <li>{@code rolehud/<agentId>.png}：选角界面左侧头像（T_Dynamic_RoleHUD_*，统一 256×256）</li>
 *   <li>{@code select/<agentId>.png}：选角界面底部可选角色头像（T_Dynamic_SelectTalent_* 98×78）</li>
 *   <li>{@code growth/<agentId>.png}：增幅网络左侧基础立绘（T_Dynamic_RoleGrowth_*，
 *       裁透明边后统一放在 700×725 画布上，顶部对齐、水平居中）</li>
 * </ul>
 ⁠​‌​​​‍​‌​​‍​​​‍‍‌‍​​‌‍‌‌​‌‌‌‌‌​‍​‌‌‍​‍‍‍‍​​​‌‍‌‍​​‌‌‌​‌​​​‍‌​‍‍​‍​​​‌‌‌‌‌​​​‌‍​​​​​‍​‌‌​‍​​​​‍​‌‌​​​‍​​‌​​‌‌​‍‌​‍‍​‍‍‍‍​​‌‍​​​​​‍​‌​⁡*/
public final class StrinovaHudTextures {

    /** 7 段数码数字精灵表（DP_Num，11 格 170×256）。 */
    public static final ResourceLocation DIGITS = hud("digits");

    /** 计分板/顶部面板：中途加入/未选角玩家头像（T_Dynamic_RoleScoreboard_HalfEnterEmpty）。 */
    public static final ResourceLocation SCOREBOARD_EMPTY = hud("avatars/empty");

    /** 选角界面左侧默认头像（T_Dynamic_RoleHUD_HalfEnterEmpty）。 */
    public static final ResourceLocation ROLE_HUD_EMPTY = hud("rolehud/empty");

    /** 增幅网络立绘画布尺寸（所有角色统一，方便 cover 裁切）。 */
    public static final int GROWTH_PORTRAIT_W = 700;
    public static final int GROWTH_PORTRAIT_H = 725;

    /** 角色 id → skowt 数字 ID（三套头像共用；部分角色缺某个资源）。 */
    private static final Map<String, String> NUM_BY_AGENT = Map.ofEntries(
            Map.entry("michele", "101"),
            Map.entry("audrey", "105"),
            Map.entry("madeleine", "107"),
            Map.entry("xin", "108"),
            Map.entry("ling", "109"),
            Map.entry("baimo", "110"),
            Map.entry("freesia", "112"),
            Map.entry("flavia", "115"),
            Map.entry("aika", "119"),
            Map.entry("fagrans", "120"),
            Map.entry("xinxia", "124"),
            Map.entry("lawi", "128"),
            Map.entry("yvette", "131"),
            Map.entry("ming", "132"),
            Map.entry("meridith", "133"),
            Map.entry("kanami", "137"),
            Map.entry("xinghui", "146"),
            // 之后新增角色（biligame wiki 信息框 ID 字段）：121 忧雾 / 123 蕾欧娜 / 125 千代 /
            // 122 玛拉 / 126 诺诺 / 205 加拉蒂亚·利里 / 130 汐；对应头像素材由 wiki 官方立绘/头像生成
            Map.entry("youwu", "121"),
            Map.entry("leona", "123"),
            Map.entry("chiyo", "125"),
            Map.entry("mala", "122"),
            Map.entry("nono", "126"),
            Map.entry("galatea", "205"),
            Map.entry("xi", "130")
    );

    /** 有移动端 HUD 头像（T_Dynamic_RoleHUDMobile_*）的角色。 */
    private static final Set<String> MOBILE_IDS = Set.of(
            "michele", "audrey", "madeleine", "xin", "ling", "baimo", "freesia", "flavia",
            "aika", "fagrans", "xinxia", "lawi", "yvette", "ming", "meridith", "kanami",
            "xinghui", "youwu", "leona", "chiyo", "mala", "nono", "galatea", "xi");

    /** 选角左侧面板头像（flavia 等新增素材为 wiki 官方头像生成）。 */
    private static final Map<String, ResourceLocation> ROLE_HUD_BY_NAME = new HashMap<>();

    /** 选角底部可选角色头像（SelectTalent）。 */
    private static final Map<String, ResourceLocation> SELECT_BY_NAME = new HashMap<>();

    /** 顶部面板/计分板头像（RoleScoreboard）。 */
    private static final Map<String, ResourceLocation> SCOREBOARD_BY_NAME = new HashMap<>();

    /** TAB 计分板头像（RoleHUDMobile，100×100 方图）。 */
    private static final Map<String, ResourceLocation> MOBILE_BY_NAME = new HashMap<>();

    /** 增幅网络左侧基础立绘（RoleGrowth，统一 700×725 画布）。 */
    private static final Map<String, ResourceLocation> GROWTH_BY_NAME = new HashMap<>();

    static {
        for (StrinovaAgentRoster.Agent agent : StrinovaAgentRoster.agents()) {
            if (agent.id() == null || agent.name() == null) {
                continue;
            }
            String num = NUM_BY_AGENT.get(agent.id());
            if (num == null) {
                continue;
            }
            ROLE_HUD_BY_NAME.put(agent.name(), hud("rolehud/" + agent.id()));
            SELECT_BY_NAME.put(agent.name(), hud("select/" + agent.id()));
            SCOREBOARD_BY_NAME.put(agent.name(), hud("avatars/" + agent.id()));
            if (MOBILE_IDS.contains(agent.id())) {
                MOBILE_BY_NAME.put(agent.name(), hud("avatars_mobile/" + agent.id()));
            }
            GROWTH_BY_NAME.put(agent.name(), hud("growth/" + agent.id()));
        }
    }

    private StrinovaHudTextures() {
    }

    /** 按角色 id 取计分板头像贴图；没有对应素材时返回 null（调用方可回退空头像）。 */
    public static ResourceLocation avatar(String agentId) {
        if (agentId == null) {
            return null;
        }
        for (StrinovaAgentRoster.Agent agent : StrinovaAgentRoster.agents()) {
            if (agentId.equals(agent.id())) {
                return SCOREBOARD_BY_NAME.get(agent.name());
            }
        }
        return null;
    }

    /** 按图鉴展示名取顶部面板/计分板头像（RoleScoreboard）；未收录返回 null。 */
    public static ResourceLocation avatarByAgentName(String agentName) {
        return agentName == null ? null : SCOREBOARD_BY_NAME.get(agentName);
    }

    /** 按图鉴展示名取 TAB 计分板头像（RoleHUDMobile 100×100）；未收录返回 null。 */
    public static ResourceLocation mobileAvatarByAgentName(String agentName) {
        return agentName == null ? null : MOBILE_BY_NAME.get(agentName);
    }

    /** 按图鉴展示名取选角界面左侧头像（RoleHUD）；未收录返回 null。 */
    public static ResourceLocation roleHudByAgentName(String agentName) {
        return agentName == null ? null : ROLE_HUD_BY_NAME.get(agentName);
    }

    /** 按图鉴展示名取选角界面底部可选角色头像（SelectTalent）；未收录返回 null。 */
    public static ResourceLocation selectTalentByAgentName(String agentName) {
        return agentName == null ? null : SELECT_BY_NAME.get(agentName);
    }

    /** 按图鉴展示名取增幅网络左侧基础立绘（RoleGrowth）；未收录返回 null。 */
    public static ResourceLocation growthPortraitByAgentName(String agentName) {
        return agentName == null ? null : GROWTH_BY_NAME.get(agentName);
    }

    /**
     * 绘制贴图的一块区域（带 Alpha 混合）。
     *
     * <p>增幅网络里 GUI 环境的混合状态不一定开着，直接 {@code graphics.blit} 会把立绘的
     * 半透明边缘截成硬边，所以这里统一开混合再画。</p>
     */
    public static void blit(GuiGraphics graphics, ResourceLocation texture,
                            int x, int y, int width, int height,
                            float u, float v, int uWidth, int vHeight,
                            int textureWidth, int textureHeight) {
        boolean blendWasEnabled = GL11.glIsEnabled(GL11.GL_BLEND);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        graphics.blit(texture, x, y, width, height, u, v, uWidth, vHeight,
                textureWidth, textureHeight);
        if (!blendWasEnabled) {
            RenderSystem.disableBlend();
        }
    }

    private static ResourceLocation hud(String path) {
        return new ResourceLocation("strinova", "textures/gui/hud/" + path + ".png");
    }
}
