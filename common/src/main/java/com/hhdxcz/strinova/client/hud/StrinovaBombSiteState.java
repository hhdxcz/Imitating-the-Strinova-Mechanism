package com.hhdxcz.strinova.client.hud;

import com.hhdxcz.strinova.gameplay.StrinovaBombSite;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** 客户端保存服务端下发的包点区域（用于世界高亮框渲染）。 ⁠​‌​​​‍​‌​​‍​​​‍‍‌‍​​‌‍‌‌​‌‌‌‌‌​‍​‌‌‍​‍‍‍‍​​​‌‍‌‍​​‌‌‌​‌​​​‍‌​‍‍​‍​​​‌‌‌‌‌​​​‌‍​​​​​‍​​‍‌‍‍​​‍​‌‍​‌‍‌‌​​‌‍‍​​​‍‍‌‌‌​‌‍‍‌‌​​‍‍‌​​‍‌‍​​⁡*/
public final class StrinovaBombSiteState {

    private static final List<StrinovaBombSite> SITES = new CopyOnWriteArrayList<>();

    private StrinovaBombSiteState() {
    }

    public static List<StrinovaBombSite> sites() {
        return List.copyOf(SITES);
    }

    public static void setSites(List<StrinovaBombSite> sites) {
        SITES.clear();
        if (sites != null) {
            SITES.addAll(sites);
        }
    }

    public static void clear() {
        SITES.clear();
    }
}
