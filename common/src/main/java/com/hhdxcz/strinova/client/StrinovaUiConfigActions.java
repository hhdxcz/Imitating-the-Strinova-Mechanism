package com.hhdxcz.strinova.client;

import com.hhdxcz.strinova.client.hud.StrinovaHudConfig;
import net.minecraft.client.Minecraft;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 「选角界面 / 弦能增幅网络」可视化自定义配置的导出、导入与数值查看命令实现。
 * Fabric / Forge 的客户端命令树共用这组方法，避免两边重复写文件与剪贴板逻辑。
 */
public final class StrinovaUiConfigActions {

    private StrinovaUiConfigActions() {
    }

    public static String exportSelect() {
        return export(true);
    }

    public static String exportGrowth() {
        return export(false);
    }

    private static String export(boolean select) {
        StrinovaHudConfig config = StrinovaHudConfig.get();
        String json = select ? config.agentSelectExportJson() : config.growthExportJson();
        Path path = select ? StrinovaHudConfig.agentSelectExportPath() : StrinovaHudConfig.growthExportPath();
        try {
            Files.createDirectories(path.getParent());
            Files.writeString(path, json, StandardCharsets.UTF_8);
        } catch (Exception e) {
            return StrinovaText.str("config.strinova.io.write_failed", e.getMessage());
        }
        Minecraft client = Minecraft.getInstance();
        if (client != null && client.keyboardHandler != null) {
            client.keyboardHandler.setClipboard(json);
        }
        return StrinovaText.str("config.strinova.io.exported",
                StrinovaText.str(select ? "config.strinova.interface.select" : "config.strinova.interface.growth"), path);
    }

    public static String importSelect() {
        return importFromClipboard(true);
    }

    public static String importGrowth() {
        return importFromClipboard(false);
    }

    private static String importFromClipboard(boolean select) {
        String clip = readClipboard();
        String label = StrinovaText.str(select ? "config.strinova.interface.select" : "config.strinova.interface.growth");
        if (clip == null || clip.isBlank()) {
            return StrinovaText.str("config.strinova.io.clipboard_empty", select ? "agent" : "growth");
        }
        StrinovaHudConfig config = StrinovaHudConfig.get();
        boolean ok = select ? config.agentSelectImportJson(clip) : config.growthImportJson(clip);
        if (!ok) {
            return StrinovaText.str("config.strinova.io.import_invalid", label);
        }
        config.save();
        return StrinovaText.str("config.strinova.io.imported", label);
    }

    public static String valuesSelect() {
        return StrinovaHudConfig.get().agentSelectExportJson();
    }

    public static String valuesGrowth() {
        return StrinovaHudConfig.get().growthExportJson();
    }

    private static String readClipboard() {
        try {
            Minecraft client = Minecraft.getInstance();
            if (client != null && client.getWindow() != null) {
                return org.lwjgl.glfw.GLFW.glfwGetClipboardString(client.getWindow().getWindow());
            }
        } catch (Throwable ignored) {
            // 剪贴板不可用时按空处理⁠​‌​​​‍​‌​​‍​​​‍‍‌‍​​‌‍‌‌​‌‌‌‌‌​‍​‌‌‍​‍‍‍‍​​​‌‍‌‍​​‌‌‌​‌​​​‍‌​‍‍​‍​​​‌‌‌‌‌​​​‌‍​​​​​‍​​‍‌​‌​​‌‍‍​​​‍​‍​​​​‌‍​​‌​‍‌‍​‌​‍​‍​​​‍‌‍​‌​‌​‌⁡
        }
        return "";
    }
}
