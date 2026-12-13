package com.skyweather;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;

import androidx.test.core.app.ApplicationProvider;

import com.skyweather.data.City;
import com.skyweather.data.Prefs;
import com.skyweather.model.WeatherData;
import com.skyweather.ui.MainActivity;
import com.skyweather.util.T;
import com.skyweather.util.Wx;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.List;

/** 冒烟测试：布局能 inflate、主界面能启动、云图地址拼接正确 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class SmokeTest {

    private Context ctx() {
        return ApplicationProvider.getApplicationContext();
    }

    @Test
    public void inflateAllLayouts() {
        LayoutInflater in = LayoutInflater.from(ctx());
        int[] layouts = {
                R.layout.activity_main,
                R.layout.activity_city,
                R.layout.activity_settings,
                R.layout.activity_card_settings,
                R.layout.item_day,
                R.layout.item_city,
                R.layout.widget_hourly,
                R.layout.widget_daily,
                R.layout.widget_now,
                R.layout.item_widget_hour,
                R.layout.item_widget_hour_small,
                R.layout.item_widget_hour_mini,
                R.layout.item_widget_day,
                R.layout.item_widget_day_mini,
                R.layout.activity_map
        };
        for (int id : layouts) {
            View v = in.inflate(id, null, false);
            assertNotNull("inflate failed: " + id, v);
        }
    }

    @Test
    public void iconsResolve() {
        int[] codes = {0, 1, 2, 3, 45, 51, 61, 65, 71, 82, 95};
        for (int c : codes) {
            assertTrue(Wx.icon(c, true) != 0);
            assertTrue(Wx.icon(c, false) != 0);
            assertTrue(Wx.text(c) != null);
        }
        assertNotNull(Wx.bg(0, true, false));
    }

    @Test
    public void mainActivityStarts() {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).create().get();
        assertNotNull(a);
    }

    @Test
    public void cacheRoundTrip() {
        Prefs p = Prefs.get(ctx());
        WeatherData d = new WeatherData();
        d.cityName = "漳州";
        d.temp = 21.4;
        d.code = 3;
        d.text = "阴";
        d.updatedAt = System.currentTimeMillis();
        WeatherData.Hour h = new WeatherData.Hour();
        h.time = System.currentTimeMillis();
        h.label = "现在";
        h.temp = 21;
        h.code = 3;
        d.hours.add(h);
        WeatherData.Day dd = new WeatherData.Day();
        dd.label = "今天";
        dd.tmax = 23;
        dd.tmin = 15;
        d.days.add(dd);
        p.saveCache(d);

        WeatherData back = p.loadCache();
        assertNotNull(back);
        assertTrue("漳州".equals(back.cityName));
        assertTrue(back.hours.size() == 1);
        List<WeatherData.Day> days = back.days;
        assertTrue(days.size() == 1);
    }

    @Test
    public void timeHelpers() {
        long now = System.currentTimeMillis();
        assertNotNull(T.hm(now));
        assertNotNull(T.hourLabel(now));
        assertNotNull(T.dayLabel(now));
        assertTrue(T.align15(now) <= now);
        assertNotNull(T.parseIso("2026-12-12T20:45"));
        assertTrue(T.parseIso("2026-12-12T20:45") > 0);
    }

    @Test
    public void cityLookup() {
        City c = new City("漳州", "福建", 24.513, 117.6471);
        assertTrue(c.toJson().optString("name").equals("漳州"));
    }

    @Test
    public void lunarAndDateLine() throws Exception {
        long t = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.CHINA)
                .parse("2026-12-12 21:27").getTime();
        String lunar = com.skyweather.util.Lunar.monthDay(t);
        assertTrue("lunar=" + lunar, "冬月初四".equals(lunar));
        String line = com.skyweather.widget.WidgetBuilder.dateLine(t);
        assertTrue("date=" + line, line.endsWith("周六"));
        assertTrue("date=" + line, line.startsWith("12/12"));
    }

    @Test
    public void hourlyWidgetBuilds() {
        WeatherData d = new WeatherData();
        d.cityName = "漳州";
        d.temp = 16;
        d.code = 3;
        d.text = "阴";
        d.aqi = 35;
        d.aqiLevel = "优";
        d.tip = "未来两小时不会下雨呢";
        d.updatedAt = System.currentTimeMillis();
        for (int i = 0; i < 8; i++) {
            WeatherData.Hour h = new WeatherData.Hour();
            h.time = System.currentTimeMillis() + i * 3600000L;
            h.label = i == 0 ? "现在" : (21 + i) % 24 + "时";
            h.temp = 16;
            h.code = 3;
            h.isNow = i == 0;
            d.hours.add(h);
        }
        String[] labels = {"今天", "明天", "后天", "周三", "周四"};
        for (int i = 0; i < labels.length; i++) {
            WeatherData.Day dd = new WeatherData.Day();
            dd.label = labels[i];
            dd.codeDay = 3;
            dd.textDay = "阴";
            dd.tmin = 15;
            dd.tmax = 23;
            d.days.add(dd);
        }
        android.widget.RemoteViews rv = com.skyweather.widget.WidgetBuilder.hourly(ctx(), d, 320);
        assertNotNull(rv);
        View v = rv.apply(ctx(), new android.widget.FrameLayout(ctx()));
        assertNotNull(v.findViewById(R.id.w_clock));
        assertNotNull(v.findViewById(R.id.w_aqi));
        assertTrue(v.findViewById(R.id.w_hours) instanceof android.view.ViewGroup);
        assertTrue(((android.view.ViewGroup) v.findViewById(R.id.w_hours)).getChildCount() == 5);
        assertTrue(((android.view.ViewGroup) v.findViewById(R.id.w_week)).getChildCount() == 5);
    }

    private WeatherData fakeWeek() {
        WeatherData d = new WeatherData();
        d.cityName = "漳州";
        d.temp = 16;
        d.code = 3;
        d.text = "阴";
        d.aqi = 35;
        d.aqiLevel = "优";
        d.updatedAt = System.currentTimeMillis();
        String[] labels = {"今天", "明天", "后天", "周三", "周四"};
        for (int i = 0; i < labels.length; i++) {
            WeatherData.Day dd = new WeatherData.Day();
            dd.label = labels[i];
            dd.codeDay = 3;
            dd.textDay = "阴";
            dd.tmax = 23;
            dd.tmin = 15;
            dd.pop = 10;
            d.days.add(dd);
        }
        for (int i = 0; i < 8; i++) {
            WeatherData.Hour h = new WeatherData.Hour();
            h.time = System.currentTimeMillis() + i * 3600000L;
            h.label = i == 0 ? "现在" : (21 + i) % 24 + "时";
            h.temp = 16;
            h.code = 3;
            h.isNow = i == 0;
            d.hours.add(h);
        }
        return d;
    }

    @Test
    public void dailyWidgetBuilds() {
        View v = com.skyweather.widget.WidgetBuilder.daily(ctx(), fakeWeek(), 320)
                .apply(ctx(), new android.widget.FrameLayout(ctx()));
        assertNotNull(v.findViewById(R.id.w_clock));
        assertNotNull(v.findViewById(R.id.w_lunar));
        android.view.ViewGroup days = v.findViewById(R.id.w_days);
        assertTrue(days.getChildCount() == 4);
    }

    @Test
    public void nowWidgetBuilds() {
        View v = com.skyweather.widget.WidgetBuilder.now(ctx(), fakeWeek(), 320)
                .apply(ctx(), new android.widget.FrameLayout(ctx()));
        assertNotNull(v.findViewById(R.id.w_clock));
        assertNotNull(v.findViewById(R.id.w_lunar));
        assertNotNull(v.findViewById(R.id.w_date));
        // 明天 / 后天两块都应有图标
        android.widget.ImageView d1 = v.findViewById(R.id.w_d1_icon);
        android.widget.ImageView d2 = v.findViewById(R.id.w_d2_icon);
        assertNotNull(d1);
        assertNotNull(d2);
        assertTrue(d1.getVisibility() == View.VISIBLE);
        assertTrue(d2.getVisibility() == View.VISIBLE);
    }

    /** 卡片结构检查：4×3 要有时钟/农历/日期 + 5 行日预报；4×1 要有时钟/农历/日期 + 明天后天 */
    @Test
    public void widgetStructureComplete() {
        View daily = com.skyweather.widget.WidgetBuilder.daily(ctx(), fakeWeek(), 320)
                .apply(ctx(), new android.widget.FrameLayout(ctx()));
        assertNotNull(daily.findViewById(R.id.w_clock));
        assertNotNull(daily.findViewById(R.id.w_lunar));
        assertNotNull(daily.findViewById(R.id.w_date));
        assertTrue(((android.view.ViewGroup) daily.findViewById(R.id.w_days)).getChildCount() == 4);
        assertTrue(((android.view.ViewGroup) daily.findViewById(R.id.w_hours)).getChildCount() == 5);

        View now = com.skyweather.widget.WidgetBuilder.now(ctx(), fakeWeek(), 320)
                .apply(ctx(), new android.widget.FrameLayout(ctx()));
        assertNotNull(now.findViewById(R.id.w_clock));
        assertTrue(now.findViewById(R.id.w_d1_icon).getVisibility() == View.VISIBLE);
        assertTrue(now.findViewById(R.id.w_d2_icon).getVisibility() == View.VISIBLE);
        android.widget.TextView l = now.findViewById(R.id.w_d1_label);
        android.widget.TextView l2 = now.findViewById(R.id.w_d2_label);
        assertTrue("明天".equals(l.getText().toString()));
        assertTrue("后天".equals(l2.getText().toString()));
        assertTrue(((android.view.ViewGroup) now.findViewById(R.id.w_hours_now)).getChildCount() == 3);
    }
}