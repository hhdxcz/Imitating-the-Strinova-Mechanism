package com.hhdxcz.strinova.command;

import com.hhdxcz.strinova.StrinovaMod;
import com.hhdxcz.strinova.collision.StrinovaCollisionBoxTuning;
import com.hhdxcz.strinova.config.StrinovaCommonConfig;
import com.hhdxcz.strinova.gameplay.StrinovaAirJumpRuntime;
import com.hhdxcz.strinova.gameplay.StrinovaAirJumpSettings;
import com.hhdxcz.strinova.gameplay.StrinovaMatchManager;
import com.hhdxcz.strinova.net.StrinovaNetwork;
import com.hhdxcz.strinova.outline.StrinovaOutlineService;
import com.hhdxcz.strinova.paper.StrinovaPaperDamageReduction;
import com.hhdxcz.strinova.paper.StrinovaWallBlacklist;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import net.minecraft.core.registries.BuiltInRegistries;
import com.mojang.brigadier.suggestion.SuggestionProvider;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// 服务端命令注册：提供 /strinova 根命令及其子命令（描边、贴墙、弦化、段跳、碰撞箱等）⁠​‌​​​‍​‌​​‍​​​‍‍‌‍​​‌‍‌‌​‌‌‌‌‌​‍​‌‌‍​‍‍‍‍​​​‌‍‌‍​​‌‌‌​‌​​​‍‌​‍‍​‍​​​‌‌‌‌‌​​​‌‍​​​​​‍​‍‍‌​‍​‌​‍‌‌​‌‌‌‌​​‌‍‍‍‍​​‍‍‍​​‍‌‌‌​​‍‌‍‌​​‍‍‍‍‌⁡
public final class StrinovaServerCommands {
    private static final Map<String, String> OUTLINE_COLOR_OPTIONS = createOutlineColorOptions();

    // 方块名自动补全提供器
    private static final SuggestionProvider<CommandSourceStack> SUGGEST_BLOCKS = (ctx, builder) -> {
        String remaining = builder.getRemaining().toLowerCase();
        BuiltInRegistries.BLOCK.entrySet().forEach(entry -> {
            ResourceLocation id = entry.getKey().location();
            String idStr = id.toString();
            if (idStr.contains(remaining)) {
                builder.suggest(idStr, Component.translatable(entry.getValue().getDescriptionId()));
            }
            String path = id.getPath();
            if (!path.equals(idStr) && path.contains(remaining)) {
                builder.suggest(path, Component.translatable(entry.getValue().getDescriptionId()));
            }
            String display = Component.translatable(entry.getValue().getDescriptionId()).getString();
            if (!display.isBlank() && !display.contains(" ") && display.contains(builder.getRemaining())) {
                builder.suggest(display, Component.literal(idStr));
            }
        });
        return builder.buildFuture();
    };

    // 已列入黑名单的方块自动补全提供器
    private static final SuggestionProvider<CommandSourceStack> SUGGEST_BLACKLISTED_BLOCKS = (ctx, builder) -> {
        String remaining = builder.getRemaining().toLowerCase();
        List<ResourceLocation> list = StrinovaWallBlacklist.get(ctx.getSource().getServer()).list();
        for (ResourceLocation id : list) {
            String idStr = id.toString();
            var block = BuiltInRegistries.BLOCK.get(id);
            String display = block == null ? "" : Component.translatable(block.getDescriptionId()).getString();
            boolean matched = idStr.contains(remaining);
            if (!matched && !display.isBlank() && !display.contains(" ") && display.contains(builder.getRemaining())) {
                matched = true;
            }
            if (!matched) {
                continue;
            }
            if (block == null || block.defaultBlockState().isAir()) {
                builder.suggest(idStr);
            } else {
                builder.suggest(idStr, Component.translatable(block.getDescriptionId()));
                if (!display.isBlank() && !display.contains(" ")) {
                    builder.suggest(display, Component.literal(idStr));
                }
            }
        }
        return builder.buildFuture();
    };

    // 描边颜色自动补全提供器
    private static final SuggestionProvider<CommandSourceStack> SUGGEST_OUTLINE_COLORS = (ctx, builder) -> {
        String remaining = builder.getRemaining().toLowerCase();
        OUTLINE_COLOR_OPTIONS.forEach((key, zh) -> {
            if (key.contains(remaining)) {
                builder.suggest(key, Component.literal(zh));
            }
            if (zh.contains(remaining)) {
                builder.suggest(zh, Component.literal(key));
            }
        });
        if ("gra".contains(remaining)) {
            builder.suggest("gra", Component.literal("gray"));
        }
        return builder.buildFuture();
    };

    private StrinovaServerCommands() {
    }

    // 注册所有 /strinova 子命令
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        var outline = Commands.literal("outline");
        var wall = Commands.literal("wall")
                .requires(source -> source.hasPermission(2));
        var paper = Commands.literal("paper")
                .requires(source -> source.hasPermission(2));
        var jump = Commands.literal("jump");
        var boxPos = Commands.literal("boxpos");
        var boxLen = Commands.literal("boxlen");

        // /strinova outline clear [targets] - 清除玩家描边
        outline.then(Commands.literal("clear")
                .executes(ctx -> {
                    try {
                        ServerPlayer self = ctx.getSource().getPlayerOrException();
                        StrinovaOutlineService.clearOutline(self);
                        ctx.getSource().sendSuccess(() -> Component.literal(Component.translatable("command.strinova.msg.000").getString()), false);
                        return 1;
                    } catch (Exception e) {
                        StrinovaMod.LOGGER.error("Failed to clear outline (self)", e);
                        ctx.getSource().sendFailure(Component.literal(Component.translatable("command.strinova.msg.001").getString()));
                        return 0;
                    }
                })
                .then(Commands.argument("targets", EntityArgument.players())
                        .requires(source -> source.hasPermission(2))
                        .executes(ctx -> {
                            try {
                                Collection<ServerPlayer> players = EntityArgument.getPlayers(ctx, "targets");
                                for (ServerPlayer player : players) {
                                    StrinovaOutlineService.clearOutline(player);
                                }
                                ctx.getSource().sendSuccess(() -> Component.literal(Component.translatable("command.strinova.msg.002").getString() + players.size() + Component.translatable("command.strinova.msg.003").getString()), true);
                                return players.size();
                            } catch (Exception e) {
                                StrinovaMod.LOGGER.error("Failed to clear outline (targets)", e);
                                ctx.getSource().sendFailure(Component.literal(Component.translatable("command.strinova.msg.001").getString()));
                                return 0;
                            }
                        })));

