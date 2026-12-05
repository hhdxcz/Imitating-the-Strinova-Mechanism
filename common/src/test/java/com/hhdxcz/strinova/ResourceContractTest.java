package com.hhdxcz.strinova;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 资源契约测试：不启动 Minecraft，只校验随 jar 打包的数据/语言/素材/版本一致性。
 *
 * <p>Gradle 测试工作目录固定为 common 模块目录（见 common/build.gradle），
 * 所以这里用相对路径访问 common/src/main/resources 与仓库根目录。</p>
 */
class ResourceContractTest {

    private static final List<String> AGENTS = List.of(
            "michele", "xin", "xinxia", "yvette", "flavia", "youwu", "leona", "chiyo",
            "ming", "lawi", "meridith", "ling", "kanami", "aika", "fagrans", "mala",
            "nono", "audrey", "madeleine", "freesia", "xinghui", "baimo", "galatea", "xi");
    private static final List<String> SKILLS = List.of("active", "passive", "ultimate", "tactical");
    private static final Pattern CJK = Pattern.compile("[\\u4e00-\\u9fff]");

    private static Path resources() {
        return Path.of("src/main/resources");
    }

    private static JsonObject json(Path path) throws IOException {
        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    private static List<JsonObject> agents(JsonObject root) {
        JsonElement element = root.get("agents");
        assertNotNull(element, "agents 字段缺失");
        List<JsonObject> result = new ArrayList<>();
        if (element.isJsonArray()) {
            for (JsonElement item : element.getAsJsonArray()) {
                if (item.isJsonObject()) {
                    result.add(item.getAsJsonObject());
                }
            }
        } else {
            for (var entry : element.getAsJsonObject().entrySet()) {
                if (entry.getValue().isJsonObject()) {
                    result.add(entry.getValue().getAsJsonObject());
                }
            }
        }
        return result;
    }

    @Test
    void wikiDataContract() throws IOException {
        Path data = resources().resolve("assets/strinova/data");
        List<JsonObject> zh = agents(json(data.resolve("wiki_zh.json")));
        List<JsonObject> en = agents(json(data.resolve("wiki_en.json")));

        assertEquals(AGENTS.size(), zh.size(), "中文 wiki 角色数量");
        assertEquals(AGENTS.size(), en.size(), "英文 wiki 角色数量");
        Set<String> zhIds = new HashSet<>();
        Set<String> enIds = new HashSet<>();
        for (JsonObject agent : zh) {
            zhIds.add(agent.get("id").getAsString());
        }
        for (JsonObject agent : en) {
            enIds.add(agent.get("id").getAsString());
        }
        assertEquals(new HashSet<>(AGENTS), zhIds, "中文 wiki 角色 id");
        assertEquals(zhIds, enIds, "英文 wiki 角色 id");

        for (JsonObject agent : en) {
            String id = agent.get("id").getAsString();
            assertTrue(agent.has("stats"), id + " 缺少英文 stats");
            JsonObject skills = agent.getAsJsonObject("skills");
            for (String slot : SKILLS) {
                JsonObject skill = skills.getAsJsonObject(slot);
                assertNotNull(skill, id + " 缺少技能槽 " + slot);
                assertFalse(skill.get("name").getAsString().isBlank(), id + " 技能名为空 " + slot);
            }
            assertFalse(skills.getAsJsonObject("tactical").get("desc").getAsString().isBlank(),
                    id + " 战术技能英文描述为空");
        }
    }

    @Test
    void languageKeysAreAlignedAndEnglishIsTranslated() throws IOException {
        Path lang = resources().resolve("assets/strinova/lang");
        JsonObject zh = json(lang.resolve("zh_cn.json"));
        JsonObject en = json(lang.resolve("en_us.json"));

        Set<String> zhKeys = new HashSet<>(zh.keySet());
        Set<String> enKeys = new HashSet<>(en.keySet());
        assertEquals(zhKeys, enKeys, "中英文 lang key 必须完全一致");
        assertTrue(zhKeys.size() > 700, "lang key 数量异常少: " + zhKeys.size());
        for (String key : enKeys) {
            String value = en.get(key).getAsString();
            assertFalse(CJK.matcher(value).find(), "en_us 仍含中文: " + key + " = " + value);
            assertFalse(value.isBlank(), "en_us 空值: " + key);
        }
        for (String key : zhKeys) {
            assertFalse(zh.get(key).getAsString().isBlank(), "zh_cn 空值: " + key);
        }
    }

    @Test
    void agentAndWeaponTexturesExist() throws IOException {
        Path hud = resources().resolve("assets/strinova/textures/gui/hud");
        for (String agent : AGENTS) {
            for (String sub : List.of("avatars", "rolehud", "select", "growth", "avatars_mobile")) {
                assertTrue(Files.isRegularFile(hud.resolve(sub).resolve(agent + ".png")),
                        "缺少角色素材 " + sub + "/" + agent + ".png");
            }
            assertTrue(Files.isRegularFile(hud.resolve("growth").resolve(agent + ".png.mcmeta")),
                    "缺少立绘 mcmeta: " + agent);
        }
        Path weapons = resources().resolve("assets/strinova/textures/gui/weapons");
        for (int i = 0; i < 25; i++) {
            String name = String.format("m%02d.png", i);
            assertTrue(Files.isRegularFile(weapons.resolve(name)), "缺少武器图标 " + name);
            assertTrue(Files.isRegularFile(weapons.resolve(name + ".mcmeta")), "缺少武器 mcmeta " + name);
        }
    }

    @Test
    void versionIsConsistentAcrossReadmeAndDocs() throws IOException {
        Path root = Path.of("..").toAbsolutePath().normalize();
        String properties = Files.readString(root.resolve("gradle.properties"), StandardCharsets.UTF_8);
        String version = properties.lines()
                .filter(line -> line.startsWith("mod_version="))
                .map(line -> line.substring("mod_version=".length()).trim())
                .findFirst()
                .orElse("");
        assertFalse(version.isBlank(), "gradle.properties 缺少 mod_version");
        String readme = Files.readString(root.resolve("README.md"), StandardCharsets.UTF_8);
        assertTrue(readme.contains("Version-" + version + "-"), "README 版本徽章未同步: " + version);
        String docs = Files.readString(root.resolve("docs/dev-status.md"), StandardCharsets.UTF_8);
        assertTrue(docs.contains(version), "docs/dev-status.md 未同步版本号: " + version);
    }

    @Test
    void protocolVersionIsDeclared() throws IOException {
        Path network = Path.of("src/main/java/com/hhdxcz/strinova/net/StrinovaNetwork.java");
        String source = Files.readString(network, StandardCharsets.UTF_8);
        var matcher = Pattern.compile("PROTOCOL_VERSION\\s*=\\s*(\\d+)").matcher(source);
        assertTrue(matcher.find(), "StrinovaNetwork 未声明 PROTOCOL_VERSION");
        assertTrue(Integer.parseInt(matcher.group(1)) >= 5, "协议版本应 >= 5");
    }

    @Test
    void everyJavaLanguageKeyExists() throws IOException {
        Path lang = resources().resolve("assets/strinova/lang/en_us.json");
        JsonObject en = json(lang);
        Pattern keyPattern = Pattern.compile(
                "(?:Component\\.translatable|StrinovaText\\.(?:str|tr))\\(\"([a-z0-9_.]+)\"");
        List<Path> dirs = List.of(Path.of("src/main/java"), Path.of("../fabric/src/main/java"),
                Path.of("../forge/src/main/java"));
        Set<String> missing = new HashSet<>();
        for (Path dir : dirs) {
            try (Stream<Path> stream = Files.walk(dir)) {
                for (Path file : stream.filter(path -> path.toString().endsWith(".java")).toList()) {
                    String text = Files.readString(file, StandardCharsets.UTF_8);
                    var matcher = keyPattern.matcher(text);
                    while (matcher.find()) {
                        String key = matcher.group(1);
                        if (key.startsWith("gui.") || key.startsWith("options.") || key.startsWith("key.")) {
                            continue;
                        }
                        if (!en.has(key)) {
                            missing.add(key);
                        }
                    }
                }
            }
        }
        assertTrue(missing.isEmpty(), "Java 引用了缺失的 lang key: " + missing);
    }

    @Test
    void noUnexpectedChineseInEnglishDataFiles() throws IOException {
        Path data = resources().resolve("assets/strinova/data/wiki_en.json");
        String text = Files.readString(data, StandardCharsets.UTF_8);
        // 英文 wiki 允许保留少量专有名词/来源说明；这里只对技能描述做抽样检查⁠​‌​​​‍​‌​​‍​​​‍‍‌‍​​‌‍‌‌​‌‌‌‌‌​‍​‌‌‍​‍‍‍‍​​​‌‍‌‍​​‌‌‌​‌​​​‍‌​‍‍​‍​​​‌‌‌‌‌​​​‌‍​​​​​‍​‌‌‌​​​‍​​‌‌​‍​‍‌‌​‍​‍‍‍​​‍​‍‍​‍‍‌‌‌​​​‍​‍​‌‌​‍​⁡
        List<JsonObject> agents = agents(json(data));
        for (JsonObject agent : agents) {
            String slot = agent.getAsJsonObject("skills").getAsJsonObject("tactical")
                    .get("desc").getAsString();
            assertFalse(CJK.matcher(slot).find(), agent.get("id").getAsString() + " 战术描述含中文");
        }
        assertFalse(text.isBlank(), "wiki_en 为空");
    }
}
