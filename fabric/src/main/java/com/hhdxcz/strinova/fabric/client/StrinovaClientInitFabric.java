package com.hhdxcz.strinova.fabric.client;

import com.hhdxcz.strinova.collision.StrinovaCollisionBoxTuning;
import com.hhdxcz.strinova.collision.StrinovaCompoundCollision;
import com.hhdxcz.strinova.net.StrinovaNetwork;
import com.hhdxcz.strinova.paper.WaPaperState;
import com.hhdxcz.strinova.gameplay.StrinovaAirJumpClientState;
import com.hhdxcz.strinova.client.StrinovaClientProfileSync;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import com.hhdxcz.strinova.client.StrinovaAgentSelectScreen;
import com.hhdxcz.strinova.client.StrinovaGrowthScreen;
import com.hhdxcz.strinova.client.StrinovaCollisionMenuScreen;
import com.hhdxcz.strinova.client.StrinovaCombatSettingsScreen;
import com.hhdxcz.strinova.client.StrinovaHudEditorScreen;
import com.hhdxcz.strinova.client.hud.StrinovaHudConfig;
import com.hhdxcz.strinova.client.hud.StrinovaHudRenderer;
import com.hhdxcz.strinova.client.StrinovaBombSiteRenderer;
import com.hhdxcz.strinova.client.hud.StrinovaBombSiteState;

import java.util.List;

public class StrinovaClientInitFabric implements ClientModInitializer {
    /** 加载器适配器：命令树本体在 common/StrinovaClientCommands。 */
    private static final com.hhdxcz.strinova.client.StrinovaClientCommands.Adapter<FabricClientCommandSource> COMMAND_ADAPTER =
            new com.hhdxcz.strinova.client.StrinovaClientCommands.Adapter<>() {
                @Override
                public com.mojang.brigadier.builder.LiteralArgumentBuilder<FabricClientCommandSource> literal(String name) {
                    return ClientCommandManager.literal(name);
                }

                @Override
                public <T> com.mojang.brigadier.builder.RequiredArgumentBuilder<FabricClientCommandSource, T> argument(
                        String name, com.mojang.brigadier.arguments.ArgumentType<T> type) {
                    return ClientCommandManager.argument(name, type);
                }

                @Override
                public void feedback(com.mojang.brigadier.context.CommandContext<FabricClientCommandSource> context,
                                     Component message) {
                    context.getSource().sendFeedback(message);
                }

                @Override
                public void error(com.mojang.brigadier.context.CommandContext<FabricClientCommandSource> context,
                                  Component message) {
                    context.getSource().sendError(message);
                }

                @Override
                public boolean rebindWallKey(String key) {
                    return StrinovaKeyBindings.rebindWallKey(key);
                }
            };

    @Override
    public void onInitializeClient() {
        StrinovaNetwork.initClient();
        // 战斗 HUD：加载本地配置并注册渲染层⁠​‌​​​‍​‌​​‍​​​‍‍‌‍​​‌‍‌‌​‌‌‌‌‌​‍​‌‌‍​‍‍‍‍​​​‌‍‌‍​​‌‌‌​‌​​​‍‌​‍‍​‍​​​‌‌‌‌‌​​​‌‍​​​​​‍​‍​​‍​​‍​‌‍‌​‍​​‌‍​​​‌‌‍​‍‌‍​‍​​​‍‍‍​‌​‌‌‍​‌​‍​‍⁡
        StrinovaHudConfig.load();
        StrinovaHudRenderer.register();
        StrinovaKeyBindings.register();
        // 客户端 tick：进世界首帧 / 选角或成长变化后上报 C2S_PROFILE（角色 + 成长等级）
        ClientTickEvents.END_CLIENT_TICK.register(client -> StrinovaClientProfileSync.tick());
        // 对局流程：选角阶段自动弹出选角界面、换角色下回合生效
        ClientTickEvents.END_CLIENT_TICK.register(com.hhdxcz.strinova.client.StrinovaMatchClientFlow::tick);
        // 公告中心：进入世界后联网检查，有未读公告时自动弹出
        ClientTickEvents.END_CLIENT_TICK.register(com.hhdxcz.strinova.client.StrinovaAnnouncements::tick);
        // 包点高亮框：世界渲染最后阶段绘制圆形/矩形区域
        WorldRenderEvents.AFTER_TRANSLUCENT.register(context -> {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.level == null) {
                return;
            }
            StrinovaBombSiteRenderer.render(context.matrixStack(), context.consumers(),
                    context.camera().getPosition());
            com.hhdxcz.strinova.client.StrinovaRotatedHitboxRenderer.render(context.matrixStack(),
                    context.consumers(), context.camera().getPosition(), context.tickDelta());
        });
        // H4：客户端加入服务器时把本地完整碰撞配置上报给服务端
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            if (client.player != null) {
                StrinovaNetwork.sendCollisionConfig(client.player.getUUID());
            }
            // 进入世界：公告联网检查（首次/新公告才弹）
            com.hhdxcz.strinova.client.StrinovaAnnouncements.onWorldJoin();
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            WaPaperState.clearAll();
            StrinovaAirJumpClientState.clearAll();
            StrinovaCollisionBoxTuning.clearAll();
            StrinovaCompoundCollision.clearAll();
            StrinovaClientProfileSync.reset();
            com.hhdxcz.strinova.client.StrinovaClientNotices.reset();
            com.hhdxcz.strinova.client.StrinovaAnnouncements.reset();
            StrinovaBombSiteState.clear();
        });
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
                com.hhdxcz.strinova.client.StrinovaClientCommands.register(dispatcher, COMMAND_ADAPTER));
    }
}
