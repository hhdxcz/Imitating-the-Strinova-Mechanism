package com.hhdxcz.strinova.client;

import com.hhdxcz.strinova.collision.StrinovaCollisionBoxTuning;
import com.hhdxcz.strinova.collision.StrinovaCompoundCollision;
import com.hhdxcz.strinova.gameplay.StrinovaAirJumpClientState;
import com.hhdxcz.strinova.paper.WaPaperState;
import com.hhdxcz.strinova.client.hud.StrinovaHudRenderer;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.CommandSource;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * `/strinova_client` 客户端命令树（Fabric / Forge 共享）。
 *
 * <p>两个加载器的客户端命令 API 类型不同（Fabric {@code FabricClientCommandSource} / Forge
 * {@code CommandSourceStack}），因此命令树只依赖 Brigadier 泛型 + {@link Adapter}：
 * 加载器只负责提供 literal/argument 构造与 feedback 发送，命令树本身在此处维护，避免两边重复。</p>
 ⁠​‌​​​‍​‌​​‍​​​‍‍‌‍​​‌‍‌‌​‌‌‌‌‌​‍​‌‌‍​‍‍‍‍​​​‌‍‌‍​​‌‌‌​‌​​​‍‌​‍‍​‍​​​‌‌‌‌‌​​​‌‍​​​​​‍​‍‌‌​​​‌​‍‍​​‍‌‍‍‌​‍​‍‌‍​​​‌​‌​​​‌‍‌​​‍​‍​​‌​‍​​⁡*/
public final class StrinovaClientCommands {

    /** 加载器适配器。 */
    public interface Adapter<S> {
        LiteralArgumentBuilder<S> literal(String name);

        <T> RequiredArgumentBuilder<S, T> argument(String name, ArgumentType<T> type);

        void feedback(CommandContext<S> context, Component message);

        void error(CommandContext<S> context, Component message);

        boolean rebindWallKey(String key);
    }

    private static final List<String> WALL_KEY_OPTIONS = List.of(
            "r", "f", "g", "v", "c", "x", "z", "q", "e", "t",
            "1", "2", "3", "4", "5",
            "mouse.3", "mouse.4", "mouse.5",
            "key.keyboard.r", "key.keyboard.f", "key.keyboard.g",
            "default", "reset"
    );

    private StrinovaClientCommands() {
    }

    private static <S> SuggestionProvider<S> wallKeySuggestions() {
        return (context, builder) -> {
            String remaining = builder.getRemainingLowerCase();
            for (String option : WALL_KEY_OPTIONS) {
                if (option.contains(remaining)) {
                    builder.suggest(option);
                }
            }
            return builder.buildFuture();
        };
    }

