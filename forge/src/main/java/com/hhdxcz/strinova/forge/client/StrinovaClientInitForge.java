package com.hhdxcz.strinova.forge.client;

import com.hhdxcz.strinova.collision.StrinovaCollisionBoxTuning;
import com.hhdxcz.strinova.collision.StrinovaCompoundCollision;
import com.hhdxcz.strinova.net.StrinovaNetwork;
import com.hhdxcz.strinova.paper.WaPaperState;
import com.hhdxcz.strinova.gameplay.StrinovaAirJumpClientState;
import com.hhdxcz.strinova.client.StrinovaClientProfileSync;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.commands.Commands;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.commands.CommandSourceStack;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.event.TickEvent;
import com.hhdxcz.strinova.client.StrinovaAgentSelectScreen;
import com.hhdxcz.strinova.client.StrinovaGrowthScreen;
import com.hhdxcz.strinova.client.StrinovaCollisionMenuScreen;
import com.hhdxcz.strinova.client.StrinovaCombatSettingsScreen;
import com.hhdxcz.strinova.client.StrinovaHudEditorScreen;
import com.hhdxcz.strinova.client.hud.StrinovaHudConfig;
import com.hhdxcz.strinova.client.hud.StrinovaHudRenderer;
import com.hhdxcz.strinova.client.StrinovaBombSiteRenderer;
import com.hhdxcz.strinova.client.hud.StrinovaBombSiteState;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

import java.util.List;

public final class StrinovaClientInitForge {
    /** 加载器适配器：命令树本体在 common/StrinovaClientCommands。 */
    private static final com.hhdxcz.strinova.client.StrinovaClientCommands.Adapter<CommandSourceStack> COMMAND_ADAPTER =
            new com.hhdxcz.strinova.client.StrinovaClientCommands.Adapter<>() {
                @Override
                public com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> literal(String name) {
                    return Commands.literal(name);
                }

                @Override
                public <T> com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, T> argument(
                        String name, com.mojang.brigadier.arguments.ArgumentType<T> type) {
                    return Commands.argument(name, type);
                }

                @Override
                public void feedback(com.mojang.brigadier.context.CommandContext<CommandSourceStack> context,
                                     Component message) {
                    context.getSource().sendSuccess(() -> message, false);
                }

                @Override
                public void error(com.mojang.brigadier.context.CommandContext<CommandSourceStack> context,
                                  Component message) {
                    context.getSource().sendFailure(message);
                }

                @Override
                public boolean rebindWallKey(String key) {
                    return StrinovaKeyBindingsForge.rebindWallKey(key);
                }
            };

    private StrinovaClientInitForge() {
    }

    public static void init() {
        StrinovaNetwork.initClient();
        // 战斗 HUD：加载本地配置并注册渲染层⁠​‌​​​‍​‌​​‍​​​‍‍‌‍​​‌‍‌‌​‌‌‌‌‌​‍​‌‌‍​‍‍‍‍​​​‌‍‌‍​​‌‌‌​‌​​​‍‌​‍‍​‍​​​‌‌‌‌‌​​​‌‍​​​​​‍​‍‌‌​‍​​​‌‍‌​‍​​‌​​‍​‌‍‍​‌​‍‍‍​​​‍‍​​​​​​‍​​‍​‍​⁡
        StrinovaHudConfig.load();
        StrinovaHudRenderer.register();
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        modBus.addListener(StrinovaClientInitForge::onRegisterKeys);
        MinecraftForge.EVENT_BUS.addListener(StrinovaClientInitForge::onRegisterClientCommands);
        // H4：客户端加入服务器时把本地完整碰撞配置上报给服务端
        MinecraftForge.EVENT_BUS.addListener(StrinovaClientInitForge::onClientLogin);
        MinecraftForge.EVENT_BUS.addListener(StrinovaClientInitForge::onClientLogout);
        MinecraftForge.EVENT_BUS.addListener(StrinovaClientInitForge::onRenderLevel);
        // 客户端 tick：进世界首帧 / 选角或成长变化后上报 C2S_PROFILE（角色 + 成长等级）
        MinecraftForge.EVENT_BUS.addListener(StrinovaClientInitForge::onClientTick);
    }

    private static void onRegisterKeys(RegisterKeyMappingsEvent event) {
        StrinovaKeyBindingsForge.register(event);
    }

    private static void onRegisterClientCommands(RegisterClientCommandsEvent event) {
        com.hhdxcz.strinova.client.StrinovaClientCommands.register(event.getDispatcher(), COMMAND_ADAPTER);
    }

    private static void onClientLogin(ClientPlayerNetworkEvent.LoggingIn event) {
        Minecraft client = Minecraft.getInstance();
        if (client.player != null) {
            StrinovaNetwork.sendCollisionConfig(client.player.getUUID());
        }
        // 进入世界：公告联网检查（首次/新公告才弹）
        com.hhdxcz.strinova.client.StrinovaAnnouncements.onWorldJoin();
    }

    private static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        if (client.level == null) {
            return;
        }
        StrinovaBombSiteRenderer.render(event.getPoseStack(), client.renderBuffers().bufferSource(),
                event.getCamera().getPosition());
        com.hhdxcz.strinova.client.StrinovaRotatedHitboxRenderer.render(event.getPoseStack(),
                client.renderBuffers().bufferSource(), event.getCamera().getPosition(),
                event.getPartialTick());
    }

    private static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        WaPaperState.clearAll();
        StrinovaAirJumpClientState.clearAll();
        StrinovaCollisionBoxTuning.clearAll();
        StrinovaCompoundCollision.clearAll();
        StrinovaClientProfileSync.reset();
        com.hhdxcz.strinova.client.StrinovaClientNotices.reset();
        com.hhdxcz.strinova.client.StrinovaAnnouncements.reset();
        StrinovaBombSiteState.clear();
    }

    // 客户端 tick（END 阶段）：档案同步只在每 tick 结束时检查一次，避免同一 tick 重复发包
    private static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            StrinovaClientProfileSync.tick();
            // 对局流程：选角阶段自动弹出选角界面、换角色下回合生效
            com.hhdxcz.strinova.client.StrinovaMatchClientFlow.tick(Minecraft.getInstance());
            // 公告中心：进入世界后联网检查，有未读公告时自动弹出
            com.hhdxcz.strinova.client.StrinovaAnnouncements.tick(Minecraft.getInstance());
            StrinovaKeyBindingsForge.handleSkillKeys(Minecraft.getInstance());
        }
    }
}