        // /strinova outline off [targets] - 关闭描边（同 clear）
        outline.then(Commands.literal("off")
                .executes(ctx -> {
                    try {
                        ServerPlayer self = ctx.getSource().getPlayerOrException();
                        StrinovaOutlineService.clearOutline(self);
                        ctx.getSource().sendSuccess(() -> Component.literal(Component.translatable("command.strinova.msg.000").getString()), false);
                        return 1;
                    } catch (Exception e) {
                        StrinovaMod.LOGGER.error("Failed to clear outline via off (self)", e);
                        ctx.getSource().sendFailure(Component.literal(Component.translatable("command.strinova.msg.001").getString()));
                        return 0;
                    }
                })
                .then(Commands.argument("targets", EntityArgument.players())
                        .requires(source -> source.hasPermission(2))
                        .executes(ctx -> {
                            try {
                                Collection<ServerPlayer> players = EntityArgument.getPlayers(ctx, "targets");
                                for (ServerPlayer player : players) {
                                    StrinovaOutlineService.clearOutline(player);
                                }
                                ctx.getSource().sendSuccess(() -> Component.literal(Component.translatable("command.strinova.msg.002").getString() + players.size() + Component.translatable("command.strinova.msg.003").getString()), true);
                                return players.size();
                            } catch (Exception e) {
                                StrinovaMod.LOGGER.error("Failed to clear outline via off (targets)", e);
                                ctx.getSource().sendFailure(Component.literal(Component.translatable("command.strinova.msg.001").getString()));
                                return 0;
                            }
                        })));

        // /strinova outline <颜色> - 设置自己的描边颜色
        for (Map.Entry<String, String> entry : OUTLINE_COLOR_OPTIONS.entrySet()) {
            String color = entry.getKey();
            String zh = entry.getValue();
            outline.then(Commands.literal(color)
                    .executes(ctx -> setOutlineColorSelf(ctx, color, zh)));
            outline.then(Commands.literal(zh)
                    .executes(ctx -> setOutlineColorSelf(ctx, color, zh)));
        }

        // /strinova outline <color> - 通过字符串参数指定颜色
        outline.then(Commands.argument("color", StringArgumentType.word())
                .suggests(SUGGEST_OUTLINE_COLORS)
                .executes(ctx -> {
                    try {
                        ServerPlayer self = ctx.getSource().getPlayerOrException();
                        String color = StringArgumentType.getString(ctx, "color");
                        boolean ok = StrinovaOutlineService.setOutline(self, color);
                        if (!ok) {
                            ctx.getSource().sendFailure(Component.literal(Component.translatable("command.strinova.msg.004").getString()));
                            return 0;
                        }
                        ctx.getSource().sendSuccess(() -> Component.literal(Component.translatable("command.strinova.msg.005").getString() + color), false);
                        return 1;
                    } catch (Exception e) {
                        StrinovaMod.LOGGER.error("Failed to set outline (self)", e);
                        ctx.getSource().sendFailure(Component.literal(Component.translatable("command.strinova.msg.006").getString()));
                        return 0;
                    }
                }));

        // /strinova outline set <targets> <color> - 设置指定玩家的描边颜色（需权限）
        LiteralArgumentBuilder<CommandSourceStack> outlineSet = Commands.literal("set")
                .requires(source -> source.hasPermission(2));
        RequiredArgumentBuilder<CommandSourceStack, ?> outlineSetTargets = Commands.argument("targets", EntityArgument.players());
        for (Map.Entry<String, String> entry : OUTLINE_COLOR_OPTIONS.entrySet()) {
            String color = entry.getKey();
            String zh = entry.getValue();
            outlineSetTargets.then(Commands.literal(color)
                    .executes(ctx -> setOutlineColorTargets(ctx, color, zh)));
            outlineSetTargets.then(Commands.literal(zh)
                    .executes(ctx -> setOutlineColorTargets(ctx, color, zh)));
        }
        outlineSetTargets.then(Commands.argument("color", StringArgumentType.word())
                .suggests(SUGGEST_OUTLINE_COLORS)
                .executes(ctx -> {
                    try {
                        Collection<ServerPlayer> players = EntityArgument.getPlayers(ctx, "targets");
                        String color = StringArgumentType.getString(ctx, "color");
                        int ok = 0;
                        for (ServerPlayer player : players) {
                            if (StrinovaOutlineService.setOutline(player, color)) {
                                ok++;
                            }
                        }
                        if (ok == 0) {
                            ctx.getSource().sendFailure(Component.literal(Component.translatable("command.strinova.msg.004").getString()));
                            return 0;
                        }
                        int finalOk = ok;
                        ctx.getSource().sendSuccess(() -> Component.literal(Component.translatable("command.strinova.msg.005").getString() + color + "：" + finalOk + Component.translatable("command.strinova.msg.003").getString()), true);
                        return ok;
                    } catch (Exception e) {
                        StrinovaMod.LOGGER.error("Failed to set outline (targets)", e);
                        ctx.getSource().sendFailure(Component.literal(Component.translatable("command.strinova.msg.006").getString()));
                        return 0;
                    }
                }));
        outlineSet.then(outlineSetTargets);
        outline.then(outlineSet);

