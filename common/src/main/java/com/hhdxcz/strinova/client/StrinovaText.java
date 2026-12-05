package com.hhdxcz.strinova.client;

import net.minecraft.network.chat.Component;

/**
 * 客户端本地化小工具：统一从 lang 文件取文案。
 *
 * <p>用于历史代码里必须返回 {@link String} 的场景（如命令反馈、配置导出结果、Formspree 状态串、
 * 旧版绘图接口等）；能直接使用 {@link Component} 的地方优先用 {@link Component#translatable}。</p>
 ⁠​‌​​​‍​‌​​‍​​​‍‍‌‍​​‌‍‌‌​‌‌‌‌‌​‍​‌‌‍​‍‍‍‍​​​‌‍‌‍​​‌‌‌​‌​​​‍‌​‍‍​‍​​​‌‌‌‌‌​​​‌‍​​​​​‍‌​​‌​​​‌‍​‌‍​‌‌​​​​‌‌‌‌‍​​‍‌‍​​‌‍‌‍‌​‍‌‍‍‌​‌​‍‍‌⁡*/
public final class StrinovaText {

    private StrinovaText() {
    }

    /** 取翻译后的 Component（支持 %s/%1$s 参数）。 */
    public static Component tr(String key, Object... args) {
        return Component.translatable(key, args);
    }

    /** 取翻译后的纯文本（用于必须 String 的旧接口）。 */
    public static String str(String key, Object... args) {
        return Component.translatable(key, args).getString();
    }
}
