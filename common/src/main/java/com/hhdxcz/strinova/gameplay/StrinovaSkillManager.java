package com.hhdxcz.strinova.gameplay;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.hhdxcz.strinova.StrinovaMod;
import com.hhdxcz.strinova.net.StrinovaNetwork;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 角色技能/绝招系统（服务端）。
 *
 * <p>技能数据来自模组内置 wiki 数据（技能名/描述），官方没有公开精确冷却/伤害数值，
 * 因此这里用「描述关键词 + 角色定位」推算效果与数值作为可玩的近似实现：
 * 描述含伤害/攻击→伤害，治疗/恢复→治疗，护盾/护甲→护盾，减速→减速，透视→发光，加速→加速；
 * 战术技能默认 18 秒冷却、主动技能 22 秒冷却，绝招需要满绝招点。</p>
 *
 * <p>槽位约定与 HUD 一致：0 = Q（战术），1 = X（绝招），2 = C（主动/第三技能）。
 * 每回合开始清空冷却；绝招点沿用战斗管理器（造成伤害累积）。</p>
 */
public final class StrinovaSkillManager {

    /** 每 tick 冷却检查/广播不需要，状态由时间戳计算。 */
    private static final Map<UUID, long[]> COOLDOWNS = new ConcurrentHashMap<>();
    private static final Map<String, AgentSkills> PROFILES = new ConcurrentHashMap<>();
    private static volatile boolean loaded;
    /** 状态广播节流：每 server 秒一次。 */
    private static volatile int lastBroadcastSecond = Integer.MIN_VALUE;

    private StrinovaSkillManager() {
    }

    /** 一个技能的可玩近似定义。 */
    public record SkillSpec(String name, String description, int cooldownSeconds, float radius,
                            float damage, float heal, float shield, int slowSeconds,
                            int glowSeconds, int speedSeconds) {
    }

    /** 一名角色三个技能槽。 */
    private record AgentSkills(SkillSpec tactical, SkillSpec ultimate, SkillSpec active) {
        SkillSpec slot(int slot) {
            return switch (slot) {
                case 0 -> tactical;
                case 1 -> ultimate;
                case 2 -> active;
                default -> null;
            };
        }
    }

    // ==================== 技能数据 ====================⁠​‌​​​‍​‌​​‍​​​‍‍‌‍​​‌‍‌‌​‌‌‌‌‌​‍​‌‌‍​‍‍‍‍​​​‌‍‌‍​​‌‌‌​‌​​​‍‌​‍‍​‍​​​‌‌‌‌‌​​​‌‍​​​​​‍​​​‌‌‍​​‍‌‍‌​‍‌​‍‍​‌​‌‌‌​‌‍​‌‍​​‌​‍​‌​​​‍‍​‌​​‌‌⁡

    private static void ensureLoaded() {
        if (loaded) {
            return;
        }
        synchronized (StrinovaSkillManager.class) {
            if (loaded) {
                return;
            }
            try (InputStream input = StrinovaSkillManager.class.getResourceAsStream(
                    "/assets/strinova/data/wiki_zh.json")) {
                if (input != null) {
                    JsonObject root = JsonParser.parseReader(
                            new InputStreamReader(input, StandardCharsets.UTF_8)).getAsJsonObject();
                    JsonElement agentsElement = root.get("agents");
                    if (agentsElement != null) {
                        if (agentsElement.isJsonObject()) {
                            for (Map.Entry<String, JsonElement> entry : agentsElement.getAsJsonObject().entrySet()) {
                                if (!entry.getValue().isJsonObject()) {
                                    continue;
                                }
                                AgentSkills skills = parseAgent(entry.getValue().getAsJsonObject());
                                if (skills != null) {
                                    PROFILES.put(entry.getKey(), skills);
                                }
                            }
                        } else if (agentsElement.isJsonArray()) {
                            // 当前 wiki 数据是数组：[{id, role, skills:{...}}, ...]
                            for (JsonElement element : agentsElement.getAsJsonArray()) {
                                if (!element.isJsonObject()) {
                                    continue;
                                }
                                JsonObject agent = element.getAsJsonObject();
                                String id = string(agent, "id");
                                if (id.isBlank()) {
                                    continue;
                                }
                                AgentSkills skills = parseAgent(agent);
                                if (skills != null) {
                                    PROFILES.put(id, skills);
                                }
                            }
                        }
                    }
                }
            } catch (Throwable throwable) {
                StrinovaMod.LOGGER.warn("Strinova: 技能数据加载失败，使用通用近似技能", throwable);
            }
            loaded = true;
        }
    }

