package com.skyweather.data;

import android.content.Context;
import android.content.SharedPreferences;

import com.skyweather.model.WeatherData;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** 本地存储：多城市列表、当前城市、天气缓存（供桌面卡片使用） */
public class Prefs {

    private static Prefs s;
    private final SharedPreferences sp;

    /** 老版本单城市用的键，读到就迁移进列表 */
    private static final String OLD_CITY = "city";
    private static final String KEY_CITIES = "cities";
    private static final String KEY_INDEX = "cityIndex";

    private Prefs(Context c) {
        sp = c.getApplicationContext().getSharedPreferences("sky", Context.MODE_PRIVATE);
    }

    public static synchronized Prefs get(Context c) {
        if (s == null) s = new Prefs(c);
        return s;
    }

    // ---------- 多城市 ----------

    /** 已添加的城市；老数据只有单城市时自动迁移成一条 */
    public List<City> cities() {
        List<City> out = new ArrayList<>();
        try {
            String j = sp.getString(KEY_CITIES, "");
            if (!j.isEmpty()) {
                JSONArray a = new JSONArray(j);
                for (int i = 0; i < a.length(); i++) {
                    City c = City.fromJson(a.optJSONObject(i));
                    if (c != null && c.name != null && !c.name.isEmpty()) out.add(c);
                }
            }
        } catch (Exception ignored) {
        }
        if (out.isEmpty()) {
            out.add(oldCity());
            persist(out);
        }
        return out;
    }

    public void setCities(List<City> list) {
        if (list == null || list.isEmpty()) return;
        persist(list);
        if (index() >= list.size()) setIndex(0);
    }

