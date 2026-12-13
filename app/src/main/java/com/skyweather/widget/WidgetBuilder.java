package com.skyweather.widget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.widget.RemoteViews;

import com.skyweather.R;
import com.skyweather.data.Prefs;
import com.skyweather.model.WeatherData;
import com.skyweather.ui.MainActivity;
import com.skyweather.util.Lunar;
import com.skyweather.util.T;
import com.skyweather.util.Wx;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/** 桌面卡片渲染 */
public class WidgetBuilder {

    /** 卡片背景透明度的 9 档资源（10% ~ 90%），100% 用默认 bg_widget */
    private static final int[] ALPHA_STEP = {10, 20, 30, 40, 50, 60, 70, 80, 90};
    private static final int[] ALPHA_RES = {
            R.drawable.bg_widget_a10, R.drawable.bg_widget_a20, R.drawable.bg_widget_a30,
            R.drawable.bg_widget_a40, R.drawable.bg_widget_a50, R.drawable.bg_widget_a60,
            R.drawable.bg_widget_a70, R.drawable.bg_widget_a80, R.drawable.bg_widget_a90
    };

    /** 按用户设置的不透明度挑最接近的一档背景 */
    private static int bgRes(int alpha) {
        int best = 100, gap = 100;
        for (int s : ALPHA_STEP) {
            int g = Math.abs(s - alpha);
            if (g < gap) {
                gap = g;
                best = s;
            }
        }
        if (best == 100 || alpha >= 96) return R.drawable.bg_widget;
        for (int i = 0; i < ALPHA_STEP.length; i++) {
            if (ALPHA_STEP[i] == best) return ALPHA_RES[i];
        }
        return R.drawable.bg_widget;
    }

    private static void show(RemoteViews rv, int id, boolean on) {
        try {
            rv.setViewVisibility(id, on ? View.VISIBLE : View.GONE);
        } catch (Exception ignored) {
        }
    }

    private static void applyBg(RemoteViews rv, Prefs p) {
        try {
            rv.setInt(R.id.w_root, "setBackgroundResource", bgRes(p.cardAlpha()));
        } catch (Exception ignored) {
        }
    }