        // /strinova wall blacklist add/remove/clear/import/list - 管理禁止贴墙方块名单
        wall.then(Commands.literal("blacklist")
                .then(Commands.literal("add")
                        .then(Commands.argument("block", StringArgumentType.greedyString())
                                .suggests(SUGGEST_BLOCKS)
                                .executes(ctx -> {
                                    try {
                                        String raw = StringArgumentType.getString(ctx, "block");
                                        ResourceLocation id = resolveBlockId(raw);
                                        if (id == null) {
                                            ctx.getSource().sendFailure(Component.literal(Component.translatable("command.strinova.msg.008").getString() + raw + Component.translatable("command.strinova.msg.007").getString()));
                                            return 0;
                                        }
                                        boolean changed = StrinovaWallBlacklist.get(ctx.getSource().getServer()).add(id);
                                        if (changed) {
                                            StrinovaNetwork.broadcastBlacklist(ctx.getSource().getServer());
                                        }
                                        ctx.getSource().sendSuccess(() -> Component.literal(changed
                                                ? Component.translatable("command.strinova.msg.009").getString() + id
                                                : Component.translatable("command.strinova.msg.010").getString() + id), true);
                                        return changed ? 1 : 0;
                                    } catch (Exception e) {
                                        StrinovaMod.LOGGER.error("Failed to add wall blacklist block", e);
                                        ctx.getSource().sendFailure(Component.literal(Component.translatable("command.strinova.msg.011").getString()));
                                        return 0;
                                    }
                                })))
                .then(Commands.literal("remove")
                        .then(Commands.argument("block", StringArgumentType.greedyString())
                                .suggests(SUGGEST_BLACKLISTED_BLOCKS)
                                .executes(ctx -> {
                                    try {
                                        String raw = StringArgumentType.getString(ctx, "block");
                                        ResourceLocation id = resolveBlockId(raw);
                                        if (id == null) {
                                            ctx.getSource().sendFailure(Component.literal(Component.translatable("command.strinova.msg.008").getString() + raw + Component.translatable("command.strinova.msg.007").getString()));
                                            return 0;
                                        }
                                        boolean changed = StrinovaWallBlacklist.get(ctx.getSource().getServer()).remove(id);
                                        if (changed) {
                                            StrinovaNetwork.broadcastBlacklist(ctx.getSource().getServer());
                                        }
                                        ctx.getSource().sendSuccess(() -> Component.literal(changed
                                                ? Component.translatable("command.strinova.msg.012").getString() + id
                                                : Component.translatable("command.strinova.msg.013").getString() + id), true);
                                        return changed ? 1 : 0;
                                    } catch (Exception e) {
                                        StrinovaMod.LOGGER.error("Failed to remove wall blacklist block", e);
                                        ctx.getSource().sendFailure(Component.literal(Component.translatable("command.strinova.msg.014").getString()));
                                        return 0;
                                    }
                                })))
                .then(Commands.literal("clear")
                        .executes(ctx -> {
                            try {
                                int removed = StrinovaWallBlacklist.get(ctx.getSource().getServer()).clear();
                                if (removed > 0) {
                                    StrinovaNetwork.broadcastBlacklist(ctx.getSource().getServer());
                                }
                                ctx.getSource().sendSuccess(() -> Component.literal(Component.translatable("command.strinova.msg.015").getString() + removed + Component.translatable("command.strinova.msg.016").getString()), true);
                                return removed;
                            } catch (Exception e) {
                                StrinovaMod.LOGGER.error("Failed to clear wall blacklist", e);
                                ctx.getSource().sendFailure(Component.literal(Component.translatable("command.strinova.msg.017").getString()));
                                return 0;
                            }
                        }))
                .then(Commands.literal("list")
                        .executes(ctx -> {
                            try {
                                List<ResourceLocation> list = StrinovaWallBlacklist.get(ctx.getSource().getServer()).list();
                                if (list.isEmpty()) {
                                    ctx.getSource().sendSuccess(() -> Component.literal(Component.translatable("command.strinova.msg.086").getString()), false);
                                    return 0;
                                }
                                list.sort(ResourceLocation::compareTo);
                                int limit = 20;
                                int shown = Math.min(limit, list.size());
                                StringBuilder sb = new StringBuilder();
                                for (int i = 0; i < shown; i++) {
                                    if (i > 0) {
                                        sb.append(", ");
                                    }
                                    sb.append(list.get(i));
                                }
                                if (list.size() > limit) {
                                    sb.append(Component.translatable("command.strinova.msg.018").getString()).append(list.size()).append(Component.translatable("command.strinova.msg.019").getString());
                                }
                                String out = sb.toString();
                                ctx.getSource().sendSuccess(() -> Component.literal(out), false);
                                return list.size();
                            } catch (Exception e) {
                                StrinovaMod.LOGGER.error("Failed to list wall blacklist", e);
                                ctx.getSource().sendFailure(Component.literal(Component.translatable("command.strinova.msg.020").getString()));
                                return 0;
                            }
                        }))
                .then(Commands.literal("import")
                        .then(Commands.argument("code", StringArgumentType.greedyString())
                                .executes(ctx -> {
                                    try {
                                        String raw = StringArgumentType.getString(ctx, "code");
                                        List<ResourceLocation> ids = StrinovaWallBlacklist.decodeShareCode(raw);
                                        if (ids == null) {
                                            ctx.getSource().sendFailure(Component.literal(Component.translatable("command.strinova.msg.021").getString()));
                                            return 0;
                                        }
                                        int count = StrinovaWallBlacklist.get(ctx.getSource().getServer()).replace(ids);
                                        StrinovaNetwork.broadcastBlacklist(ctx.getSource().getServer());
                                        ctx.getSource().sendSuccess(() -> Component.literal(Component.translatable("command.strinova.msg.022").getString() + count + Component.translatable("command.strinova.msg.016").getString()), true);
                                        return count;
                                    } catch (Exception e) {
                                        StrinovaMod.LOGGER.error("Failed to import wall blacklist", e);
                                        ctx.getSource().sendFailure(Component.literal(Component.translatable("command.strinova.msg.023").getString()));
                                        return 0;
                                    }
                                }))));

        // /strinova paper damage_reduction get/set - 查询/设置弦化减伤倍率
        paper.then(Commands.literal("damage_reduction")
                .then(Commands.literal("get")
                        .executes(ctx -> {
                            try {
                                double v = StrinovaPaperDamageReduction.get();
                                ctx.getSource().sendSuccess(() -> Component.literal(Component.translatable("command.strinova.msg.024").getString() + v), false);
                                return 1;
                            } catch (Exception e) {
                                StrinovaMod.LOGGER.error("Failed to get paper damage reduction", e);
                                ctx.getSource().sendFailure(Component.literal(Component.translatable("command.strinova.msg.025").getString()));
                                return 0;
                            }
                        }))
                .then(Commands.argument("value", DoubleArgumentType.doubleArg(0.0D, 1.0D))
                        .executes(ctx -> {
                            try {
                                double raw = DoubleArgumentType.getDouble(ctx, "value");
                                StrinovaCommonConfig.ConfigData next = StrinovaCommonConfig.snapshot();
                                next.paperDamageReduction = raw;
                                StrinovaCommonConfig.update(next);
                                double v = StrinovaPaperDamageReduction.get();
                                ctx.getSource().sendSuccess(() -> Component.literal(Component.translatable("command.strinova.msg.026").getString() + v), true);
                                return 1;
                            } catch (Exception e) {
                                StrinovaMod.LOGGER.error("Failed to set paper damage reduction", e);
                                ctx.getSource().sendFailure(Component.literal(Component.translatable("command.strinova.msg.027").getString()));
                                return 0;
                            }
                        })));

        // /strinova jump get - 查询当前段跳次数
        jump.then(Commands.literal("get")
                .executes(ctx -> {
                    try {
                        ServerPlayer self = ctx.getSource().getPlayerOrException();
                        int extra = StrinovaAirJumpSettings.get(ctx.getSource().getServer()).getExtraJumps(self.getUUID());
                        if (extra == StrinovaAirJumpSettings.INFINITE_EXTRA_JUMPS) {
                            ctx.getSource().sendSuccess(() -> Component.literal(Component.translatable("command.strinova.msg.028").getString()), false);
                            return 1;
                        }
                        int segments = extra + 1;
                        ctx.getSource().sendSuccess(() -> Component.literal(Component.translatable("command.strinova.msg.029").getString() + segments + Component.translatable("command.strinova.msg.030").getString() + extra + "）"), false);
                        return 1;
                    } catch (Exception e) {
                        StrinovaMod.LOGGER.error("Failed to get air jump segments", e);
                        ctx.getSource().sendFailure(Component.literal(Component.translatable("command.strinova.msg.031").getString()));
                        return 0;
                    }
                }));