    private void persist(List<City> list) {
        try {
            JSONArray a = new JSONArray();
            for (City c : list) a.put(c.toJson());
            sp.edit().putString(KEY_CITIES, a.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    private City oldCity() {
        try {
            String j = sp.getString(OLD_CITY, "");
            if (!j.isEmpty()) {
                City c = City.fromJson(new JSONObject(j));
                if (c != null && c.name != null && !c.name.isEmpty()) return c;
            }
        } catch (Exception ignored) {
        }
        return new City("漳州", "福建", 24.5130, 117.6471);
    }

    public int index() {
        int i = sp.getInt(KEY_INDEX, 0);
        int n = cities().size();
        if (n == 0) return 0;
        if (i < 0) i = 0;
        if (i >= n) i = n - 1;
        return i;
    }

    public void setIndex(int i) {
        sp.edit().putInt(KEY_INDEX, Math.max(0, i)).apply();
    }

    /** 当前选中的城市 */
    public City city() {
        List<City> l = cities();
        int i = index();
        return l.get(Math.min(i, l.size() - 1));
    }

    /** 老接口：选中指定城市，列表里没有就追加 */
    public void setCity(City c) {
        List<City> l = cities();
        int at = find(l, c);
        if (at < 0) {
            l.add(c);
            at = l.size() - 1;
        } else {
            l.set(at, c);
        }
        persist(l);
        setIndex(at);
    }

    /** 追加城市；已存在（同名或同坐标）就返回已有下标并更新坐标 */
    public int addCity(City c) {
        List<City> l = cities();
        int at = find(l, c);
        if (at < 0) {
            l.add(c);
            at = l.size() - 1;
        } else {
            l.set(at, c);
        }
        persist(l);
        setIndex(at);
        return at;
    }

    /** 删除第 i 个城市，至少保留一个 */
    public boolean removeCity(int i) {
        List<City> l = cities();
        if (l.size() <= 1 || i < 0 || i >= l.size()) return false;
        l.remove(i);
        persist(l);
        int keep = index();
        if (keep >= l.size()) keep = l.size() - 1;
        if (i < keep) keep--;
        setIndex(Math.max(0, keep));
        return true;
    }

    public boolean hasCity(City c) {
        return find(cities(), c) >= 0;
    }

    private int find(List<City> l, City c) {
        if (c == null) return -1;
        for (int i = 0; i < l.size(); i++) {
            City x = l.get(i);
            if (x.name != null && x.name.equals(c.name)) return i;
            if (Math.abs(x.lat - c.lat) < 0.01 && Math.abs(x.lon - c.lon) < 0.01) return i;
        }
        return -1;
    }

    // ---------- 桌面卡片外观 ----------

    /** 卡片背景不透明度 0~100 */
    public int cardAlpha() {
        int v = sp.getInt("cardAlpha", 100);
        if (v < 10) v = 10;
        if (v > 100) v = 100;
        return v;
    }

    public void setCardAlpha(int v) {
        sp.edit().putInt("cardAlpha", Math.max(10, Math.min(100, v))).apply();
    }

    public boolean showCardCity() {
        return sp.getBoolean("cardCity", true);
    }

    public boolean showCardLunar() {
        return sp.getBoolean("cardLunar", true);
    }

    public boolean showCardAqi() {
        return sp.getBoolean("cardAqi", true);
    }

    public boolean showCardUpdate() {
        return sp.getBoolean("cardUpdate", true);
    }

    public boolean showCardHours() {
        return sp.getBoolean("cardHours", true);
    }

    public boolean showCardDays() {
        return sp.getBoolean("cardDays", true);
    }

    public boolean showCardTip() {
        return sp.getBoolean("cardTip", true);
    }

    public void setCardItem(String key, boolean on) {
        sp.edit().putBoolean(key, on).apply();
    }

    // ---------- 天气缓存（跨进程共享给桌面卡片） ----------

    /** App 主界面用；卡片用 saveWidgetCache 单独存，避免互相覆盖 */
    public void saveCache(WeatherData d) {
        putCache("cache", d);
    }

    public WeatherData loadCache() {
        return getCache("cache");
    }

    /** 卡片（跟随手机定位）专用缓存 */
    public void saveWidgetCache(WeatherData d) {
        putCache("wcache", d);
    }

    public WeatherData loadWidgetCache() {
        return getCache("wcache");
    }

    private void putCache(String key, WeatherData d) {
        try {
            JSONObject o = new JSONObject();
            o.put("city", d.cityName);
            o.put("lat", d.lat);
            o.put("lon", d.lon);
            o.put("ts", d.updatedAt);
            o.put("temp", d.temp);
            o.put("feels", d.feelsLike);
            o.put("hum", d.humidity);
            o.put("ws", d.windSpeed);
            o.put("wd", d.windDir);
            o.put("pres", d.pressure);
            o.put("code", d.code);
            o.put("text", d.text);
            o.put("aqi", d.aqi);
            o.put("day", d.isDay);
            o.put("src", d.source);
            o.put("tip", d.tip);

            JSONArray hs = new JSONArray();
            for (int i = 0; i < d.hours.size() && i < 48; i++) {
                WeatherData.Hour h = d.hours.get(i);
                JSONObject ho = new JSONObject();
                ho.put("t", h.time);
                ho.put("lb", h.label);
                ho.put("v", h.temp);
                ho.put("c", h.code);
                ho.put("p", h.pop);
                ho.put("d", h.isDay);
                hs.put(ho);
            }
            o.put("hours", hs);

            JSONArray ds = new JSONArray();
            for (int i = 0; i < d.days.size() && i < 7; i++) {
                WeatherData.Day dd = d.days.get(i);
                JSONObject dOj = new JSONObject();
                dOj.put("date", dd.date);
                dOj.put("lb", dd.label);
                dOj.put("cd", dd.codeDay);
                dOj.put("td", dd.textDay);
                dOj.put("tn", dd.textNight);
                dOj.put("mx", dd.tmax);
                dOj.put("mn", dd.tmin);
                dOj.put("pp", dd.pop);
                ds.put(dOj);
            }
            o.put("days", ds);

            sp.edit().putString(key, o.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    private WeatherData getCache(String key) {
        try {
            String j = sp.getString(key, "");
            if (j.isEmpty()) return null;
            JSONObject o = new JSONObject(j);
            WeatherData d = new WeatherData();
            d.cityName = o.optString("city");
            d.lat = o.optDouble("lat");
            d.lon = o.optDouble("lon");
            d.updatedAt = o.optLong("ts");
            d.temp = o.optDouble("temp");
            d.feelsLike = o.optDouble("feels");
            d.humidity = o.optInt("hum");
            d.windSpeed = o.optDouble("ws");
            d.windDir = o.optString("wd");
            d.pressure = o.optDouble("pres");
            d.code = o.optInt("code");
            d.text = o.optString("text");
            d.aqi = o.optInt("aqi", -1);
            d.isDay = o.optInt("day", 1);
            d.source = o.optString("src");
            d.tip = o.optString("tip");

            JSONArray hs = o.optJSONArray("hours");
            if (hs != null) {
                for (int i = 0; i < hs.length(); i++) {
                    JSONObject ho = hs.getJSONObject(i);
                    WeatherData.Hour h = new WeatherData.Hour();
                    h.time = ho.optLong("t");
                    h.label = ho.optString("lb");
                    h.temp = ho.optDouble("v");
                    h.code = ho.optInt("c");
                    h.pop = ho.optInt("p");
                    h.isDay = ho.optBoolean("d", true);
                    d.hours.add(h);
                }
            }
            JSONArray ds = o.optJSONArray("days");
            if (ds != null) {
                for (int i = 0; i < ds.length(); i++) {
                    JSONObject dOj = ds.getJSONObject(i);
                    WeatherData.Day dd = new WeatherData.Day();
                    dd.date = dOj.optString("date");
                    dd.label = dOj.optString("lb");
                    dd.codeDay = dOj.optInt("cd");
                    dd.textDay = dOj.optString("td");
                    dd.textNight = dOj.optString("tn");
                    dd.tmax = dOj.optDouble("mx");
                    dd.tmin = dOj.optDouble("mn");
                    dd.pop = dOj.optInt("pp");
                    d.days.add(dd);
                }
            }
            return d.updatedAt > 0 ? d : null;
        } catch (Exception e) {
            return null;
        }
    }
}