    private static AgentSkills parseAgent(JsonObject agent) {
        String role = string(agent, "role");
        JsonElement skillsElement = agent.get("skills");
        if (skillsElement == null || !skillsElement.isJsonObject()) {
            return null;
        }
        JsonObject skills = skillsElement.getAsJsonObject();
        SkillSpec tactical = parseSkill(0, skills.getAsJsonObject("tactical"), role);
        SkillSpec ultimate = parseSkill(1, skills.getAsJsonObject("ultimate"), role);
        SkillSpec active = parseSkill(2, skills.getAsJsonObject("active"), role);
        return new AgentSkills(tactical, ultimate, active);
    }

    private static SkillSpec parseSkill(int slot, JsonObject skill, String role) {
        String name = skill == null ? "" : string(skill, "name");
        String desc = skill == null ? "" : string(skill, "desc");
        String text = desc == null ? "" : desc;
        boolean damage = containsAny(text, "伤害", "攻击", "爆炸", "炮", "轰", "弹", "命中", "火力");
        boolean heal = containsAny(text, "治疗", "恢复", "回复", "生命", "救援");
        boolean shield = containsAny(text, "护盾", "护甲", "屏障", "抵挡", "护体");
        boolean slow = containsAny(text, "减速", "降低", "禁锢", "眩晕", "控制");
        boolean glow = containsAny(text, "透视", "暴露", "标记", "侦测", "探测", "视野");
        boolean speed = containsAny(text, "加速", "移速", "速度", "冲刺", "机动");
        boolean supportRole = role.contains("守护") || role.contains("支援") || role.contains("控制");

        float radius;
        int cooldown;
        float damageValue = 0.0F;
        float healValue = 0.0F;
        float shieldValue = 0.0F;
        int slowSeconds = 0;
        int glowSeconds = 0;
        int speedSeconds = 0;
        switch (slot) {
            case 0 -> {
                radius = 6.0F;
                cooldown = 18;
                if (damage) {
                    damageValue = 10.0F;
                }
                if (slow) {
                    slowSeconds = 3;
                }
                if (glow) {
                    glowSeconds = 6;
                }
                if (heal) {
                    healValue = 6.0F;
                }
                if (shield) {
                    shieldValue = 6.0F;
                }
                if (damageValue == 0.0F && healValue == 0.0F && shieldValue == 0.0F
                        && slowSeconds == 0 && glowSeconds == 0) {
                    damageValue = 8.0F;
                }
            }
            case 1 -> {
                radius = 10.0F;
                cooldown = 0;
                // 绝招默认给一套“大范围伤害 + 队友增益”的近似效果
                damageValue = damage ? 24.0F : 14.0F;
                healValue = heal ? 12.0F : 8.0F;
                shieldValue = shield ? 14.0F : 8.0F;
                slowSeconds = slow ? 4 : 2;
                glowSeconds = glow ? 8 : 0;
                speedSeconds = speed ? 8 : 5;
            }
            default -> {
                radius = 8.0F;
                cooldown = 22;
                if (damage) {
                    damageValue = 12.0F;
                }
                if (heal) {
                    healValue = 8.0F;
                }
                if (shield) {
                    shieldValue = 8.0F;
                }
                if (slow) {
                    slowSeconds = 2;
                }
                if (glow) {
                    glowSeconds = 5;
                }
                if (speed) {
                    speedSeconds = 5;
                }
                if (damageValue == 0.0F && healValue == 0.0F && shieldValue == 0.0F
                        && speedSeconds == 0 && slowSeconds == 0 && glowSeconds == 0) {
                    if (supportRole) {
                        healValue = 8.0F;
                        shieldValue = 6.0F;
                    } else {
                        speedSeconds = 5;
                    }
                }
            }
        }
        return new SkillSpec(name, desc, cooldown, radius, damageValue, healValue, shieldValue,
                slowSeconds, glowSeconds, speedSeconds);
    }

    /** 某角色某槽位的技能定义；没有数据时返回通用近似技能。 */
    public static SkillSpec skillFor(String agentId, int slot) {
        ensureLoaded();
        AgentSkills skills = PROFILES.get(agentId);
        if (skills != null) {
            SkillSpec spec = skills.slot(slot);
            if (spec != null) {
                return spec;
            }
        }
        return fallback(slot);
    }

