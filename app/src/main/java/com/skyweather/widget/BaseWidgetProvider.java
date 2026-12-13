package com.skyweather.widget;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.widget.RemoteViews;

import com.skyweather.data.City;
import com.skyweather.data.Prefs;
import com.skyweather.data.Repo;
import com.skyweather.model.WeatherData;
import com.skyweather.util.Loc;

/**
 * 三种桌面卡片的公共刷新逻辑。
 * 卡片固定显示「手机当前位置」的天气：能取到定位就用真实坐标，取不到才回退到
 * App 里当前选中的城市，因此 App 内切换到厦门、平和等地查看时卡片不会跟着变。
 */
public abstract class BaseWidgetProvider extends AppWidgetProvider {

    protected abstract RemoteViews build(Context c, WeatherData d, int widthDp);

    protected abstract int layoutId();

    @Override
    public void onUpdate(Context ctx, AppWidgetManager mgr, int[] ids) {
        refresh(ctx, mgr, ids);
    }

    @Override
    public void onAppWidgetOptionsChanged(Context ctx, AppWidgetManager mgr, int id, Bundle b) {
        refresh(ctx, mgr, new int[]{id});
    }

    @Override
    public void onReceive(Context ctx, Intent intent) {
        super.onReceive(ctx, intent);
        if (WidgetRefresh.ACTION.equals(intent.getAction())) {
            AppWidgetManager mgr = AppWidgetManager.getInstance(ctx);
            int[] ids = mgr.getAppWidgetIds(new ComponentName(ctx, getClass()));
            refresh(ctx, mgr, ids);
        }
    }

    private void refresh(final Context ctx, final AppWidgetManager mgr, final int[] ids) {
        if (ids == null || ids.length == 0) return;

        Prefs p = Prefs.get(ctx);
        WeatherData cache = p.loadWidgetCache();
        if (cache == null) cache = p.loadCache();
        if (cache != null) {
            apply(ctx, mgr, ids, cache);
        } else {
            for (int id : ids) {
                try {
                    mgr.updateAppWidget(id, WidgetBuilder.placeholder(ctx, layoutId()));
                } catch (Exception ignored) {
                }
            }
        }

        Repo.pool().execute(new Runnable() {
            @Override
            public void run() {
                try {
                    City here = Loc.here(ctx);
                    boolean located = here != null;
                    WeatherData d = Repo.load(ctx, located ? here : Prefs.get(ctx).city(), false);
                    if (located) Prefs.get(ctx).saveWidgetCache(d);
                    apply(ctx, mgr, ids, d);
                } catch (Exception ignored) {
                    // 网络失败时保留缓存显示
                }
            }
        });
    }

    private void apply(Context ctx, AppWidgetManager mgr, int[] ids, WeatherData d) {
        if (d == null) return;
        for (int id : ids) {
            try {
                int w = WidgetRefresh.widthOf(mgr, id);
                mgr.updateAppWidget(id, build(ctx, d, w));
            } catch (Exception ignored) {
            }
        }
    }
}