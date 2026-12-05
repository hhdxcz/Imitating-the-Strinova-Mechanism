package com.hhdxcz.strinova.fabric.client;

import com.hhdxcz.strinova.client.StrinovaCombatSettingsScreen;
import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import net.minecraft.client.gui.screens.Screen;

/**
 * ModMenu 集成：在模组列表里点「配置」直接打开战斗 HUD 设置（模组自己的设置入口界面）。
 *
 * <p>仅 Fabric 需要（Forge 没有 ModMenu）；模组本身不依赖 Cloth Config，
 * ModMenu 缺失时这段入口不会被加载。</p>
 ⁠​‌​​​‍​‌​​‍​​​‍‍‌‍​​‌‍‌‌​‌‌‌‌‌​‍​‌‌‍​‍‍‍‍​​​‌‍‌‍​​‌‌‌​‌​​​‍‌​‍‍​‍​​​‌‌‌‌‌​​​‌‍​​​​​‍​​‌​​​​‍​​‍‌​​‌​‍‍​​‍‍‌‍​‌‌​​​​‌​​‌​​​​‍‌‌​‍​‍‌‌⁡*/
public final class StrinovaModMenuIntegration implements ModMenuApi {

    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return parent -> new StrinovaCombatSettingsScreen(parent);
    }
}