    private static SkillSpec fallback(int slot) {
        return switch (slot) {
            case 0 -> new SkillSpec(
                    net.minecraft.network.chat.Component.translatable("skill.strinova.fallback.tactical").getString(),
                    net.minecraft.network.chat.Component.translatable("skill.strinova.fallback.tactical.desc").getString(),
                    18, 6.0F,
                    8.0F, 0.0F, 0.0F, 0, 0, 0);
            case 1 -> new SkillSpec(
                    net.minecraft.network.chat.Component.translatable("skill.strinova.fallback.ultimate").getString(),
                    net.minecraft.network.chat.Component.translatable("skill.strinova.fallback.ultimate.desc").getString(),
                    0, 10.0F,
                    14.0F, 8.0F, 8.0F, 2, 0, 5);
            default -> new SkillSpec(
                    net.minecraft.network.chat.Component.translatable("skill.strinova.fallback.active").getString(),
                    net.minecraft.network.chat.Component.translatable("skill.strinova.fallback.active.desc").getString(),
                    22, 8.0F,
                    0.0F, 8.0F, 6.0F, 0, 0, 0);
        };
    }

    // ==================== 释放 ====================

    /** 客户端按键请求释放技能；返回是否成功释放。 */
    public static boolean cast(ServerPlayer player, int slot) {
        if (player == null) {
            return false;
        }
        if (slot < 0 || slot > 2) {
            return false;
        }
        if (!StrinovaMatchManager.isActive() || StrinovaMatchManager.phase() != StrinovaMatchManager.Phase.COMBAT) {
            player.displayClientMessage(Component.translatable("hud.strinova.skill.need_combat"), true);
            return false;
        }
        UUID playerId = player.getUUID();
        if (playerId == null || !StrinovaMatchManager.isParticipant(playerId)
                || player.isSpectator() || StrinovaMatchManager.isEliminated(playerId)) {
            return false;
        }
        String agentId = StrinovaPlayerProfile.get(playerId).agentId();
        if (agentId == null || agentId.isBlank()) {
            player.displayClientMessage(Component.translatable("hud.strinova.skill.need_agent"), true);
            return false;
        }
        SkillSpec spec = skillFor(agentId, slot);
        float cooldownMultiplier = StrinovaGrowthEffects.skillCooldownMultiplier(playerId);
        float powerMultiplier = StrinovaGrowthEffects.skillPowerMultiplier(playerId);
        long now = System.currentTimeMillis();
        if (slot == 1) {
            if (!StrinovaCombatManager.consumeUltimate(playerId)) {
                player.displayClientMessage(Component.translatable("hud.strinova.skill.ult_not_ready"), true);
                return false;
            }
        } else {
            long[] cooldowns = COOLDOWNS.computeIfAbsent(playerId, key -> new long[3]);
            if (now < cooldowns[slot]) {
                long remain = Math.max(1L, (cooldowns[slot] - now + 999L) / 1000L);
                player.displayClientMessage(Component.translatable("hud.strinova.skill.cooldown", remain), true);
                return false;
            }
            long cooldownMs = Math.max(1000L,
                    Math.round(Math.max(1, spec.cooldownSeconds()) * cooldownMultiplier * 1000.0));
            cooldowns[slot] = now + cooldownMs;
        }
        applyEffect(player, spec, powerMultiplier);
        player.displayClientMessage(Component.translatable("hud.strinova.skill.cast",
                spec.name() == null || spec.name().isBlank() ? Component.translatable("hud.strinova.skill.generic")
                        : spec.name()), true);
        return true;
    }

