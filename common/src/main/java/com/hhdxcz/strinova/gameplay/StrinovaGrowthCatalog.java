package com.hhdxcz.strinova.gameplay;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.hhdxcz.strinova.StrinovaMod;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * 服务端成长数据校验（增幅网络 / 觉醒）。
 *
 * <p>客户端上报的成长点数、成长等级、觉醒不再是权威值：服务端从内置 wiki 数据读取每个角色的
 * 8 个分支（每分支项数）与觉醒需求，根据客户端上报的「分支选择位掩码」重新计算三色点数、
 * 成长等级，并只保留满足条件的觉醒 bit。这样客户端改包/伪造点数不会影响实际加成。</p>
 *
 * <p>选择位掩码格式与客户端 {@code StrinovaGrowthState.purchasedMask()} 一致：
 * 槽位 1~8 各占 2 bit，0=未购买，1=第 1 项，2=第 2 项。</p>
 */
public final class StrinovaGrowthCatalog {

    /** 服务端计算结果。 */
    public record Sanitized(int choices, int weaponPoints, int skillPoints, int defensePoints,
                            int growthLevel, int awakeningMask) {
    }

    private record SlotInfo(String kind, int itemCount) {
    }

    private record AwakeningNeed(int weaponPoints, int skillPoints, int defensePoints) {
    }

    private record AgentData(Map<Integer, SlotInfo> slots, java.util.List<AwakeningNeed> awakenings) {
    }

    private static final Map<String, AgentData> DATA = new HashMap<>();
    private static volatile boolean loaded;

    private StrinovaGrowthCatalog() {
    }

    /** 校验并重算成长数据；角色缺少 wiki 数据时返回 null（调用方回退客户端上报值）。 */
    public static Sanitized sanitize(String agentId, int choicesMask, int requestedAwakeningMask) {
        ensureLoaded();
        AgentData data = agentId == null ? null : DATA.get(agentId);
        if (data == null) {
            return null;
        }
        int choices = 0;
        int weapon = 0;
        int skill = 0;
        int defense = 0;
        for (Map.Entry<Integer, SlotInfo> entry : data.slots().entrySet()) {
            int slot = entry.getKey();
            SlotInfo info = entry.getValue();
            int pick = (choicesMask >> ((slot - 1) * 2)) & 0x3;
            if (pick > Math.min(2, info.itemCount())) {
                pick = 0;
            }
            if (pick == 0) {
                continue;
            }
            choices |= (pick & 0x3) << ((slot - 1) * 2);
            switch (info.kind()) {
                case "weapon" -> weapon++;
                case "active", "passive" -> skill++;
                default -> defense++;
            }
        }
        int growthLevel = Math.min(StrinovaPlayerProfile.MAX_GROWTH_LEVEL, 1 + weapon + skill + defense);
        int awakeningMask = 0;
        for (int index = 0; index < data.awakenings().size() && index < 3; index++) {
            AwakeningNeed need = data.awakenings().get(index);
            boolean eligible = weapon >= need.weaponPoints()
                    && skill >= need.skillPoints()
                    && defense >= need.defensePoints();
            if (eligible && (requestedAwakeningMask & (1 << index)) != 0) {
                awakeningMask |= (1 << index);
            }
        }
        // 二觉 / 三觉互斥：两个都满足时只保留二觉（bit1），与客户端默认选择一致⁠​‌​​​‍​‌​​‍​​​‍‍‌‍​​‌‍‌‌​‌‌‌‌‌​‍​‌‌‍​‍‍‍‍​​​‌‍‌‍​​‌‌‌​‌​​​‍‌​‍‍​‍​​​‌‌‌‌‌​​​‌‍​​​​​‍​​​​‍‌​‍‍‍​​​‍​‌‌‌​‌​‍‍‍‌​​​‌‌​‌‌‌‍​​‌‌​​‌​​‍​‍‌⁡
        if ((awakeningMask & 0x6) == 0x6) {
            awakeningMask &= ~0x4;
        }
        return new Sanitized(choices, weapon, skill, defense, growthLevel, awakeningMask);
    }

    private static void ensureLoaded() {
        if (loaded) {
            return;
        }
        synchronized (StrinovaGrowthCatalog.class) {
            if (loaded) {
                return;
            }
            try (InputStream input = StrinovaGrowthCatalog.class.getResourceAsStream(
                    "/assets/strinova/data/wiki_zh.json")) {
                if (input != null) {
                    JsonObject root = JsonParser.parseReader(
                            new InputStreamReader(input, StandardCharsets.UTF_8)).getAsJsonObject();
                    JsonElement agents = root.get("agents");
                    if (agents != null && agents.isJsonArray()) {
                        for (JsonElement element : agents.getAsJsonArray()) {
                            if (!element.isJsonObject()) {
                                continue;
                            }
                            JsonObject agent = element.getAsJsonObject();
                            String id = string(agent, "id");
                            if (id.isBlank()) {
                                continue;
                            }
                            AgentData data = parseAgent(agent);
                            if (data != null) {
                                DATA.put(id, data);
                            }
                        }
                    }
                }
            } catch (Throwable throwable) {
                StrinovaMod.LOGGER.warn("Strinova: 服务端成长数据加载失败", throwable);
            }
            loaded = true;
        }
    }

    private static AgentData parseAgent(JsonObject agent) {
        Map<Integer, SlotInfo> slots = new HashMap<>();
        JsonElement network = agent.get("network");
        if (network != null && network.isJsonArray()) {
            for (JsonElement groupElement : network.getAsJsonArray()) {
                if (!groupElement.isJsonObject()) {
                    continue;
                }
                JsonObject group = groupElement.getAsJsonObject();
                int slot = integer(group, "slot");
                if (slot < 1 || slot > 8) {
                    continue;
                }
                JsonElement items = group.get("items");
                int count = items != null && items.isJsonArray() ? items.getAsJsonArray().size() : 0;
                slots.put(slot, new SlotInfo(string(group, "kind"), count));
            }
        }
        if (slots.isEmpty()) {
            return null;
        }
        java.util.List<AwakeningNeed> awakenings = new java.util.ArrayList<>();
        JsonElement awakeningElement = agent.get("awakenings");
        if (awakeningElement != null && awakeningElement.isJsonArray()) {
            for (JsonElement element : awakeningElement.getAsJsonArray()) {
                if (!element.isJsonObject()) {
                    continue;
                }
                JsonObject awakening = element.getAsJsonObject();
                awakenings.add(new AwakeningNeed(
                        integer(awakening, "needWeapon"),
                        integer(awakening, "needSkill"),
                        integer(awakening, "needDefense")));
            }
        }
        return new AgentData(slots, awakenings);
    }

    private static int integer(JsonObject object, String key) {
        if (object == null || !object.has(key) || !object.get(key).isJsonPrimitive()) {
            return 0;
        }
        try {
            return object.get(key).getAsInt();
        } catch (Throwable ignored) {
            return 0;
        }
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