        // /strinova jump set - 设置段跳次数
        int maxSegments = StrinovaAirJumpSettings.MAX_EXTRA_JUMPS + 1;
        jump.then(Commands.literal("set")
                .then(Commands.argument("segments", IntegerArgumentType.integer(1, maxSegments))
                        .executes(ctx -> {
                            try {
                                ServerPlayer self = ctx.getSource().getPlayerOrException();
                                int segments = IntegerArgumentType.getInteger(ctx, "segments");
                                int extra = Math.max(0, segments - 1);
                                var server = ctx.getSource().getServer();
                                StrinovaAirJumpSettings.get(server).setExtraJumps(self.getUUID(), extra);
                                StrinovaAirJumpRuntime.reset(self.getUUID());
                                StrinovaNetwork.sendAirJumpSync(self, self.getUUID(), extra);
                                ctx.getSource().sendSuccess(() -> Component.literal(Component.translatable("command.strinova.msg.032").getString() + segments), false);
                                return 1;
                            } catch (Exception e) {
                                StrinovaMod.LOGGER.error("Failed to set air jump segments (self)", e);
                                ctx.getSource().sendFailure(Component.literal(Component.translatable("command.strinova.msg.033").getString()));
                                return 0;
                            }
                        }))
                .then(Commands.argument("targets", EntityArgument.players())
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.literal("ALL")
                                .executes(ctx -> {
                                    try {
                                        Collection<ServerPlayer> players = EntityArgument.getPlayers(ctx, "targets");
                                        int extra = StrinovaAirJumpSettings.INFINITE_EXTRA_JUMPS;
                                        var server = ctx.getSource().getServer();
                                        StrinovaAirJumpSettings settings = StrinovaAirJumpSettings.get(server);
                                        int affected = 0;
                                        for (ServerPlayer player : players) {
                                            settings.setExtraJumps(player.getUUID(), extra);
                                            StrinovaAirJumpRuntime.reset(player.getUUID());
                                            StrinovaNetwork.sendAirJumpSync(player, player.getUUID(), extra);
                                            affected++;
                                        }
                                        int finalAffected = affected;
                                        ctx.getSource().sendSuccess(() -> Component.literal(Component.translatable("command.strinova.msg.034").getString() + finalAffected + Component.translatable("command.strinova.msg.035").getString()), true);
                                        return affected;
                                    } catch (Exception e) {
                                        StrinovaMod.LOGGER.error("Failed to set air jump segments ALL (targets)", e);
                                        ctx.getSource().sendFailure(Component.literal(Component.translatable("command.strinova.msg.033").getString()));
                                        return 0;
                                    }
                                }))
                        .then(Commands.argument("segments", IntegerArgumentType.integer(1, maxSegments))
                                .executes(ctx -> {
                                    try {
                                        Collection<ServerPlayer> players = EntityArgument.getPlayers(ctx, "targets");
                                        int segments = IntegerArgumentType.getInteger(ctx, "segments");
                                        int extra = Math.max(0, segments - 1);
                                        var server = ctx.getSource().getServer();
                                        StrinovaAirJumpSettings settings = StrinovaAirJumpSettings.get(server);
                                        int changed = 0;
                                        for (ServerPlayer player : players) {
                                            boolean ok = settings.setExtraJumps(player.getUUID(), extra);
                                            StrinovaAirJumpRuntime.reset(player.getUUID());
                                            StrinovaNetwork.sendAirJumpSync(player, player.getUUID(), extra);
                                            if (ok) {
                                                changed++;
                                            }
                                        }
                                        int finalChanged = changed;
                                        ctx.getSource().sendSuccess(() -> Component.literal(Component.translatable("command.strinova.msg.032").getString() + segments + Component.translatable("command.strinova.msg.036").getString() + finalChanged + Component.translatable("command.strinova.msg.035").getString()), true);
                                        return changed;
                                    } catch (Exception e) {
                                        StrinovaMod.LOGGER.error("Failed to set air jump segments (targets)", e);
                                        ctx.getSource().sendFailure(Component.literal(Component.translatable("command.strinova.msg.033").getString()));
                                        return 0;
                                    }
                                }))));

        double boxMin = -8.0D;
        double boxMax = 8.0D;

        // /strinova boxpos reset/sync/fly - 重置/设置碰撞箱位置偏移
        boxPos.then(Commands.literal("reset")
                .executes(ctx -> {
                    try {
                        ServerPlayer self = ctx.getSource().getPlayerOrException();
                        StrinovaCollisionBoxTuning.setSyncOffset(self.getUUID(), 0.0D, 0.0D, 0.0D);
                        StrinovaCollisionBoxTuning.setFlyOffset(self.getUUID(), 0.0D, 0.0D, 0.0D);
                        self.refreshDimensions();
                        StrinovaNetwork.broadcastCollisionConfig(ctx.getSource().getServer(), self.getUUID());
                        ctx.getSource().sendSuccess(() -> Component.literal(Component.translatable("command.strinova.msg.037").getString()), false);
                        return 1;
                    } catch (Exception e) {
                        StrinovaMod.LOGGER.error("Failed to reset collision box offsets (self)", e);
                        ctx.getSource().sendFailure(Component.literal(Component.translatable("command.strinova.msg.038").getString()));
                        return 0;
                    }
                })
                .then(Commands.literal("sync")
                        .executes(ctx -> {
                            try {
                                ServerPlayer self = ctx.getSource().getPlayerOrException();
                                StrinovaCollisionBoxTuning.setSyncOffset(self.getUUID(), 0.0D, 0.0D, 0.0D);
                                self.refreshDimensions();
                                StrinovaNetwork.broadcastCollisionConfig(ctx.getSource().getServer(), self.getUUID());
                                ctx.getSource().sendSuccess(() -> Component.literal(Component.translatable("command.strinova.msg.039").getString()), false);
                                return 1;
                            } catch (Exception e) {
                                StrinovaMod.LOGGER.error("Failed to reset collision box sync offset (self)", e);
                                ctx.getSource().sendFailure(Component.literal(Component.translatable("command.strinova.msg.040").getString()));
                                return 0;
                            }
                        }))
                .then(Commands.literal("fly")
                        .executes(ctx -> {
                            try {
                                ServerPlayer self = ctx.getSource().getPlayerOrException();
                                StrinovaCollisionBoxTuning.setFlyOffset(self.getUUID(), 0.0D, 0.0D, 0.0D);
                                self.refreshDimensions();
                                StrinovaNetwork.broadcastCollisionConfig(ctx.getSource().getServer(), self.getUUID());
                                ctx.getSource().sendSuccess(() -> Component.literal(Component.translatable("command.strinova.msg.041").getString()), false);
                                return 1;
                            } catch (Exception e) {
                                StrinovaMod.LOGGER.error("Failed to reset collision box fly offset (self)", e);
                                ctx.getSource().sendFailure(Component.literal(Component.translatable("command.strinova.msg.042").getString()));
                                return 0;
                            }
                        })));

        // /strinova boxpos sync <x> <y> <z> - 设置同步碰撞箱位置偏移
        boxPos.then(Commands.literal("sync")
                .then(Commands.argument("x", DoubleArgumentType.doubleArg(boxMin, boxMax))
                        .then(Commands.argument("y", DoubleArgumentType.doubleArg(boxMin, boxMax))
                                .then(Commands.argument("z", DoubleArgumentType.doubleArg(boxMin, boxMax))
                                        .executes(ctx -> {
                                            try {
                                                ServerPlayer self = ctx.getSource().getPlayerOrException();
                                                double x = DoubleArgumentType.getDouble(ctx, "x");
                                                double y = DoubleArgumentType.getDouble(ctx, "y");
                                                double z = DoubleArgumentType.getDouble(ctx, "z");
                                                StrinovaCollisionBoxTuning.setSyncOffset(self.getUUID(), x, y, z);
                                                StrinovaCollisionBoxTuning.Tuning t = StrinovaCollisionBoxTuning.getSync(self.getUUID());
                                                self.refreshDimensions();
                                                StrinovaNetwork.broadcastCollisionConfig(ctx.getSource().getServer(), self.getUUID());
                                                ctx.getSource().sendSuccess(() -> Component.literal(Component.translatable("command.strinova.msg.043").getString()
                                                        + String.format(java.util.Locale.ROOT, "%.2f", t.offsetX()) + ", "
                                                        + String.format(java.util.Locale.ROOT, "%.2f", t.offsetY()) + ", "
                                                        + String.format(java.util.Locale.ROOT, "%.2f", t.offsetZ()) + ")"), false);
                                                return 1;
                                            } catch (Exception e) {
                                                StrinovaMod.LOGGER.error("Failed to set collision box sync offset (self)", e);
                                                ctx.getSource().sendFailure(Component.literal(Component.translatable("command.strinova.msg.044").getString()));
                                                return 0;
                                            }
                                        })))));

        // /strinova boxpos fly <x> [y] <z> - 设置飘飞碰撞箱位置偏移
        var boxPosFly = Commands.literal("fly");
        var boxPosFlyX = Commands.argument("x", DoubleArgumentType.doubleArg(boxMin, boxMax));
        boxPosFlyX.then(Commands.literal("0")
                .then(Commands.argument("z", DoubleArgumentType.doubleArg(boxMin, boxMax))
                        .executes(ctx -> {
                            try {
                                ServerPlayer self = ctx.getSource().getPlayerOrException();
                                double x = DoubleArgumentType.getDouble(ctx, "x");
                                double z = DoubleArgumentType.getDouble(ctx, "z");
                                StrinovaCollisionBoxTuning.setFlyOffset(self.getUUID(), x, 0.0D, z);
                                StrinovaCollisionBoxTuning.Tuning t = StrinovaCollisionBoxTuning.getFly(self.getUUID());
                                self.refreshDimensions();
                                StrinovaNetwork.broadcastCollisionConfig(ctx.getSource().getServer(), self.getUUID());
                                ctx.getSource().sendSuccess(() -> Component.literal(Component.translatable("command.strinova.msg.045").getString()
                                        + String.format(java.util.Locale.ROOT, "%.2f", t.offsetX()) + ", "
                                        + String.format(java.util.Locale.ROOT, "%.2f", t.offsetY()) + ", "
                                        + String.format(java.util.Locale.ROOT, "%.2f", t.offsetZ()) + ")"), false);
                                return 1;
                            } catch (Exception e) {
                                StrinovaMod.LOGGER.error("Failed to set collision box fly offset (self)", e);
                                ctx.getSource().sendFailure(Component.literal(Component.translatable("command.strinova.msg.046").getString()));
                                return 0;
                            }
                        })));
        boxPosFlyX.then(Commands.argument("y", DoubleArgumentType.doubleArg(boxMin, boxMax))
                .then(Commands.argument("z", DoubleArgumentType.doubleArg(boxMin, boxMax))
                        .executes(ctx -> {
                            try {
                                ServerPlayer self = ctx.getSource().getPlayerOrException();
                                double x = DoubleArgumentType.getDouble(ctx, "x");
                                double y = DoubleArgumentType.getDouble(ctx, "y");
                                double z = DoubleArgumentType.getDouble(ctx, "z");
                                StrinovaCollisionBoxTuning.setFlyOffset(self.getUUID(), x, y, z);
                                StrinovaCollisionBoxTuning.Tuning t = StrinovaCollisionBoxTuning.getFly(self.getUUID());
                                self.refreshDimensions();
                                StrinovaNetwork.broadcastCollisionConfig(ctx.getSource().getServer(), self.getUUID());
                                ctx.getSource().sendSuccess(() -> Component.literal(Component.translatable("command.strinova.msg.045").getString()
                                        + String.format(java.util.Locale.ROOT, "%.2f", t.offsetX()) + ", "
                                        + String.format(java.util.Locale.ROOT, "%.2f", t.offsetY()) + ", "
                                        + String.format(java.util.Locale.ROOT, "%.2f", t.offsetZ()) + ")"), false);
                                return 1;
                            } catch (Exception e) {
                                StrinovaMod.LOGGER.error("Failed to set collision box fly offset (self)", e);
                                ctx.getSource().sendFailure(Component.literal(Component.translatable("command.strinova.msg.046").getString()));
                                return 0;
                            }
                        })));
        boxPosFly.then(boxPosFlyX);
        boxPos.then(boxPosFly);

        // /strinova boxlen sync <x> <y> <z> - 设置同步碰撞箱尺寸增量
        boxLen.then(Commands.literal("sync")
                .then(Commands.argument("x", DoubleArgumentType.doubleArg(boxMin, boxMax))
                        .then(Commands.argument("y", DoubleArgumentType.doubleArg(boxMin, boxMax))
                                .then(Commands.argument("z", DoubleArgumentType.doubleArg(boxMin, boxMax))
                                        .executes(ctx -> {
                                            try {
                                                ServerPlayer self = ctx.getSource().getPlayerOrException();
                                                double x = DoubleArgumentType.getDouble(ctx, "x");
                                                double y = DoubleArgumentType.getDouble(ctx, "y");
                                                double z = DoubleArgumentType.getDouble(ctx, "z");
                                                StrinovaCollisionBoxTuning.setSyncSize(self.getUUID(), x, y, z);
                                                StrinovaCollisionBoxTuning.Tuning t = StrinovaCollisionBoxTuning.getSync(self.getUUID());
                                                self.refreshDimensions();
                                                StrinovaNetwork.broadcastCollisionConfig(ctx.getSource().getServer(), self.getUUID());
                                                ctx.getSource().sendSuccess(() -> Component.literal(Component.translatable("command.strinova.msg.047").getString()
                                                        + String.format(java.util.Locale.ROOT, "%.2f", t.sizeX()) + ", "
                                                        + String.format(java.util.Locale.ROOT, "%.2f", t.sizeY()) + ", "
                                                        + String.format(java.util.Locale.ROOT, "%.2f", t.sizeZ()) + ")"), false);
                                                return 1;
                                            } catch (Exception e) {
                                                StrinovaMod.LOGGER.error("Failed to set collision box sync size (self)", e);
                                                ctx.getSource().sendFailure(Component.literal(Component.translatable("command.strinova.msg.048").getString()));
                                                return 0;
                                            }
                                        })))));

        // /strinova boxlen fly <x> [y] <z> - 设置飘飞碰撞箱尺寸增量
        var boxLenFly = Commands.literal("fly");
        var boxLenFlyX = Commands.argument("x", DoubleArgumentType.doubleArg(boxMin, boxMax));
        boxLenFlyX.then(Commands.literal("0")
                .then(Commands.argument("z", DoubleArgumentType.doubleArg(boxMin, boxMax))
                        .executes(ctx -> {
                            try {
                                ServerPlayer self = ctx.getSource().getPlayerOrException();
                                double x = DoubleArgumentType.getDouble(ctx, "x");
                                double z = DoubleArgumentType.getDouble(ctx, "z");
                                StrinovaCollisionBoxTuning.setFlySize(self.getUUID(), x, 0.0D, z);
                                StrinovaCollisionBoxTuning.Tuning t = StrinovaCollisionBoxTuning.getFly(self.getUUID());
                                self.refreshDimensions();
                                StrinovaNetwork.broadcastCollisionConfig(ctx.getSource().getServer(), self.getUUID());
                                ctx.getSource().sendSuccess(() -> Component.literal(Component.translatable("command.strinova.msg.049").getString()
                                        + String.format(java.util.Locale.ROOT, "%.2f", t.sizeX()) + ", "
                                        + String.format(java.util.Locale.ROOT, "%.2f", t.sizeY()) + ", "
                                        + String.format(java.util.Locale.ROOT, "%.2f", t.sizeZ()) + ")"), false);
                                return 1;
                            } catch (Exception e) {
                                StrinovaMod.LOGGER.error("Failed to set collision box fly size (self)", e);
                                ctx.getSource().sendFailure(Component.literal(Component.translatable("command.strinova.msg.050").getString()));
                                return 0;
                            }
                        })));
        boxLenFlyX.then(Commands.argument("y", DoubleArgumentType.doubleArg(boxMin, boxMax))
                .then(Commands.argument("z", DoubleArgumentType.doubleArg(boxMin, boxMax))
                        .executes(ctx -> {
                            try {
                                ServerPlayer self = ctx.getSource().getPlayerOrException();
                                double x = DoubleArgumentType.getDouble(ctx, "x");
                                double y = DoubleArgumentType.getDouble(ctx, "y");
                                double z = DoubleArgumentType.getDouble(ctx, "z");
                                StrinovaCollisionBoxTuning.setFlySize(self.getUUID(), x, y, z);
                                StrinovaCollisionBoxTuning.Tuning t = StrinovaCollisionBoxTuning.getFly(self.getUUID());
                                self.refreshDimensions();
                                StrinovaNetwork.broadcastCollisionConfig(ctx.getSource().getServer(), self.getUUID());
                                ctx.getSource().sendSuccess(() -> Component.literal(Component.translatable("command.strinova.msg.049").getString()
                                        + String.format(java.util.Locale.ROOT, "%.2f", t.sizeX()) + ", "
                                        + String.format(java.util.Locale.ROOT, "%.2f", t.sizeY()) + ", "
                                        + String.format(java.util.Locale.ROOT, "%.2f", t.sizeZ()) + ")"), false);
                                return 1;
                            } catch (Exception e) {
                                StrinovaMod.LOGGER.error("Failed to set collision box fly size (self)", e);
                                ctx.getSource().sendFailure(Component.literal(Component.translatable("command.strinova.msg.050").getString()));
                                return 0;
                            }
                        })));
        boxLenFly.then(boxLenFlyX);
        boxLen.then(boxLenFly);

        // 注册 /strinova 根命令及其所有子命令
        dispatcher.register(Commands.literal("strinova").then(outline).then(wall).then(paper).then(jump).then(boxPos).then(boxLen)
                .then(Commands.literal("match")
                        .requires(src -> src.hasPermission(2))
                        .then(Commands.literal("start").executes(ctx -> {
                            var server = ctx.getSource().getServer();
                            StrinovaMatchManager.start(server);
                            StrinovaNetwork.forceBroadcastMatchState(server);
                            int select = com.hhdxcz.strinova.config.StrinovaCommonConfig.getMatchSelectSeconds();
                            int prep = com.hhdxcz.strinova.config.StrinovaCommonConfig.getMatchPrepSeconds();
                            int combat = com.hhdxcz.strinova.config.StrinovaCommonConfig.getMatchCombatSeconds();
                            int breakSeconds = com.hhdxcz.strinova.config.StrinovaCommonConfig.getMatchBreakSeconds();
                            int targetWins = com.hhdxcz.strinova.config.StrinovaCommonConfig.getMatchTargetWins();
                            int half = com.hhdxcz.strinova.config.StrinovaCommonConfig.getMatchRoundsPerHalf();
                            ctx.getSource().sendSuccess(() -> Component.literal(Component.translatable("command.strinova.msg.051").getString() + select + Component.translatable("command.strinova.msg.052").getString()
                                    + prep + Component.translatable("command.strinova.msg.054").getString() + combat + Component.translatable("command.strinova.msg.053").getString() + breakSeconds
                                    + Component.translatable("command.strinova.msg.056").getString() + targetWins + Component.translatable("command.strinova.msg.055").getString() + half + Component.translatable("command.strinova.msg.057").getString()), true);
                            return 1;
                        }))
                        .then(Commands.literal("stop").executes(ctx -> {
                            StrinovaMatchManager.stop(ctx.getSource().getServer());
                            StrinovaNetwork.forceBroadcastMatchState(ctx.getSource().getServer());
                            ctx.getSource().sendSuccess(() -> Component.literal(Component.translatable("command.strinova.msg.058").getString()), true);
                            return 1;
                        }))
                        .then(Commands.literal("status").executes(ctx -> {
                            boolean active = StrinovaMatchManager.isActive();
                            String message = active
                                    ? Component.translatable("command.strinova.msg.059").getString() + StrinovaMatchManager.round() + Component.translatable("command.strinova.msg.060").getString()
                                            + StrinovaMatchManager.phase().name().toLowerCase(java.util.Locale.ROOT)
                                            + Component.translatable("command.strinova.msg.061").getString() + StrinovaMatchManager.alliesScore()
                                            + ":" + StrinovaMatchManager.enemiesScore()
                                            + Component.translatable("command.strinova.msg.062").getString() + StrinovaMatchManager.secondsLeft() + Component.translatable("command.strinova.msg.063").getString()
                                            + Component.translatable("command.strinova.msg.064").getString() + (StrinovaMatchManager.alliesAttacking() ? Component.translatable("command.strinova.msg.065").getString() : Component.translatable("command.strinova.msg.066").getString())
                                    : Component.translatable("command.strinova.msg.067").getString();
                            ctx.getSource().sendSuccess(() -> Component.literal(message), false);
                            return 1;
                        }))
                        .then(Commands.literal("skip").executes(ctx -> {
                            // 调试：让当前阶段立即结束（下一秒进入下一阶段）
                            StrinovaMatchManager.skipPhase();
                            StrinovaNetwork.forceBroadcastMatchState(ctx.getSource().getServer());
                            ctx.getSource().sendSuccess(() -> Component.literal(Component.translatable("command.strinova.msg.068").getString()), true);
                            return 1;
                        }))
                        .then(Commands.literal("spawn")
                                .then(Commands.literal("ally").executes(ctx -> setMatchSpawn(ctx, true)))
                                .then(Commands.literal("enemy").executes(ctx -> setMatchSpawn(ctx, false)))
                                .then(Commands.literal("attack").executes(ctx -> setMatchRoleSpawn(ctx, true)))
                                .then(Commands.literal("defend").executes(ctx -> setMatchRoleSpawn(ctx, false)))
                                .then(Commands.literal("clear").executes(ctx -> {
                                    StrinovaMatchManager.clearSpawn(true);
                                    StrinovaMatchManager.clearSpawn(false);
                                    StrinovaMatchManager.clearRoleSpawn(true);
                                    StrinovaMatchManager.clearRoleSpawn(false);
                                    ctx.getSource().sendSuccess(() -> Component.literal(Component.translatable("command.strinova.msg.069").getString()), true);
                                    return 1;
                                })))
                        .then(Commands.literal("site")
                                .then(Commands.literal("add")
                                        .then(Commands.argument("name", StringArgumentType.word())
                                                .executes(ctx -> addMatchSite(ctx, 6.0D))
                                                .then(Commands.argument("radius", DoubleArgumentType.doubleArg(1.0D, 32.0D))
                                                        .executes(ctx -> addMatchSite(ctx, DoubleArgumentType.getDouble(ctx, "radius"))))))
                                .then(Commands.literal("addrect")
                                        .then(Commands.argument("name", StringArgumentType.word())
                                                .then(Commands.argument("width", DoubleArgumentType.doubleArg(1.0D, 64.0D))
                                                        .then(Commands.argument("depth", DoubleArgumentType.doubleArg(1.0D, 64.0D))
                                                                .executes(ctx -> addMatchRectSite(ctx,
                                                                        DoubleArgumentType.getDouble(ctx, "width"),
                                                                        DoubleArgumentType.getDouble(ctx, "depth")))))))
                                .then(Commands.literal("remove")
                                        .then(Commands.argument("name", StringArgumentType.word())
                                                .executes(ctx -> removeMatchSite(ctx))))
                                .then(Commands.literal("list").executes(ctx -> {
                                    var names = StrinovaMatchManager.bombSiteNames();
                                    ctx.getSource().sendSuccess(() -> Component.literal(Component.translatable("command.strinova.msg.070").getString() + names.size() + "）："
                                            + (names.isEmpty() ? Component.translatable("command.strinova.msg.071").getString() : String.join(", ", names))), false);
                                    return 1;
                                }))
                                .then(Commands.literal("clear").executes(ctx -> {
                                    StrinovaMatchManager.clearBombSites();
                                    StrinovaNetwork.broadcastBombSites(ctx.getSource().getServer());
                                    ctx.getSource().sendSuccess(() -> Component.literal(Component.translatable("command.strinova.msg.072").getString()), true);
                                    return 1;
                                }))))
                .then(Commands.literal("enable").requires(src -> src.hasPermission(2)).executes(ctx -> {
                    StrinovaMod.setEnabled(true);
                    // 启用状态由服务端权威下发，客户端据此同步门控按键逻辑
                    StrinovaNetwork.broadcastModEnabled(ctx.getSource().getServer(), true);
                    ctx.getSource().sendSuccess(() -> Component.literal("Strinova mod enabled"), true);
                    return 1;
                }))
                .then(Commands.literal("disable").requires(src -> src.hasPermission(2)).executes(ctx -> {
                    StrinovaMod.setEnabled(false);
                    StrinovaNetwork.broadcastModEnabled(ctx.getSource().getServer(), false);
                    ctx.getSource().sendSuccess(() -> Component.literal("Strinova mod disabled"), true);
                    return 1;
                })));
    }

    // 设置进攻/防守方出生点（/strinova match spawn attack|defend）
    private static int setMatchRoleSpawn(com.mojang.brigadier.context.CommandContext<CommandSourceStack> ctx,
                                         boolean attacker) {
        try {
            ServerPlayer player = ctx.getSource().getPlayerOrException();
            StrinovaMatchManager.setRoleSpawn(player, attacker);
            ctx.getSource().sendSuccess(() -> Component.literal(Component.translatable("command.strinova.msg.073").getString() + (attacker ? Component.translatable("command.strinova.msg.074").getString() : Component.translatable("command.strinova.msg.075").getString())
                    + Component.translatable("command.strinova.msg.076").getString() + String.format(java.util.Locale.ROOT, "%.1f %.1f %.1f",
                    player.getX(), player.getY(), player.getZ())), true);
            return 1;
        } catch (Exception exception) {
            ctx.getSource().sendFailure(Component.literal(Component.translatable("command.strinova.msg.077").getString()));
            return 0;
        }
    }

    // 添加包点（/strinova match site add <name> [radius]）
    private static int addMatchSite(com.mojang.brigadier.context.CommandContext<CommandSourceStack> ctx,
                                    double radius) {
        try {
            ServerPlayer player = ctx.getSource().getPlayerOrException();
            String name = StringArgumentType.getString(ctx, "name");
            if (!StrinovaMatchManager.addBombSite(name, player, radius)) {
                ctx.getSource().sendFailure(Component.literal(Component.translatable("command.strinova.msg.078").getString()));
                return 0;
            }
            StrinovaNetwork.broadcastBombSites(ctx.getSource().getServer());
            ctx.getSource().sendSuccess(() -> Component.literal(Component.translatable("command.strinova.msg.079").getString() + name + Component.translatable("command.strinova.msg.080").getString()
                    + String.format(java.util.Locale.ROOT, "%.1f", radius) + "）"), true);
            return 1;
        } catch (Exception exception) {
            ctx.getSource().sendFailure(Component.literal(Component.translatable("command.strinova.msg.081").getString()));
            return 0;
        }
    }

    // 添加矩形包点（/strinova match site addrect <name> <width> <depth>）
    private static int addMatchRectSite(com.mojang.brigadier.context.CommandContext<CommandSourceStack> ctx,
                                        double width, double depth) {
        try {
            ServerPlayer player = ctx.getSource().getPlayerOrException();
            String name = StringArgumentType.getString(ctx, "name");
            if (!StrinovaMatchManager.addRectBombSite(name, player, width, depth)) {
                ctx.getSource().sendFailure(Component.literal(Component.translatable("command.strinova.site.rect_failed").getString()));
                return 0;
            }
            StrinovaNetwork.broadcastBombSites(ctx.getSource().getServer());
            String yaw = String.format(java.util.Locale.ROOT, "%.0f", player.getYRot());
            ctx.getSource().sendSuccess(() -> Component.translatable("command.strinova.site.rect_added",
                    name, String.format(java.util.Locale.ROOT, "%.1f", width),
                    String.format(java.util.Locale.ROOT, "%.1f", depth), yaw), true);
            return 1;
        } catch (Exception exception) {
            ctx.getSource().sendFailure(Component.literal(Component.translatable("command.strinova.site.rect_failed").getString()));
            return 0;
        }
    }

    // 删除包点（/strinova match site remove <name>）
    private static int removeMatchSite(com.mojang.brigadier.context.CommandContext<CommandSourceStack> ctx) {
        String name = StringArgumentType.getString(ctx, "name");
        if (StrinovaMatchManager.removeBombSite(name)) {
            StrinovaNetwork.broadcastBombSites(ctx.getSource().getServer());
            ctx.getSource().sendSuccess(() -> Component.literal(Component.translatable("command.strinova.msg.082").getString() + name), true);
            return 1;
        }
        ctx.getSource().sendFailure(Component.literal(Component.translatable("command.strinova.msg.083").getString() + name));
        return 0;
    }

    // 设置对局出生点（/strinova match spawn ally|enemy）：把当前玩家坐标存为对应队伍出生点
    private static int setMatchSpawn(com.mojang.brigadier.context.CommandContext<CommandSourceStack> ctx, boolean ally) {
        try {
            ServerPlayer player = ctx.getSource().getPlayerOrException();
            if (!StrinovaMatchManager.setSpawn(player, ally)) {
                ctx.getSource().sendFailure(Component.literal(Component.translatable("command.strinova.msg.084").getString()));
                return 0;
            }
            ctx.getSource().sendSuccess(() -> Component.literal(Component.translatable("command.strinova.msg.073").getString() + (ally ? Component.translatable("command.strinova.msg.065").getString() : Component.translatable("command.strinova.msg.066").getString())
                    + Component.translatable("command.strinova.msg.076").getString() + String.format(java.util.Locale.ROOT, "%.1f %.1f %.1f",
                    player.getX(), player.getY(), player.getZ())), true);
            return 1;
        } catch (Exception exception) {
            ctx.getSource().sendFailure(Component.literal(Component.translatable("command.strinova.msg.077").getString()));
            return 0;
        }
    }

    // 设置自己的描边颜色（通过预设颜色常量）
    private static int setOutlineColorSelf(com.mojang.brigadier.context.CommandContext<CommandSourceStack> ctx, String color, String zh) {
        try {
            ServerPlayer self = ctx.getSource().getPlayerOrException();
            boolean ok = StrinovaOutlineService.setOutline(self, color);
            if (!ok) {
                ctx.getSource().sendFailure(Component.literal(Component.translatable("command.strinova.msg.085").getString()));
                return 0;
            }
            ctx.getSource().sendSuccess(() -> Component.literal(Component.translatable("command.strinova.msg.005").getString() + zh + "（" + color + "）"), false);
            return 1;
        } catch (Exception e) {
            StrinovaMod.LOGGER.error("Failed to set outline (self)", e);
            ctx.getSource().sendFailure(Component.literal(Component.translatable("command.strinova.msg.006").getString()));
            return 0;
        }
    }

    // 设置指定玩家的描边颜色（通过预设颜色常量）
    private static int setOutlineColorTargets(com.mojang.brigadier.context.CommandContext<CommandSourceStack> ctx, String color, String zh) {
        try {
            Collection<ServerPlayer> players = EntityArgument.getPlayers(ctx, "targets");
            int ok = 0;
            for (ServerPlayer player : players) {
                if (StrinovaOutlineService.setOutline(player, color)) {
                    ok++;
                }
            }
            if (ok == 0) {
                ctx.getSource().sendFailure(Component.literal(Component.translatable("command.strinova.msg.085").getString()));
                return 0;
            }
            int finalOk = ok;
            ctx.getSource().sendSuccess(() -> Component.literal(Component.translatable("command.strinova.msg.005").getString() + zh + "（" + color + "）：" + finalOk + Component.translatable("command.strinova.msg.003").getString()), true);
            return ok;
        } catch (Exception e) {
            StrinovaMod.LOGGER.error("Failed to set outline (targets)", e);
            ctx.getSource().sendFailure(Component.literal(Component.translatable("command.strinova.msg.006").getString()));
            return 0;
        }
    }

    // 创建描边颜色选项映射（英文名 -> 中文名）
    private static Map<String, String> createOutlineColorOptions() {
        LinkedHashMap<String, String> map = new LinkedHashMap<>();
        map.put("black", "黑色");
        map.put("dark_red", "深红");
        map.put("dark_gray", "深灰");
        map.put("red", "红色");
        map.put("dark_blue", "深蓝");
        map.put("dark_purple", "深紫");
        map.put("blue", "蓝色");
        map.put("light_purple", "淡紫");
        map.put("dark_green", "深绿");
        map.put("gold", "金色");
        map.put("green", "绿色");
        map.put("yellow", "黄色");
        map.put("dark_aqua", "深青");
        map.put("gray", "灰色");
        map.put("aqua", "青色");
        map.put("white", "白色");
        return map;
    }

    // 解析方块标识符：支持命名空间ID、路径ID、中文方块名
    private static ResourceLocation resolveBlockId(String raw) {
        if (raw == null) {
            return null;
        }
        String s = raw.trim();
        if (s.isEmpty()) {
            return null;
        }
        ResourceLocation direct = ResourceLocation.tryParse(s);
        if (direct != null && BuiltInRegistries.BLOCK.containsKey(direct)) {
            return direct;
        }
        if (!s.contains(":")) {
            ResourceLocation minecraftPath = ResourceLocation.tryParse("minecraft:" + s);
            if (minecraftPath != null && BuiltInRegistries.BLOCK.containsKey(minecraftPath)) {
                return minecraftPath;
            }
        }
        String lower = s.toLowerCase();
        for (var entry : BuiltInRegistries.BLOCK.entrySet()) {
            ResourceLocation id = entry.getKey().location();
            if (id.getPath().equalsIgnoreCase(s) || id.toString().equalsIgnoreCase(s)) {
                return id;
            }
            String display = Component.translatable(entry.getValue().getDescriptionId()).getString();
            if (!display.isBlank() && display.equalsIgnoreCase(s)) {
                return id;
            }
            if (!display.isBlank() && display.toLowerCase().equals(lower)) {
                return id;
            }
        }
        return null;
    }
}