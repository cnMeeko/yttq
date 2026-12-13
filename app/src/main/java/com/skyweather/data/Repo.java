package com.skyweather.data;

import android.content.Context;

import com.skyweather.model.WeatherData;
import com.skyweather.util.Wx;

import org.json.JSONObject;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 统一取数入口。
 * 天气实况与预报固定使用 Open-Meteo（免费、免注册、无需 Token），
 * 空气质量走 Open-Meteo Air Quality，同样不需要密钥。
 */
public class Repo {

    public interface Callback {
        void onData(WeatherData d, Exception e);
    }

    private static final ExecutorService POOL = Executors.newFixedThreadPool(3);

    public static ExecutorService pool() {
        return POOL;
    }

    /** 同步取数（必须在线程里调用），结果写入主缓存 */
    public static WeatherData load(Context ctx, City city) throws Exception {
        return load(ctx, city, true);
    }

    /**
     * 同步取数。
     *
     * @param toMainCache 是否写入主缓存；桌面卡片取"手机当前位置"的天气时传 false，
     *                    避免把卡片数据覆盖成 App 里选中的城市
     */
    public static WeatherData load(Context ctx, City city, boolean toMainCache) throws Exception {
        Prefs p = Prefs.get(ctx);
        WeatherData d = OpenMeteoClient.fetch(city);
        fillAqi(ctx, d);
        if (toMainCache) p.saveCache(d);
        return d;
    }

    /** 空气质量（Open-Meteo Air Quality，免 key） */
    private static void fillAqi(Context ctx, WeatherData d) {
        try {
            String u = "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=" + d.lat
                    + "&longitude=" + d.lon + "&current=us_aqi,pm2_5&timezone=Asia%2FShanghai";
            JSONObject o = new JSONObject(Http.get(u));
            JSONObject cur = o.optJSONObject("current");
            if (cur != null) {
                int aqi = (int) Math.round(cur.optDouble("us_aqi", -1));
                if (d.aqi < 0) d.aqi = aqi;
            }
            if (d.aqi >= 0) d.aqiLevel = Wx.aqiLevel(d.aqi);
        } catch (Exception ignored) {
        }
    }

    /** 异步取数，回调在主线程 */
    public static void loadAsync(final Context ctx, final City city, final Callback cb) {
        loadAsync(ctx, city, true, cb);
    }

    public static void loadAsync(final Context ctx, final City city, final boolean toMainCache,
                                 final Callback cb) {
        POOL.execute(new Runnable() {
            @Override
            public void run() {
                final WeatherData[] r = new WeatherData[1];
                final Exception[] e = new Exception[1];
                try {
                    r[0] = load(ctx, city, toMainCache);
                } catch (Exception ex) {
                    e[0] = ex;
                }
                new android.os.Handler(android.os.Looper.getMainLooper()).post(new Runnable() {
                    @Override
                    public void run() {
                        cb.onData(r[0], e[0]);
                    }
                });
            }
        });
    }
}