    public static PendingIntent openApp(Context ctx) {
        Intent i = new Intent(ctx, MainActivity.class);
        i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(ctx, 0, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /**
     * 主卡片（彩云天气同款排版）：
     * 上一行 位置 + 空气质量徽标；左边大时钟 + 农历/日期，右边实时温度 + 天气图标；
     * 时钟下方一句话提示；底部横向逐小时 22时 / 23时 / 0时 …
     */
    public static RemoteViews hourly(Context ctx, WeatherData d, int widthDp) {
        RemoteViews rv = new RemoteViews(ctx.getPackageName(), R.layout.widget_hourly);
        long now = System.currentTimeMillis();

        // 位置
        rv.setTextViewText(R.id.w_city, d.cityName);

        // 空气质量徽标
        if (d.aqi >= 0) {
            rv.setViewVisibility(R.id.w_aqi, View.VISIBLE);
            rv.setTextViewText(R.id.w_aqi, d.aqi + " " + Wx.aqiLevel(d.aqi));
            rv.setTextColor(R.id.w_aqi, 0xFFFFFFFF);
        } else {
            rv.setViewVisibility(R.id.w_aqi, View.GONE);
        }

        // 农历 / 公历日期
        String lunar = Lunar.monthDay(now);
        rv.setTextViewText(R.id.w_lunar, lunar);
        rv.setViewVisibility(R.id.w_lunar, lunar.isEmpty() ? View.GONE : View.VISIBLE);
        rv.setTextViewText(R.id.w_date, dateLine(now));

        // 温度 + 图标
        rv.setTextViewText(R.id.w_temp, Math.round(d.temp) + "°");
        rv.setImageViewResource(R.id.w_icon, Wx.icon(d.code, d.isDay == 1));

        // 更新时间 + 点击刷新
        long stamp = d.updatedAt > 0 ? d.updatedAt : now;
        rv.setTextViewText(R.id.w_update, new SimpleDateFormat("HH:mm", Locale.CHINA).format(new Date(stamp)) + "更新");
        rv.setOnClickPendingIntent(R.id.w_refresh, refreshIntent(ctx, HourlyWidgetProvider.class));
        rv.setOnClickPendingIntent(R.id.w_update, refreshIntent(ctx, HourlyWidgetProvider.class));

        // 逐小时 5 列（现在 / 22时 / 23时 / 0时 / 1时）
        bindHours(rv, d, R.id.w_hours, 5, R.layout.item_widget_hour_small, false);

        // 逐日 5 列（今天 / 明天 / 后天 / 周X / 周X）
        bindDays(rv, d, R.id.w_week, 5);

        applyLook(rv, Prefs.get(ctx), true, true, true);
        rv.setOnClickPendingIntent(R.id.w_root, openApp(ctx));
        return rv;
    }

    /** 4×2：城市 / 空气质量 / 农历 / 更新时间 / 逐小时 / 逐日 各自可关 */
    private static void applyLook(RemoteViews rv, Prefs p, boolean withHours, boolean withDays,
                                  boolean withAqi) {
        applyBg(rv, p);
        if (!p.showCardCity()) show(rv, R.id.w_city, false);
        if (withAqi && !p.showCardAqi()) show(rv, R.id.w_aqi, false);
        if (!p.showCardLunar()) show(rv, R.id.w_lunar, false);
        if (!p.showCardUpdate()) show(rv, R.id.w_update, false);
        if (withHours && !p.showCardHours()) show(rv, R.id.w_hours, false);
        if (withDays && !p.showCardDays()) {
            show(rv, R.id.w_div_days, false);
            show(rv, R.id.w_week, false);
        }
    }

    /** 卡片底部那行逐日：今天 / 明天 / 后天 … */
    private static void bindDays(RemoteViews rv, WeatherData d, int container, int count) {
        rv.removeAllViews(container);
        for (int i = 0; i < count && i < d.days.size(); i++) {
            WeatherData.Day dd = d.days.get(i);
            RemoteViews item = new RemoteViews(rv.getPackage(), R.layout.item_widget_day_mini);
            item.setTextViewText(R.id.wd_label, dd.label);
            item.setImageViewResource(R.id.wd_icon, Wx.icon(dd.codeDay, true));
            item.setTextViewText(R.id.wd_temp,
                    Math.round(dd.tmin) + "°/" + Math.round(dd.tmax) + "°");
            rv.addView(container, item);
        }
    }

    /** 「12/12 周六」 */
    public static String dateLine(long millis) {
        SimpleDateFormat md = new SimpleDateFormat("M/d", Locale.CHINA);
        String[] w = {"周日", "周一", "周二", "周三", "周四", "周五", "周六"};
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(millis);
        int idx = c.get(Calendar.DAY_OF_WEEK) - 1;
        if (idx < 0 || idx > 6) idx = 0;
        return md.format(new Date(millis)) + " " + w[idx];
    }

    /** 卡片上的刷新按钮（点哪个卡就刷新哪个卡） */
    static PendingIntent refreshIntent(Context ctx, Class<?> provider) {
        Intent i = new Intent(ctx, provider);
        i.setAction(WidgetRefresh.ACTION);
        int code = provider == DailyWidgetProvider.class ? 8 : 7;
        return PendingIntent.getBroadcast(ctx, code, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** 逐日卡片（按日期）：同样的头部，下面是 今天 / 明天 / 后天 … */
    public static RemoteViews daily(Context ctx, WeatherData d, int widthDp) {
        RemoteViews rv = new RemoteViews(ctx.getPackageName(), R.layout.widget_daily);
        long now = System.currentTimeMillis();

        rv.setTextViewText(R.id.w_city, d.cityName);
        if (d.aqi >= 0) {
            rv.setViewVisibility(R.id.w_aqi, View.VISIBLE);
            rv.setTextViewText(R.id.w_aqi, d.aqi + " " + Wx.aqiLevel(d.aqi));
        } else {
            rv.setViewVisibility(R.id.w_aqi, View.GONE);
        }

        String lunar = Lunar.monthDay(now);
        rv.setTextViewText(R.id.w_lunar, lunar);
        rv.setViewVisibility(R.id.w_lunar, lunar.isEmpty() ? View.GONE : View.VISIBLE);
        rv.setTextViewText(R.id.w_date, dateLine(now));

        rv.setTextViewText(R.id.w_temp, Math.round(d.temp) + "°");
        rv.setImageViewResource(R.id.w_icon, Wx.icon(d.code, d.isDay == 1));

        if (!d.days.isEmpty()) {
            WeatherData.Day f = d.days.get(0);
            rv.setTextViewText(R.id.w_tip, f.label + " " + f.textDay + " "
                    + Math.round(f.tmin) + "°~" + Math.round(f.tmax) + "°");
        } else {
            rv.setTextViewText(R.id.w_tip, d.text);
        }

        long stamp = d.updatedAt > 0 ? d.updatedAt : now;
        rv.setTextViewText(R.id.w_update, new SimpleDateFormat("HH:mm", Locale.CHINA).format(new Date(stamp)) + "更新");
        rv.setOnClickPendingIntent(R.id.w_refresh, refreshIntent(ctx, DailyWidgetProvider.class));

        bindHours(rv, d, R.id.w_hours, 5, R.layout.item_widget_hour_small, true);

        int rows = 4;
        rv.removeAllViews(R.id.w_days);
        for (int i = 0; i < rows && i < d.days.size(); i++) {
            WeatherData.Day dd = d.days.get(i);
            RemoteViews item = new RemoteViews(ctx.getPackageName(), R.layout.item_widget_day);
            item.setTextViewText(R.id.wd_label, dd.label);
            item.setImageViewResource(R.id.wd_icon, Wx.icon(dd.codeDay, true));
            item.setTextViewText(R.id.wd_text, dd.textDay);
            item.setTextViewText(R.id.wd_pop, dd.pop >= 30 ? dd.pop + "%" : "");
            item.setTextViewText(R.id.wd_temp,
                    Math.round(dd.tmin) + "°~" + Math.round(dd.tmax) + "°");
            rv.addView(R.id.w_days, item);
        }

        Prefs p = Prefs.get(ctx);
        applyBg(rv, p);
        if (!p.showCardCity()) show(rv, R.id.w_city, false);
        if (!p.showCardAqi()) show(rv, R.id.w_aqi, false);
        if (!p.showCardLunar()) show(rv, R.id.w_lunar, false);
        if (!p.showCardUpdate()) show(rv, R.id.w_update, false);
        if (!p.showCardHours()) show(rv, R.id.w_hours, false);
        if (!p.showCardDays()) {
            show(rv, R.id.w_div_days, false);
            show(rv, R.id.w_days, false);
        }
        if (!p.showCardTip()) show(rv, R.id.w_tip, false);

        rv.setOnClickPendingIntent(R.id.w_root, openApp(ctx));
        return rv;
    }

    /** 4×1 小卡片：时间 + 农历 + 日期，右侧明天 / 后天的天气与图标 */
    public static RemoteViews now(Context ctx, WeatherData d, int widthDp) {
        RemoteViews rv = new RemoteViews(ctx.getPackageName(), R.layout.widget_now);
        long now = System.currentTimeMillis();

        String lunar = Lunar.monthDay(now);
        rv.setTextViewText(R.id.w_lunar, lunar.isEmpty() ? d.cityName : lunar);
        rv.setTextViewText(R.id.w_date, dateLine(now));

        bindNextDay(rv, d, 1, R.id.w_d1_box, R.id.w_d1_label, R.id.w_d1_icon, R.id.w_d1_temp);
        bindNextDay(rv, d, 2, R.id.w_d2_box, R.id.w_d2_label, R.id.w_d2_icon, R.id.w_d2_temp);
        bindHours(rv, d, R.id.w_hours_now, 3, R.layout.item_widget_hour_mini, false);

        Prefs p = Prefs.get(ctx);
        applyBg(rv, p);
        if (!p.showCardLunar()) show(rv, R.id.w_lunar, false);
        if (!p.showCardHours()) show(rv, R.id.w_hours_now, false);

        rv.setOnClickPendingIntent(R.id.w_root, openApp(ctx));
        return rv;
    }

    /** 卡片里的逐小时条：从下一个整点开始，取 count 个小时 */
    private static void bindHours(RemoteViews rv, WeatherData d, int container,
                                  int count, int itemLayout, boolean withPop) {
        int start = 0;
        while (start < d.hours.size() && d.hours.get(start).isNow) start++;
        rv.removeAllViews(container);
        for (int i = start; i < d.hours.size() && (i - start) < count; i++) {
            WeatherData.Hour h = d.hours.get(i);
            RemoteViews item = new RemoteViews(rv.getPackage(), itemLayout);
            item.setTextViewText(R.id.wh_time, h.label);
            item.setImageViewResource(R.id.wh_icon, Wx.icon(h.code, h.isDay));
            item.setTextViewText(R.id.wh_temp, Math.round(h.temp) + "°");
            if (withPop) {
                if (h.pop >= 30) {
                    item.setTextViewText(R.id.wh_pop, h.pop + "%");
                    item.setViewVisibility(R.id.wh_pop, View.VISIBLE);
                } else {
                    item.setViewVisibility(R.id.wh_pop, View.GONE);
                }
            }
            rv.addView(container, item);
        }
    }

    /** 把 d.days.get(idx) 绑定到一个小格子里（明天 / 后天） */
    private static void bindNextDay(RemoteViews rv, WeatherData d, int idx,
                                    int box, int label, int icon, int temp) {
        if (d.days.size() > idx) {
            WeatherData.Day dd = d.days.get(idx);
            rv.setViewVisibility(box, View.VISIBLE);
            rv.setTextViewText(label, dd.label);
            rv.setImageViewResource(icon, Wx.icon(dd.codeDay, true));
            rv.setTextViewText(temp, Math.round(dd.tmin) + "°/" + Math.round(dd.tmax) + "°");
        } else {
            rv.setViewVisibility(box, View.GONE);
        }
    }

    /** 无数据时的占位（未打开过 App） */
    public static RemoteViews placeholder(Context ctx, int layout) {
        RemoteViews rv = new RemoteViews(ctx.getPackageName(), layout);
        try {
            rv.setTextViewText(R.id.w_city, "打开 App 获取天气");
        } catch (Exception ignored) {
        }
        try {
            rv.setTextViewText(R.id.w_lunar, "打开 App 获取天气");
        } catch (Exception ignored) {
        }
        try {
            rv.setOnClickPendingIntent(R.id.w_root, openApp(ctx));
        } catch (Exception ignored) {
        }
        return rv;
    }
}