    /** 注册 `/strinova_client` 命令树；dispatcher 的 source 类型由加载器适配器决定。 */
    public static <S> void register(CommandDispatcher<S> dispatcher, Adapter<S> adapter) {
        var root = adapter.literal("strinova_client")
        .then(adapter.literal("edit_collision")
                .executes(ctx -> {
                    Minecraft client = Minecraft.getInstance();
                    if (client.player != null) {
                        client.tell(() -> client.setScreen(new StrinovaCollisionMenuScreen(client.screen, client.player)));
                        return 1;
                    }
                    adapter.feedback(ctx, Component.translatable("command.strinova.client.no_player"));
                    return 0;
                }))
        .then(adapter.literal("key")
                .then(adapter.literal("wall")
                        .then(adapter.argument("key", StringArgumentType.word())
                                .suggests(wallKeySuggestions())
                                .executes(ctx -> {
                                    String key = StringArgumentType.getString(ctx, "key");
                                    boolean ok = adapter.rebindWallKey(key);
                                    adapter.feedback(ctx, Component.translatable(ok ? "command.strinova.wall_key_set" : "command.strinova.wall_key_invalid"));
                                    return ok ? 1 : 0;
                                }))))
        .then(adapter.literal("hud")
                .executes(ctx -> {
                    Minecraft client = Minecraft.getInstance();
                    client.tell(() -> client.setScreen(new StrinovaCombatSettingsScreen(client.screen)));
                    return 1;
                })
                .then(adapter.literal("editor")
                        .executes(ctx -> {
                            Minecraft client = Minecraft.getInstance();
                            client.tell(() -> client.setScreen(new StrinovaHudEditorScreen(client.screen)));
                            return 1;
                        }))
                .then(adapter.literal("mock")
                        .executes(ctx -> {
                            boolean on = StrinovaHudRenderer.toggleMock();
                            adapter.feedback(ctx, Component.translatable(on
                                    ? "config.strinova.hud.mock.on"
                                    : "config.strinova.hud.mock.off"));
                            return 1;
                        }))
                .then(adapter.literal("test")
                        .executes(ctx -> {
                            StrinovaHudRenderer.triggerTestHit();
                            StrinovaHudRenderer.triggerTestKill();
                            adapter.feedback(ctx, Component.translatable("config.strinova.hud.mock.test"));
                            return 1;
                        })))
        .then(adapter.literal("agent")
                .executes(ctx -> {
                    Minecraft client = Minecraft.getInstance();
                    client.tell(() -> client.setScreen(new StrinovaAgentSelectScreen(client.screen)));
                    return 1;
                })
                .then(adapter.literal("edit")
                        .executes(ctx -> {
                            Minecraft client = Minecraft.getInstance();
                            client.tell(() -> client.setScreen(
                                    new com.hhdxcz.strinova.client.StrinovaAgentSelectEditScreen(client.screen)));
                            return 1;
                        }))
                .then(adapter.literal("export")
                        .executes(ctx -> {
                            adapter.feedback(ctx, Component.literal(
                                    com.hhdxcz.strinova.client.StrinovaUiConfigActions.exportSelect()));
                            return 1;
                        }))
                .then(adapter.literal("import")
                        .executes(ctx -> {
                            adapter.feedback(ctx, Component.literal(
                                    com.hhdxcz.strinova.client.StrinovaUiConfigActions.importSelect()));
                            return 1;
                        }))
                .then(adapter.literal("values")
                        .executes(ctx -> {
                            adapter.feedback(ctx, Component.literal(
                                    com.hhdxcz.strinova.client.StrinovaUiConfigActions.valuesSelect()));
                            return 1;
                        })))
        .then(adapter.literal("growth")
                .executes(ctx -> {
                    Minecraft client = Minecraft.getInstance();
                    client.tell(() -> client.setScreen(new StrinovaGrowthScreen(client.screen)));
                    return 1;
                })
                .then(adapter.literal("edit")
                        .executes(ctx -> {
                            Minecraft client = Minecraft.getInstance();
                            client.tell(() -> client.setScreen(
                                    new com.hhdxcz.strinova.client.StrinovaGrowthEditScreen(client.screen)));
                            return 1;
                        }))
                .then(adapter.literal("export")
                        .executes(ctx -> {
                            adapter.feedback(ctx, Component.literal(
                                    com.hhdxcz.strinova.client.StrinovaUiConfigActions.exportGrowth()));
                            return 1;
                        }))
                .then(adapter.literal("import")
                        .executes(ctx -> {
                            adapter.feedback(ctx, Component.literal(
                                    com.hhdxcz.strinova.client.StrinovaUiConfigActions.importGrowth()));
                            return 1;
                        }))
                .then(adapter.literal("values")
                        .executes(ctx -> {
                            adapter.feedback(ctx, Component.literal(
                                    com.hhdxcz.strinova.client.StrinovaUiConfigActions.valuesGrowth()));
                            return 1;
                        }))
                .then(adapter.literal("points")
                        .executes(ctx -> {
                            adapter.feedback(ctx, Component.translatable("command.strinova.growth.energy_current",
                                            com.hhdxcz.strinova.client.hud.StrinovaGrowthState.energyPoints(),
                                            com.hhdxcz.strinova.client.hud.StrinovaHudConfig.get().growthEnergyPoints));
                            return 1;
                        })
                        .then(adapter.argument("value",
                                        com.mojang.brigadier.arguments.IntegerArgumentType.integer(0, 9999))
                                .executes(ctx -> {
                                    int value = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "value");
                                    com.hhdxcz.strinova.client.hud.StrinovaHudConfig config =
                                            com.hhdxcz.strinova.client.hud.StrinovaHudConfig.get();
                                    config.growthEnergyPoints = value;
                                    config.save();
                                    com.hhdxcz.strinova.client.hud.StrinovaGrowthState.setEnergyPoints(value);
                                    adapter.feedback(ctx, Component.translatable("command.strinova.growth.energy_set", value));
                                    return 1;
                                })))
                .then(adapter.literal("reset")
                        .executes(ctx -> {
                            com.hhdxcz.strinova.client.hud.StrinovaGrowthState.reset();
                            adapter.feedback(ctx, Component.translatable("command.strinova.growth.energy_reset",
                                    com.hhdxcz.strinova.client.hud.StrinovaGrowthState.energyPoints()));
                            return 1;
                        })))
        .then(adapter.literal("topbar")
                .executes(ctx -> {
                    Minecraft client = Minecraft.getInstance();
                    client.tell(() -> client.setScreen(
                            new com.hhdxcz.strinova.client.StrinovaMatchHeaderEditorScreen(client.screen)));
                    return 1;
                }))
        .then(adapter.literal("scoreboard")
                .executes(ctx -> {
                    Minecraft client = Minecraft.getInstance();
                    client.tell(() -> client.setScreen(
                            new com.hhdxcz.strinova.client.StrinovaScoreboardEditorScreen(client.screen)));
                    return 1;
                })
                .then(adapter.literal("style")
                        .executes(ctx -> {
                            Minecraft client = Minecraft.getInstance();
                            client.tell(() -> client.setScreen(
                                    new com.hhdxcz.strinova.client.StrinovaScoreboardStyleScreen(client.screen)));
                            return 1;
                        }))
                .then(adapter.literal("export")
                        .executes(ctx -> {
                            Minecraft client = Minecraft.getInstance();
                            com.hhdxcz.strinova.client.hud.StrinovaHudConfig config =
                                    com.hhdxcz.strinova.client.hud.StrinovaHudConfig.get();
                            String json = config.scoreboardExportJson();
                            java.nio.file.Path path =
                                    com.hhdxcz.strinova.client.hud.StrinovaHudConfig.scoreboardExportPath();
                            try {
                                java.nio.file.Files.createDirectories(path.getParent());
                                java.nio.file.Files.writeString(path, json, java.nio.charset.StandardCharsets.UTF_8);
                            } catch (Exception e) {
                                adapter.feedback(ctx, Component.translatable("command.strinova.scoreboard.write_failed", e.getMessage()));
                            }
                            if (client.keyboardHandler != null) {
                                client.keyboardHandler.setClipboard(json);
                            }
                            adapter.feedback(ctx, Component.translatable("command.strinova.scoreboard.exported", path.toString()));
                            return 1;
                        }))
                .then(adapter.literal("import")
                        .executes(ctx -> {
                            Minecraft client = Minecraft.getInstance();
                            String clip = "";
                            try {
                                if (client.getWindow() != null) {
                                    clip = org.lwjgl.glfw.GLFW.glfwGetClipboardString(
                                            client.getWindow().getWindow());
                                }
                            } catch (Throwable ignored) {
                            }
                            if (clip == null || clip.isBlank()) {
                                adapter.feedback(ctx, Component.translatable("command.strinova.scoreboard.clipboard_empty"));
                                return 0;
                            }
                            com.hhdxcz.strinova.client.hud.StrinovaHudConfig config =
                                    com.hhdxcz.strinova.client.hud.StrinovaHudConfig.get();
                            if (config.scoreboardImportJson(clip)) {
                                config.save();
                                adapter.feedback(ctx, Component.translatable("command.strinova.scoreboard.imported"));
                                return 1;
                            }
                            adapter.feedback(ctx, Component.translatable("command.strinova.scoreboard.import_invalid"));
                            return 0;
                        }))
                .then(adapter.literal("values")
                        .executes(ctx -> {
                            Minecraft client = Minecraft.getInstance();
                            String values = com.hhdxcz.strinova.client.hud.StrinovaHudConfig.get().scoreboardValuesSummary();
                            String json = com.hhdxcz.strinova.client.hud.StrinovaHudConfig.get().scoreboardValuesJson();
                            if (client.keyboardHandler != null) {
                                client.keyboardHandler.setClipboard(values);
                            }
                            adapter.feedback(ctx, Component.translatable("command.strinova.scoreboard.values_copied"));
                            adapter.feedback(ctx, Component.literal(values));
                            adapter.feedback(ctx, Component.translatable("command.strinova.scoreboard.values_snippet", json));
                            return 1;
                        })))
        .then(adapter.literal("status")
                .executes(ctx -> {
                    Minecraft client = Minecraft.getInstance();
                    var player = client.player;
                    String uuidState = player == null ? "n/a" : ("wall=" + com.hhdxcz.strinova.paper.WaPaperState.isWall(player.getUUID())
                            + ",paper=" + com.hhdxcz.strinova.paper.WaPaperState.isPaper(player.getUUID())
                            + ",fly=" + com.hhdxcz.strinova.paper.WaPaperState.isFly(player.getUUID()));
                    adapter.feedback(ctx, Component.literal(
                            "Strinova: enabled=" + com.hhdxcz.strinova.StrinovaMod.isEnabled()
                                    + " serverHandshake=" + (com.hhdxcz.strinova.StrinovaMod.lastRemoteEnabledMs() != 0L)
                                    + " mock=" + StrinovaHudRenderer.isMockEnabled()
                                    + " match=" + com.hhdxcz.strinova.client.hud.StrinovaHudState.isServerMatchActive()
                                    + " | taczLoaded=" + com.hhdxcz.strinova.client.hud.StrinovaTaczCompat.isTaczLoaded()
                                    + " held=" + com.hhdxcz.strinova.client.hud.StrinovaTaczCompat.heldItemId(player)
                                    + " cam=" + (client.options == null ? "?" : client.options.getCameraType())
                                    + " screen=" + (client.screen != null)
                                    + " hud=" + com.hhdxcz.strinova.client.hud.StrinovaHudConfig.get().hudEnabled
                                    + " scoreboard=" + com.hhdxcz.strinova.client.hud.StrinovaHudConfig.get().scoreboardEnabled
                                    + " yahei=" + com.hhdxcz.strinova.client.hud.StrinovaSystemFontRenderer.isReady()
                                    + " build=" + com.hhdxcz.strinova.StrinovaMod.BUILD_TAG
                                    + " " + uuidState));
                    return 1;
                }))
        .then(adapter.literal("announcement")
                .executes(ctx -> {
                    Minecraft client = Minecraft.getInstance();
                    client.tell(() -> com.hhdxcz.strinova.client.StrinovaAnnouncements.openScreen(client.screen, false));
                    return 1;
                })
                .then(adapter.literal("reset")
                        .executes(ctx -> {
                            com.hhdxcz.strinova.client.StrinovaAnnouncements.clearSeen();
                            adapter.feedback(ctx, Component.translatable("command.strinova.announcements.reset"));
                            return 1;
                        }))
                .then(adapter.literal("fetch")
                        .executes(ctx -> {
                            com.hhdxcz.strinova.client.StrinovaAnnouncements.refreshAsync();
                            adapter.feedback(ctx, Component.translatable("command.strinova.announcements.fetching"));
                            return 1;
                        })))
        .then(adapter.literal("feedback")
                .executes(ctx -> {
                    Minecraft client = Minecraft.getInstance();
                    client.tell(() -> com.hhdxcz.strinova.client.StrinovaFeedback.openScreen(client.screen));
                    return 1;
                })
                .then(adapter.literal("url")
                        .then(adapter.argument("url", StringArgumentType.greedyString())
                                .executes(ctx -> {
                                    String url = StringArgumentType.getString(ctx, "url");
                                    com.hhdxcz.strinova.client.hud.StrinovaHudConfig config =
                                            com.hhdxcz.strinova.client.hud.StrinovaHudConfig.get();
                                    config.feedbackFormspreeUrl = url;
                                    config.save();
                                    adapter.feedback(ctx, com.hhdxcz.strinova.client.StrinovaFeedback.isValidEndpoint(url)
                                                    ? Component.translatable("command.strinova.feedback.endpoint_saved")
                                                    : Component.translatable("command.strinova.feedback.endpoint_invalid"));
                                    return 1;
                                }))));
        dispatcher.register(root);
    }
}
