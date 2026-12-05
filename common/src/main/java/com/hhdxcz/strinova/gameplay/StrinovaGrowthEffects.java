package com.hhdxcz.strinova.gameplay;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 增幅网络 / 觉醒的实际属性计算（服务端权威）。
 *
 * <p>数据来源：客户端上报的 8 个分支选择（每个分支 2 选 1，见 {@link StrinovaPlayerProfile.Profile#growthChoices()}）
 * 与觉醒 bitmask；官方没有给出可以直接套用的统一数值，因此这里把 wiki 的“属性变化”文案换算成
 * 本模组可生效的近似加成（不改变 TACZ 内部射速/弹匣/换弹等枪械参数）：</p>
 * <ul>
 *   <li>武器网络（输出/暴击）：伤害、爆头伤害、弦化伤害加成；</li>
 *   <li>续航/精准：等效少量伤害加成（TACZ 数据不可改，做近似）；</li>
 *   <li>主动/被动技能网络：技能伤害/治疗/护盾强度、技能冷却缩减；</li>
 *   <li>护甲网络：护甲上限/回甲速度；</li>
 *   <li>弦化网络：弦化减伤（移速类无对应移动逻辑，暂只记录、后续里程碑处理）；</li>
 *   <li>觉醒：bit0/1/2 分别给武器伤害、护甲上限、技能强度的小幅加成（近似）。</li>
 * </ul>
 */
public final class StrinovaGrowthEffects {

    /** 默认护甲上限（与 CombatManager 保持一致）。 */
    private static final float DEFAULT_MAX_ARMOR = 80.0F;

    /** 一名玩家的成长修正。 */
    public record Mods(float weaponDamagePct, float headshotDamagePct, float stringifyDamagePct,
                       float skillPowerPct, float skillCooldownReductionPct,
                       float armorBonus, float armorRegenBonus,
                       float paperDamageReductionPct, float stringifyMovePct) {
        public static final Mods NONE = new Mods(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
    }

    /** 弦化移速 AttributeModifier 的固定 UUID（同一玩家只保留一个）。 */
    private static final UUID STRING_SPEED_MODIFIER = UUID.fromString("6f1f2f3a-9a7e-4d87-b985-1b2e6c1a4f64");

    private static final Map<UUID, Mods> CACHE = new ConcurrentHashMap<>();

    private StrinovaGrowthEffects() {
    }

    /** 档案变化时清掉该玩家缓存。 */
    public static void invalidate(UUID playerId) {
        if (playerId != null) {
            CACHE.remove(playerId);
        }
    }

    public static void invalidateAll() {
        CACHE.clear();
    }

    public static Mods get(UUID playerId) {
        if (playerId == null) {
            return Mods.NONE;
        }
        return CACHE.computeIfAbsent(playerId, id -> compute(StrinovaPlayerProfile.get(id)));
    }

    private static Mods compute(StrinovaPlayerProfile.Profile profile) {
        if (profile == null) {
            return Mods.NONE;
        }
        int choices = profile.growthChoices();
        float weaponDamage = 0.0F;
        float headshotDamage = 0.0F;
        float stringifyDamage = 0.0F;
        float skillPower = 0.0F;
        float skillCooldown = 0.0F;
        float armorBonus = 0.0F;
        float armorRegen = 0.0F;
        float paperDr = 0.0F;
        float stringifyMove = 0.0F;
        for (int slot = 1; slot <= 8; slot++) {
            int pick = (choices >> ((slot - 1) * 2)) & 0x3;
            if (pick == 0) {
                continue;
            }
            switch (slot) {
                case 1 -> weaponDamage += pick == 1 ? 5.0F : 3.0F;   // 输出：伤害/等效射速⁠​‌​​​‍​‌​​‍​​​‍‍‌‍​​‌‍‌‌​‌‌‌‌‌​‍​‌‌‍​‍‍‍‍​​​‌‍‌‍​​‌‌‌​‌​​​‍‌​‍‍​‍​​​‌‌‌‌‌​​​‌‍​​​​​‍​​​​‌‌​‌‍‍‍‌​​​‍‍‌​​​‍​​​‍‍​​‌​‌‌​​‍​‌‍‌‍​​​‍‌​‌⁡
                case 2 -> {
                    if (pick == 1) {
                        headshotDamage += 8.0F;                      // 暴击：爆头伤害
                    } else {
                        stringifyDamage += 10.0F;                    // 暴击：弦化伤害
                    }
                }
                case 3 -> weaponDamage += 2.0F;                       // 续航：等效伤害
                case 4 -> weaponDamage += 2.0F;                       // 精准：等效伤害
                case 5 -> {
                    if (pick == 1) {
                        skillPower += 25.0F;                         // 主动：伤害/射程
                    } else {
                        skillCooldown += 15.0F;                      // 主动：数量/冷却近似
                    }
                }
                case 6 -> skillPower += 10.0F;                        // 被动：效果强度
                case 7 -> {
                    if (pick == 1) {
                        armorRegen += 2.0F;                          // 快回轻型护甲
                    } else {
                        armorBonus += 20.0F;                         // 重型护甲
                    }
                }
                case 8 -> {
                    if (pick == 1) {
                        stringifyMove += 15.0F;                      // 弦化移速百分比
                    } else {
                        paperDr += 13.0F;                            // 弦化减伤百分比
                    }
                }
                default -> {
                }
            }
        }
        int awakening = profile.awakeningMask();
        if ((awakening & 0x1) != 0) {
            weaponDamage += 5.0F;
        }
        if ((awakening & 0x2) != 0) {
            armorBonus += 10.0F;
        }
        if ((awakening & 0x4) != 0) {
            skillPower += 10.0F;
        }
        return new Mods(weaponDamage, headshotDamage, stringifyDamage, skillPower,
                Math.min(50.0F, Math.max(0.0F, skillCooldown)),
                Math.max(0.0F, armorBonus), Math.max(0.0F, armorRegen),
                Math.min(40.0F, Math.max(0.0F, paperDr)),
                Math.min(50.0F, Math.max(0.0F, stringifyMove)));
    }

    /** 攻击方武器伤害倍率（枪械伤害用；爆头额外加成）。 */
    public static float weaponDamageMultiplier(UUID attackerId, boolean headshot) {
        Mods mods = get(attackerId);
        float multiplier = 1.0F + mods.weaponDamagePct() / 100.0F;
        if (headshot) {
            multiplier += mods.headshotDamagePct() / 100.0F;
        }
        return multiplier;
    }

    /** 攻击方对弦化目标的伤害倍率。 */
    public static float stringifyDamageMultiplier(UUID attackerId) {
        return 1.0F + get(attackerId).stringifyDamagePct() / 100.0F;
    }

    /** 自身处于弦化时的受伤倍率（弦化减伤网络）。 */
    public static float paperDamageTakenMultiplier(UUID playerId) {
        return Math.max(0.4F, 1.0F - get(playerId).paperDamageReductionPct() / 100.0F);
    }

    public static float skillPowerMultiplier(UUID playerId) {
        return 1.0F + get(playerId).skillPowerPct() / 100.0F;
    }

    public static float skillCooldownMultiplier(UUID playerId) {
        return Math.max(0.5F, 1.0F - get(playerId).skillCooldownReductionPct() / 100.0F);
    }

    /** 弦化状态移速：进入/退出弦化时调用（AttributeModifier 同步到客户端）。 */
    public static void updateStringMoveSpeed(net.minecraft.server.level.ServerPlayer player, boolean paper) {
        if (player == null) {
            return;
        }
        net.minecraft.world.entity.ai.attributes.AttributeInstance attribute =
                player.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
        if (attribute == null) {
            return;
        }
        attribute.removeModifier(STRING_SPEED_MODIFIER);
        if (!paper) {
            return;
        }
        float pct = get(player.getUUID()).stringifyMovePct();
        if (pct <= 0.0F) {
            return;
        }
        attribute.addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                STRING_SPEED_MODIFIER, "strinova_string_speed", pct / 100.0D,
                net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.MULTIPLY_TOTAL));
    }

    public static float maxArmor(UUID playerId) {
        return DEFAULT_MAX_ARMOR + get(playerId).armorBonus();
    }

    public static float armorRegenPerSecond(UUID playerId) {
        return 1.0F + get(playerId).armorRegenBonus();
    }
}
