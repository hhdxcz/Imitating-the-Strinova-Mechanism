package com.hhdxcz.strinova.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.hhdxcz.strinova.StrinovaMod;
import com.hhdxcz.strinova.client.hud.StrinovaHudConfig;
import dev.architectury.platform.Platform;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Bug 反馈：通过 Formspree 表单把问题提交到作者后台，提交记录保存在本地
 * {@link StrinovaHudConfig}（config/strinova-client.json），可在游戏内「提交记录」里查看/重试。
 *
 * <p>Formspree 表单地址需玩家/整合包作者自行创建（https://formspree.io/ 注册 → 创建 Form →
 * 复制 Endpoint 形如 {@code https://formspree.io/f/xxxxxxxx}），在反馈界面的「设置」页粘贴保存。
 * 提交走 HTTPS POST（JSON，Accept: application/json），不需要在模组里写任何密钥。</p>
 */
public final class StrinovaFeedback {

    /** 内置默认 Formspree 表单地址（可在设置页/配置里覆盖）。 */
    public static final String DEFAULT_ENDPOINT = "https://formspree.io/f/xbgyjjnz";

    private static final Gson GSON = new GsonBuilder().create();
    private static final int CONNECT_TIMEOUT_MS = 10_000;
    private static final int READ_TIMEOUT_MS = 15_000;
    private static final int MAX_RESPONSE_BYTES = 8 * 1024;
    /** 两次提交最小间隔（防刷/保护 Formspree 额度）。 */
    private static final long MIN_SUBMIT_INTERVAL_MS = 30_000L;
    /** 最近一次提交尝试时间（仅内存）。 */
    private static volatile long lastSubmitAtMs;

    /** 最近日志最多读取的字节数 / 行数 / 附加上限。 */
    private static final int LOG_TAIL_BYTES = 256 * 1024;
    private static final int LOG_TAIL_LINES = 80;
    private static final int LOG_MAX_CHARS = 7000;

    /** 提交完成回调（在客户端主线程执行）。 */
    public interface Callback {
        void done(boolean success, String detail);
    }

    private static final class PostResult {
        private final boolean success;
        private final String detail;

        private PostResult(boolean success, String detail) {
            this.success = success;
            this.detail = detail;
        }
    }

    private StrinovaFeedback() {
    }

    // ==================== 入口 ====================⁠​‌​​​‍​‌​​‍​​​‍‍‌‍​​‌‍‌‌​‌‌‌‌‌​‍​‌‌‍​‍‍‍‍​​​‌‍‌‍​​‌‌‌​‌​​​‍‌​‍‍​‍​​​‌‌‌‌‌​​​‌‍​​​​​‍​‌‍​‌‌​‍‍‌‌​​‍‍‌​​​‌‍​‍‌​‌‌‌‌‍​‍​‌​​​‌‌‍‍‍​​​‌‌‍⁡

    /** 打开反馈界面（parent 关闭后返回的界面，可为 null）。 */
    public static void openScreen(Screen parent) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft != null) {
            minecraft.setScreen(new StrinovaFeedbackScreen(parent));
        }
    }

    /** 当前生效的 Formspree 地址：配置里是合法地址就用配置的，否则用内置默认地址。 */
    public static String effectiveEndpoint() {
        String configured = StrinovaHudConfig.get().feedbackFormspreeUrl;
        if (configured != null && !configured.isBlank() && isValidEndpoint(configured)) {
            return configured.trim();
        }
        return DEFAULT_ENDPOINT;
    }

    /** Formspree 地址是否可用（只接受 https，避免明文提交）。 */
    public static boolean isValidEndpoint(String url) {
        if (url == null || url.isBlank()) {
            return false;
        }
        try {
            URI uri = new URI(url.trim());
            String scheme = uri.getScheme();
            return scheme != null && scheme.equalsIgnoreCase("https")
                    && uri.getHost() != null && !uri.getHost().isBlank();
        } catch (Exception exception) {
            return false;
        }
    }

    /** 反馈类型展示名（随客户端语言；也会写进 Formspree 的 type_label 字段）。 */
    public static String typeLabel(String type) {
        if (type == null) {
            return StrinovaText.str("feedback.type.bug");
        }
        return switch (type) {
            case "suggestion" -> StrinovaText.str("feedback.type.suggestion");
            case "other" -> StrinovaText.str("feedback.type.other");
            default -> StrinovaText.str("feedback.type.bug");
        };
    }

    // ==================== 环境信息 ====================

    public static String loaderName() {
        if (Platform.isFabric()) {
            return "Fabric";
        }
        if (Platform.isForge()) {
            return "Forge";
        }
        return "Unknown";
    }

    public static String modVersion() {
        try {
            return Platform.getMod(StrinovaMod.MOD_ID).getVersion();
        } catch (Throwable throwable) {
            return "?";
        }
    }

    public static String buildTag() {
        return StrinovaMod.BUILD_TAG;
    }

    public static String osName() {
        return System.getProperty("os.name", "?") + " " + System.getProperty("os.version", "");
    }

    /** 界面上一行展示的自动附带信息。 */
    public static String environmentSummary() {
        Minecraft minecraft = Minecraft.getInstance();
        String mode = StrinovaText.str(minecraft != null && minecraft.hasSingleplayerServer()
                ? "feedback.env.single" : "feedback.env.multiplayer");
        return "Strinova " + modVersion() + " (" + buildTag() + ") · MC " + Platform.getMinecraftVersion()
                + " · " + loaderName() + " · " + mode + " · " + osName()
                + " · Java " + System.getProperty("java.version", "?");
    }

    /** 提交给 Formspree 的环境字段（按行展示在设置页，方便玩家确认）。 */
    public static Map<String, String> environmentFields() {
        Map<String, String> fields = new LinkedHashMap<>();
        Minecraft minecraft = Minecraft.getInstance();
        String player = "";
        if (minecraft != null) {
            if (minecraft.player != null) {
                player = minecraft.player.getGameProfile().getName();
            } else if (minecraft.getUser() != null) {
                player = minecraft.getUser().getName();
            }
        }
        if (!player.isBlank()) {
            fields.put("player", player);
        }
        fields.put("mod_version", modVersion());
        fields.put("build", buildTag());
        fields.put("minecraft", Platform.getMinecraftVersion());
        fields.put("loader", loaderName());
        fields.put("java", System.getProperty("java.version", "?"));
        fields.put("os", osName());
        if (minecraft != null) {
            fields.put("mode", minecraft.hasSingleplayerServer() ? "singleplayer" : "multiplayer");
            if (minecraft.getLanguageManager() != null) {
                fields.put("locale", minecraft.getLanguageManager().getSelected());
            }
        }
        if (Platform.isModLoaded("tacz")) {
            try {
                fields.put("tacz", Platform.getMod("tacz").getVersion());
            } catch (Throwable ignored) {
                // TACZ 版本读不到就不附带
            }
        }
        return fields;
    }

    // ==================== 提交 ====================

    /** 后台线程提交到 Formspree；回调在主线程执行。 */
    public static void submitAsync(StrinovaHudConfig.FeedbackRecord record, String endpoint,
                                   boolean includeEnvironment, Callback callback) {
        if (record == null) {
            return;
        }
        // 防刷：两次提交至少间隔 30 秒（失败/成功都计数，避免误触 Formspree 限额）
        long now = System.currentTimeMillis();
        long elapsed = now - lastSubmitAtMs;
        if (elapsed >= 0 && elapsed < MIN_SUBMIT_INTERVAL_MS) {
            int waitSeconds = Math.max(1, (int) Math.ceil((MIN_SUBMIT_INTERVAL_MS - elapsed) / 1000.0));
            final String detail = StrinovaText.str("feedback.status.rate_limited", waitSeconds);
            Minecraft minecraft = Minecraft.getInstance();
            Runnable deliver = () -> {
                if (callback != null) {
                    callback.done(false, detail);
                }
            };
            if (minecraft == null) {
                deliver.run();
            } else {
                minecraft.execute(deliver);
            }
            return;
        }
        lastSubmitAtMs = now;
        Thread thread = new Thread(() -> {
            PostResult result;
            try {
                String payload = buildPayload(record, includeEnvironment);
                result = post(endpoint, payload);
            } catch (Throwable throwable) {
                result = new PostResult(false, StrinovaText.str("feedback.status.exception",
                        throwable.getClass().getSimpleName()
                                + (throwable.getMessage() == null ? "" : " " + throwable.getMessage())));
            }
            PostResult finalResult = result;
            Minecraft minecraft = Minecraft.getInstance();
            Runnable deliver = () -> {
                if (callback != null) {
                    callback.done(finalResult.success, finalResult.detail);
                }
            };
            if (minecraft == null) {
                deliver.run();
                return;
            }
            try {
                minecraft.execute(deliver);
            } catch (Throwable throwable) {
                deliver.run();
            }
        }, "strinova-feedback-submit");
        thread.setDaemon(true);
        thread.start();
    }

    private static String buildPayload(StrinovaHudConfig.FeedbackRecord record, boolean includeEnvironment) {
        JsonObject json = new JsonObject();
        String typeLabel = typeLabel(record.type);
        String title = safe(record.title);
        json.addProperty("_subject", "【Strinova模组反馈】 " + title);
        json.addProperty("type", safe(record.type).isBlank() ? "bug" : safe(record.type));
        json.addProperty("type_label", typeLabel);
        json.addProperty("title", title);
        json.addProperty("description", safe(record.description));
        if (!safe(record.steps).isBlank()) {
            json.addProperty("steps", safe(record.steps));
        }
        if (!safe(record.expected).isBlank()) {
            json.addProperty("expected", safe(record.expected));
        }
        if (!safe(record.contact).isBlank()) {
            json.addProperty("contact", safe(record.contact));
            // 联系方式是邮箱时同时填 email 字段，Formspree 会用做回信地址
            if (safe(record.contact).contains("@")) {
                json.addProperty("email", safe(record.contact));
            }
        }
        if (includeEnvironment) {
            for (Map.Entry<String, String> entry : environmentFields().entrySet()) {
                json.addProperty(entry.getKey(), safe(entry.getValue()));
            }
            // 日志附件：最近 80 行 latest.log（仅玩家勾选“附带系统信息”时触发，本地读取，不上传其它文件）
            String logs = logExcerpt();
            if (!logs.isBlank()) {
                json.addProperty("log_excerpt", logs);
            }
        }
        return GSON.toJson(json);
    }

    /** 读取游戏目录 logs/latest.log 的末尾片段（只读、最多 80 行/7000 字符）。 */
    private static String logExcerpt() {
        try {
            Path path = Path.of("logs", "latest.log");
            if (!Files.isRegularFile(path)) {
                return "";
            }
            long size = Files.size(path);
            try (InputStream input = Files.newInputStream(path)) {
                long skip = Math.max(0L, size - LOG_TAIL_BYTES);
                input.skipNBytes(skip);
                String text = new String(input.readAllBytes(), StandardCharsets.UTF_8);
                String[] lines = text.split("\\R");
                int start = Math.max(0, lines.length - LOG_TAIL_LINES);
                StringBuilder builder = new StringBuilder();
                for (int i = start; i < lines.length && builder.length() < LOG_MAX_CHARS; i++) {
                    builder.append(lines[i]).append('\n');
                }
                return builder.toString();
            }
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static PostResult post(String endpoint, String payload) {
        HttpURLConnection connection = null;
        try {
            URL url = new URL(endpoint.trim());
            connection = (HttpURLConnection) url.openConnection();
            connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
            connection.setReadTimeout(READ_TIMEOUT_MS);
            connection.setRequestMethod("POST");
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("User-Agent", "Strinova-Minecraft-Mod/" + buildTag());
            byte[] bytes = payload.getBytes(StandardCharsets.UTF_8);
            connection.setFixedLengthStreamingMode(bytes.length);
            try (OutputStream output = connection.getOutputStream()) {
                output.write(bytes);
            }
            int code = connection.getResponseCode();
            String body = readBody(code >= 400 ? connection.getErrorStream() : connection.getInputStream());
            if (code >= 200 && code < 300) {
                return new PostResult(true, StrinovaText.str("feedback.status.submitted", code));
            }
            return new PostResult(false, StrinovaText.str("feedback.status.http", code,
                    body.isBlank() ? "" : ": " + summarizeError(body)));
        } catch (Throwable throwable) {
            String message = throwable.getMessage();
            return new PostResult(false, StrinovaText.str("feedback.status.network",
                    throwable.getClass().getSimpleName()
                            + (message == null || message.isBlank() ? "" : " (" + message + ")")));
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static String readBody(InputStream input) {
        if (input == null) {
            return "";
        }
        try (InputStream stream = input) {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int total = 0;
            int read;
            while ((read = stream.read(buffer)) != -1) {
                total += read;
                if (total > MAX_RESPONSE_BYTES) {
                    break;
                }
                output.write(buffer, 0, read);
            }
            return output.toString(StandardCharsets.UTF_8);
        } catch (Throwable throwable) {
            return "";
        }
    }

    /** 从 Formspree 的错误响应里提炼一句人类可读的原因（JSON errors / error / HTML）。 */
    private static String summarizeError(String body) {
        String trimmed = body.trim();
        if (trimmed.startsWith("{")) {
            try {
                JsonElement root = JsonParser.parseString(trimmed);
                if (root.isJsonObject()) {
                    JsonObject object = root.getAsJsonObject();
                    JsonArray errors = object.has("errors") && object.get("errors").isJsonArray()
                            ? object.getAsJsonArray("errors") : null;
                    if (errors != null) {
                        StringBuilder builder = new StringBuilder();
                        for (JsonElement element : errors) {
                            if (!element.isJsonObject()) {
                                continue;
                            }
                            JsonObject error = element.getAsJsonObject();
                            String message = error.has("message") && error.get("message").isJsonPrimitive()
                                    ? error.get("message").getAsString() : "";
                            if (!message.isBlank()) {
                                if (builder.length() > 0) {
                                    builder.append("；");
                                }
                                builder.append(message);
                            }
                            if (builder.length() > 160) {
                                break;
                            }
                        }
                        if (builder.length() > 0) {
                            return builder.toString();
                        }
                    }
                    if (object.has("error") && object.get("error").isJsonPrimitive()) {
                        return object.get("error").getAsString();
                    }
                }
            } catch (Throwable ignored) {
                // 回退到纯文本处理
            }
        }
        String text = trimmed.replaceAll("<[^>]+>", " ").replaceAll("\\s+", " ").trim();
        return text.length() > 160 ? text.substring(0, 160) + "…" : text;
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }
}
