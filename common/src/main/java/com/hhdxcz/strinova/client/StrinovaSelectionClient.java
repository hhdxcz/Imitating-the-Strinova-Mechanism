package com.hhdxcz.strinova.client;

import com.hhdxcz.strinova.client.hud.StrinovaAgentRoster;
import com.hhdxcz.strinova.client.hud.StrinovaHudConfig;
import com.hhdxcz.strinova.client.hud.StrinovaMatchState;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * 选角结果客户端处理：服务端权威选角（{@code s2c_select_agent_result}）。
 *
 * <p>只有收到服务端确认结果时客户端才更新本地选角配置 / 挂起状态，避免客户端单方面改角色。
 * 放在客户端包内，防止网络公共类直接引用 Minecraft 客户端类。</p>
 ⁠​‌​​​‍​‌​​‍​​​‍‍‌‍​​‌‍‌‌​‌‌‌‌‌​‍​‌‌‍​‍‍‍‍​​​‌‍‌‍​​‌‌‌​‌​​​‍‌​‍‍​‍​​​‌‌‌‌‌​​​‌‍​​​​​‍​​​‍‌‍​‌‌​‍‍​‍‍‍​‍​​‌‍​‌​​‌‍‍‍​‌‌​‍‍​‌‍‌​‍​‌‌​​‌⁡*/
public final class StrinovaSelectionClient {

    private StrinovaSelectionClient() {
    }

    /**
     * @param agentId 服务端确认的角色 id（拒绝时为空串）
     * @param applied true = 已立即生效（选角阶段）
     * @param pending true = 已挂起，下一回合预备阶段生效（对局中换人）
     */
    public static void handleResult(String agentId, boolean applied, boolean pending) {
        Minecraft minecraft = Minecraft.getInstance();
        StrinovaAgentRoster.Agent agent = StrinovaAgentRoster.byId(agentId);
        String displayName = agent == null ? agentId : agent.name();
        if (applied) {
            StrinovaHudConfig config = StrinovaHudConfig.get();
            config.selectedAgentId = agentId;
            config.save();
            StrinovaMatchState.setPendingAgentId("");
            StrinovaClientProfileSync.markDirty();
            if (minecraft != null && minecraft.player != null) {
                minecraft.player.displayClientMessage(
                        Component.translatable("hud.strinova.match.agent_locked", displayName), false);
            }
        } else if (pending) {
            StrinovaMatchState.setPendingAgentId(agentId);
            if (minecraft != null && minecraft.player != null) {
                minecraft.player.displayClientMessage(
                        Component.translatable("hud.strinova.match.agent_pending", displayName), false);
            }
        } else if (minecraft != null && minecraft.player != null) {
            minecraft.player.displayClientMessage(
                    Component.translatable("hud.strinova.match.agent_rejected"), true);
        }
    }
}
