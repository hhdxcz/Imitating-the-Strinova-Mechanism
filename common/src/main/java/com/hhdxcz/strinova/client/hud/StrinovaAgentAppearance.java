package com.hhdxcz.strinova.client.hud;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.List;

/**
 * 角色外观（配色）系统。
 *
 * <p>官方皮肤素材不在仓库内（体积/版权原因），因此这里提供一套「外观配色」：
 * 每个角色可选择默认 / 赤红 / 霜蓝 / 鎏金 / 翠绿五种外观，选择结果按角色 id 保存在
 * 客户端配置 {@code config/strinova-client.json}，选角界面立绘、头像与 HUD 头像会按配色染色。</p>
 *
 * <p>染色通过 {@link RenderSystem#setShaderColor} 实现，只影响贴图绘制，不影响 UI 文字/背景；
 * 默认外观使用白色（不改变原图）。后续若接入官方皮肤贴图，可在此基础上增加贴图替换。</p>
 ⁠​‌​​​‍​‌​​‍​​​‍‍‌‍​​‌‍‌‌​‌‌‌‌‌​‍​‌‌‍​‍‍‍‍​​​‌‍‌‍​​‌‌‌​‌​​​‍‌​‍‍​‍​​​‌‌‌‌‌​​​‌‍​​​​​‍​‍​‌‌​​​​​‌‍​​​​‌‌​‍‍‍‍‌​‍‌​‌​​‌‍​​​​​‌‍‌​​‍‌‌‍‌⁡*/
public final class StrinovaAgentAppearance {

    /** 一种外观配色。{@code tint} 为 RGB 乘算色，{@code accent} 为 UI 强调色（0=沿用角色定位色）。 */
    public record Preset(String id, String nameKey, int tint, int accent) {
    }

    /** 外观列表（第一个为默认）。 */
    public static final List<Preset> PRESETS = List.of(
            new Preset("default", "appearance.strinova.default", 0xFFFFFF, 0),
            new Preset("crimson", "appearance.strinova.crimson", 0xFF9A9A, 0xFFBC3B47),
            new Preset("frost", "appearance.strinova.frost", 0x9FC8FF, 0xFF4B77DC),
            new Preset("gold", "appearance.strinova.gold", 0xFFE08A, 0xFFFFD24A),
            new Preset("verdant", "appearance.strinova.verdant", 0x9FFFC0, 0xFF54E0A0)
    );

    private StrinovaAgentAppearance() {
    }

    public static Preset presetById(String id) {
        if (id != null) {
            for (Preset preset : PRESETS) {
                if (preset.id().equals(id)) {
                    return preset;
                }
            }
        }
        return PRESETS.get(0);
    }

    /** 某角色当前选择的外观（未设置时为默认）。 */
    public static Preset forAgentId(String agentId) {
        return presetById(StrinovaHudConfig.get().agentAppearanceId(agentId));
    }

    /** 按角色显示名查外观（HUD 头像只有名字时用）。 */
    public static Preset forAgentName(String agentName) {
        StrinovaAgentRoster.Agent agent = StrinovaAgentRoster.byName(agentName);
        return agent == null ? PRESETS.get(0) : forAgentId(agent.id());
    }

    /** 开始绘制该角色的贴图：设置染色，绘制结束后必须调用 {@link #popTint()}。 */
    public static void pushTint(String agentId) {
        pushTint(forAgentId(agentId));
    }

    /** 开始绘制该名字角色的贴图：设置染色，绘制结束后必须调用 {@link #popTint()}。 */
    public static void pushTintByName(String agentName) {
        pushTint(forAgentName(agentName));
    }

    public static void pushTint(Preset preset) {
        Preset safe = preset == null ? PRESETS.get(0) : preset;
        int color = safe.tint() & 0xFFFFFF;
        RenderSystem.setShaderColor((color >> 16 & 0xFF) / 255.0F,
                (color >> 8 & 0xFF) / 255.0F, (color & 0xFF) / 255.0F, 1.0F);
    }

    /** 恢复默认染色（白色）。 */
    public static void popTint() {
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** 该角色外观的 ARGB 乘算色（用于 HudPainter.textureRegion 的颜色参数）。 */
    public static int tintArgbByName(String agentName) {
        return 0xFF000000 | (forAgentName(agentName).tint() & 0xFFFFFF);
    }

    /** 该角色外观对应的 UI 强调色；0 表示沿用角色定位色。 */
    public static int accentFor(String agentId) {
        return forAgentId(agentId).accent();
    }

    /** 当前选择的外观 id（用于界面展示/持久化）。 */
    public static String selectedId(String agentId) {
        return forAgentId(agentId).id();
    }
}
