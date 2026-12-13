package com.skyweather.ui;

import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.skyweather.R;
import com.skyweather.data.City;
import com.skyweather.data.Prefs;
import com.skyweather.data.Repo;
import com.skyweather.model.WeatherData;
import com.skyweather.util.T;
import com.skyweather.util.Wx;
import com.skyweather.widget.WidgetRefresh;

import java.util.List;

public class MainActivity extends AppCompatActivity {

    private Prefs prefs;
    private City city;
    private WeatherData data;
    private boolean loading;

    private View root;
    private SwipeRefreshLayout refreshView;
    private TextView tvCity, tvUpdate, tvTemp, tvWx, tvFeel, tvMeta, tvPrecipTitle;
    private ImageView imgWx;
    private HourlyBandView band;
    private PrecipChartView chart;
    private LinearLayout listDays, cityBar;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        prefs = Prefs.get(this);
        city = prefs.city();
        bindViews();
        buildChips();

        WeatherData cache = prefs.loadCache();
        if (cache != null) bind(cache);

        refreshView.setColorSchemeColors(0xFF7FD4FF);
        refreshView.setOnRefreshListener(new SwipeRefreshLayout.OnRefreshListener() {
            @Override
            public void onRefresh() {
                load(true);
            }
        });

        View.OnClickListener openCity = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, CityActivity.class));
            }
        };
        findViewById(R.id.btn_city).setOnClickListener(openCity);
        tvCity.setOnClickListener(openCity);

        findViewById(R.id.btn_refresh).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                load(true);
            }
        });
        findViewById(R.id.btn_settings).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, SettingsActivity.class));
            }
        });
        findViewById(R.id.card_map).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, MapActivity.class));
            }
        });

        WidgetRefresh.schedule(this);
        load(false);
    }

    private void bindViews() {
        root = findViewById(R.id.root);
        refreshView = findViewById(R.id.refresh);
        tvCity = findViewById(R.id.tv_city);
        tvUpdate = findViewById(R.id.tv_update);
        tvTemp = findViewById(R.id.tv_temp);
        tvWx = findViewById(R.id.tv_wx);
        tvFeel = findViewById(R.id.tv_feel);
        tvMeta = findViewById(R.id.tv_meta);
        tvPrecipTitle = findViewById(R.id.tv_precip_title);
        imgWx = findViewById(R.id.img_wx);
        band = findViewById(R.id.band);
        chart = findViewById(R.id.chart_precip);
        listDays = findViewById(R.id.list_days);
        cityBar = findViewById(R.id.city_bar);
    }

    /** 顶部城市标签：每个已添加城市一个，末尾是「+ 添加」 */
    private void buildChips() {
        if (cityBar == null) return;
        cityBar.removeAllViews();
        List<City> list = prefs.cities();
        int cur = prefs.index();
        for (int i = 0; i < list.size(); i++) {
            final int idx = i;
            City c = list.get(i);
            TextView chip = chip(c.name, i == cur);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (idx == prefs.index()) return;
                    prefs.setIndex(idx);
                    city = prefs.city();
                    buildChips();
                    load(false);
                }
            });
            chip.setOnLongClickListener(new View.OnLongClickListener() {
                @Override
                public boolean onLongClick(View v) {
                    confirmRemove(idx);
                    return true;
                }
            });
            cityBar.addView(chip);
        }
        TextView add = chip("+", false);
        add.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, CityActivity.class));
            }
        });
        cityBar.addView(add);
    }

    private TextView chip(String text, boolean selected) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        t.setTextColor(selected ? 0xFF062033 : 0xFFFFFFFF);
        t.setGravity(Gravity.CENTER);
        int pl = dp(12), pt = dp(5);
        t.setPadding(pl, pt, pl, pt);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(15));
        g.setColor(selected ? 0xFFFFFFFF : 0x26FFFFFF);
        if (!selected) g.setStroke(dp(1), 0x40FFFFFF);
        t.setBackground(g);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = dp(6);
        t.setLayoutParams(lp);
        return t;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private void confirmRemove(final int idx) {
        final List<City> list = prefs.cities();
        if (list.size() <= 1) {
            Toast.makeText(this, "至少保留一个城市", Toast.LENGTH_SHORT).show();
            return;
        }
        final String name = list.get(idx).name;
        new AlertDialog.Builder(this)
                .setTitle("移除城市")
                .setMessage("不再显示「" + name + "」的天气？")
                .setNegativeButton("取消", null)
                .setPositiveButton("移除", new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface d, int w) {
                        prefs.removeCity(idx);
                        city = prefs.city();
                        buildChips();
                        load(false);
                    }
                })
                .show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        buildChips();
        City cur = prefs.city();
        boolean changed = data == null || !cur.name.equals(data.cityName);
        boolean stale = data == null || System.currentTimeMillis() - data.updatedAt > 15 * 60 * 1000L;
        if (!city.name.equals(cur.name)) {
            city = cur;
            changed = true;
        }
        if (changed || stale) load(false);
    }

    private void load(final boolean manual) {
        if (loading) return;
        loading = true;
        if (manual) refreshView.setRefreshing(true);
        tvUpdate.setText("正在获取天气…");

        Repo.loadAsync(this, city, new Repo.Callback() {
            @Override
            public void onData(WeatherData d, Exception e) {
                loading = false;
                refreshView.setRefreshing(false);
                if (d != null) {
                    data = d;
                    bind(d);
                    // 卡片显示的是手机当前位置的天气，让它自己按定位重取一次
                    WidgetRefresh.refreshWidgets(MainActivity.this);
                } else {
                    tvUpdate.setText("更新失败，下拉重试");
                    if (manual && e != null) {
                        Toast.makeText(MainActivity.this, "获取失败：" + e.getMessage(),
                                Toast.LENGTH_SHORT).show();
                    }
                }
            }
        });
    }

    private void bind(WeatherData d) {
        boolean night = d.isDay == 0;
        int[] c = Wx.bg(d.code, d.isDay == 1, night);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, c);
        root.setBackground(g);

        tvCity.setText(d.cityName);
        tvTemp.setText(String.valueOf(Math.round(d.temp)));
        tvWx.setText(d.text);
        tvFeel.setText("体感 " + Math.round(d.feelsLike) + "°");
        imgWx.setImageResource(Wx.icon(d.code, d.isDay == 1));

        StringBuilder meta = new StringBuilder();
        meta.append("湿度 ").append(d.humidity).append("%");
        if (d.windDir != null && !d.windDir.isEmpty()) {
            meta.append(" · ").append(d.windDir).append("风 ").append(d.windLevel);
        }
        if (d.pressure > 0) {
            meta.append(" · ").append(Math.round(d.pressure)).append(" hPa");
        }
        if (d.aqi >= 0) {
            meta.append(" · 空气 ").append(d.aqiLevel).append(" ").append(d.aqi);
        }
        tvMeta.setText(meta.toString());

        String tip = d.tip == null || d.tip.isEmpty() ? "未来两小时" : d.tip;
        tvPrecipTitle.setText(tip);
        chart.setData(d.minutes);
        band.setData(d.hours);

        listDays.removeAllViews();
        for (WeatherData.Day dd : d.days) {
            View row = getLayoutInflater().inflate(R.layout.item_day, listDays, false);
            TextView label = row.findViewById(R.id.d_label);
            TextView date = row.findViewById(R.id.d_date);
            ImageView icon = row.findViewById(R.id.d_icon);
            TextView text = row.findViewById(R.id.d_text);
            TextView pop = row.findViewById(R.id.d_pop);
            TextView temp = row.findViewById(R.id.d_temp);

            label.setText(dd.label);
            date.setText(dd.date);
            icon.setImageResource(Wx.icon(dd.codeDay, true));
            text.setText(dd.textDay);
            pop.setText(dd.pop >= 20 ? dd.pop + "%" : "");
            temp.setText(Math.round(dd.tmax) + "° / " + Math.round(dd.tmin) + "°");
            listDays.addView(row);
        }

        tvUpdate.setText(T.ago(d.updatedAt) + " · " + T.hm(d.updatedAt));
    }
}