    /** 应用技能效果（只作用于对局内玩家；队友增益、敌人伤害/控制）。 */
    private static void applyEffect(ServerPlayer caster, SkillSpec spec, float powerMultiplier) {
        ServerLevel level = (ServerLevel) caster.level();
        UUID casterId = caster.getUUID();
        List<ServerPlayer> nearby = level.getEntitiesOfClass(ServerPlayer.class,
                caster.getBoundingBox().inflate(spec.radius()),
                other -> other != null && other != caster && other.isAlive() && !other.isSpectator()
                        && StrinovaMatchManager.isParticipant(other.getUUID()));
        for (ServerPlayer target : nearby) {
            boolean ally = StrinovaMatchManager.sameTeam(casterId, target.getUUID());
            if (!ally) {
                if (spec.damage() > 0.0F) {
                    target.hurt(caster.damageSources().indirectMagic(caster, caster), spec.damage() * powerMultiplier);
                }
                if (spec.slowSeconds() > 0) {
                    target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,
                            spec.slowSeconds() * 20, 1));
                }
                if (spec.glowSeconds() > 0) {
                    target.addEffect(new MobEffectInstance(MobEffects.GLOWING,
                            spec.glowSeconds() * 20, 0));
                }
            } else {
                if (spec.heal() > 0.0F) {
                    target.heal(spec.heal() * powerMultiplier);
                }
                if (spec.shield() > 0.0F) {
                    target.setAbsorptionAmount(Math.max(target.getAbsorptionAmount(), spec.shield() * powerMultiplier));
                }
                if (spec.speedSeconds() > 0) {
                    target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED,
                            spec.speedSeconds() * 20, 1));
                }
            }
        }
        // 自身效果（治疗/护盾/加速）
        if (spec.heal() > 0.0F) {
            caster.heal(spec.heal() * powerMultiplier);
        }
        if (spec.shield() > 0.0F) {
            caster.setAbsorptionAmount(Math.max(caster.getAbsorptionAmount(), spec.shield() * powerMultiplier));
        }
        if (spec.speedSeconds() > 0) {
            caster.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, spec.speedSeconds() * 20, 1));
        }
        // 释放特效
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.END_ROD,
                caster.getX(), caster.getY() + 1.0D, caster.getZ(),
                24, 1.2D, 0.8D, 1.2D, 0.05D);
        level.playSound(null, caster.getX(), caster.getY(), caster.getZ(),
                net.minecraft.sounds.SoundEvents.ENDER_DRAGON_FLAP, net.minecraft.sounds.SoundSource.PLAYERS,
                1.0F, 1.4F);
    }

    // ==================== 状态同步 ====================

    /** 每 second 由服务端 tick 调用：给对局参与者下发技能冷却/绝招点（HUD 技能栏读取）。 */
    public static void tick(MinecraftServer server) {
        if (server == null || !StrinovaMatchManager.isActive()) {
            return;
        }
        int second = server.getTickCount() / 20;
        if (second == lastBroadcastSecond) {
            return;
        }
        lastBroadcastSecond = second;
        for (UUID playerId : StrinovaMatchManager.allParticipants()) {
            ServerPlayer player = server.getPlayerList().getPlayer(playerId);
            if (player == null) {
                continue;
            }
            float qCooldown = cooldownFraction(playerId, 0);
            float cCooldown = cooldownFraction(playerId, 2);
            StrinovaNetwork.sendSkillState(player, qCooldown, cCooldown,
                    qCooldown <= 0.0F, cCooldown <= 0.0F,
                    StrinovaCombatManager.ultimatePoints(playerId),
                    StrinovaCombatManager.ultimateMax(playerId));
        }
    }

    private static float cooldownFraction(UUID playerId, int slot) {
        long[] cooldowns = COOLDOWNS.get(playerId);
        if (cooldowns == null) {
            return 0.0F;
        }
        long remaining = cooldowns[slot] - System.currentTimeMillis();
        if (remaining <= 0) {
            return 0.0F;
        }
        // HUD 技能栏按 * 30 换算秒数，这里发送「剩余秒数 / 30」保证显示正确
        return remaining / 1000.0F / 30.0F;
    }

    /** 回合开始清空冷却（绝招点保留）。 */
    public static void resetRound(MinecraftServer server) {
        COOLDOWNS.clear();
    }

    /** 对局开始/结束/服务器停止时清空全部状态。 */
    public static void clearAll() {
        COOLDOWNS.clear();
        lastBroadcastSecond = Integer.MIN_VALUE;
    }

    public static void clearPlayer(UUID playerId) {
        if (playerId != null) {
            COOLDOWNS.remove(playerId);
        }
    }

    // ==================== 工具 ====================

    private static boolean containsAny(String text, String... keywords) {
        if (text == null || text.isEmpty()) {
            return false;
        }
        for (String keyword : keywords) {
            if (text.contains(keyword)) {
                return true;
            }
        }
        return false;
    }

    private static String string(JsonObject object, String key) {
        if (object == null || !object.has(key) || !object.get(key).isJsonPrimitive()) {
            return "";
        }
        try {
            return object.get(key).getAsString();
        } catch (Throwable ignored) {
            return "";
        }
    }
}
