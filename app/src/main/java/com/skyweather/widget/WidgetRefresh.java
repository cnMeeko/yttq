package com.skyweather.widget;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;

import com.skyweather.data.Prefs;
import com.skyweather.model.WeatherData;

/** 桌面卡片的定时刷新调度 */
public class WidgetRefresh {

    public static final String ACTION = "com.skyweather.ACTION_REFRESH";
    /** 15 分钟一次：安卓对后台定时任务的下限大约就是这个量级 */
    private static final long INTERVAL = 15 * 60 * 1000L;

    public static void schedule(Context ctx) {
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        Intent i = new Intent(ctx, HourlyWidgetProvider.class).setAction(ACTION);
        PendingIntent pi = PendingIntent.getBroadcast(ctx, 1001, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        am.cancel(pi);
        // 对齐到下一个 15 分钟整点（:00 / :15 / :30 / :45），让"更新"时间看起来整齐
        long now = System.currentTimeMillis();
        long next = now - now % INTERVAL + INTERVAL;
        am.setInexactRepeating(AlarmManager.RTC, next, INTERVAL, pi);
    }

    /** 立即用缓存重绘（改完卡片外观不用等下一次刷新） */
    public static void repaint(Context ctx) {
        Prefs p = Prefs.get(ctx);
        WeatherData d = p.loadWidgetCache();
        if (d == null) d = p.loadCache();
        if (d != null) renderAll(ctx, d);
    }

    /** 让三种卡片各自按「手机当前位置」重新取数重绘 */
    public static void refreshWidgets(Context ctx) {
        String[] names = {
                HourlyWidgetProvider.class.getName(),
                DailyWidgetProvider.class.getName(),
                NowWidgetProvider.class.getName()
        };
        for (String n : names) {
            try {
                Intent i = new Intent(ACTION);
                i.setClassName(ctx, n);
                ctx.sendBroadcast(i);
            } catch (Exception ignored) {
            }
        }
    }

    /** 用给定数据直接重绘（无定位时的兜底） */
    public static void renderAll(Context ctx, WeatherData d) {
        if (d == null) return;
        AppWidgetManager m = AppWidgetManager.getInstance(ctx);

        int[] ids = m.getAppWidgetIds(new ComponentName(ctx, HourlyWidgetProvider.class));
        for (int id : ids) {
            try {
                int w = widthOf(m, id);
                m.updateAppWidget(id, WidgetBuilder.hourly(ctx, d, w));
            } catch (Exception ignored) {
            }
        }

        ids = m.getAppWidgetIds(new ComponentName(ctx, DailyWidgetProvider.class));
        for (int id : ids) {
            try {
                int w = widthOf(m, id);
                m.updateAppWidget(id, WidgetBuilder.daily(ctx, d, w));
            } catch (Exception ignored) {
            }
        }

        ids = m.getAppWidgetIds(new ComponentName(ctx, NowWidgetProvider.class));
        for (int id : ids) {
            try {
                int w = widthOf(m, id);
                m.updateAppWidget(id, WidgetBuilder.now(ctx, d, w));
            } catch (Exception ignored) {
            }
        }
    }

    static int widthOf(AppWidgetManager m, int id) {
        try {
            android.os.Bundle b = m.getAppWidgetOptions(id);
            int w = b.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250);
            return w <= 0 ? 250 : w;
        } catch (Exception e) {
            return 250;
        }
    }
}