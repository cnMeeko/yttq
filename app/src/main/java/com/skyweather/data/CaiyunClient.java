package com.skyweather.data;

import com.skyweather.model.WeatherData;
import com.skyweather.util.T;
import com.skyweather.util.Wx;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * 彩云天气 API（v2.5）。用户在设置里填入自己的 token 后启用，
 * 可获得与彩云天气 App 一致的分钟级降水预报。
 */
public class CaiyunClient {

    public static WeatherData fetch(City city, String token) throws Exception {
        String url = "https://api.caiyunapp.com/v2.5/" + token + "/" + city.lon + "," + city.lat
                + "/weather.json?alert=true&dailysteps=7&hourlysteps=48";
        JSONObject root = new JSONObject(Http.get(url));
        if (!"ok".equalsIgnoreCase(root.optString("status"))) {
            throw new Exception("caiyun status " + root.optString("status"));
        }
        JSONObject result = root.optJSONObject("result");
        if (result == null) throw new Exception("no result");

        WeatherData d = new WeatherData();
        d.cityName = city.name;
        d.lat = city.lat;
        d.lon = city.lon;
        d.updatedAt = System.currentTimeMillis();
        d.source = "彩云天气";

        JSONObject rt = result.optJSONObject("realtime");
        if (rt != null) {
            d.temp = rt.optDouble("temperature", 0);
            d.feelsLike = rt.optDouble("apparent_temperature", d.temp);
            d.humidity = (int) Math.round(rt.optDouble("humidity", 0) * 100);
            d.precip = rt.optDouble("precipitation_2h", 0);
            d.code = Wx.fromSkycon(rt.optString("skycon"));
            d.text = skyconText(rt.optString("skycon"));
            d.pressure = rt.optDouble("pressure", 0) / 100.0;   // Pa -> hPa
            d.aqi = (int) Math.round(rt.optDouble("aqi", -1));
            JSONObject wind = rt.optJSONObject("wind");
            if (wind != null) {
                d.windSpeed = wind.optDouble("speed", 0);
                d.windDeg = wind.optDouble("direction", 0);
                d.windDir = Wx.windDir(d.windDeg);
                d.windLevel = Wx.windLevel(d.windSpeed);
            }
            String sk = rt.optString("skycon");
            d.isDay = sk.endsWith("_NIGHT") ? 0 : 1;
        }

        // ---------- 分钟级降水：未来两小时，每 1 分钟 ----------
        JSONObject minutely = result.optJSONObject("minutely");
        if (minutely != null) {
            JSONArray p2h = minutely.optJSONArray("precipitation_2h");
            JSONArray prob = minutely.optJSONArray("probability");
            if (p2h != null) {
                long base = d.updatedAt;
                for (int i = 0; i < p2h.length() && d.minutes.size() < 8; i += 15) {
                    WeatherData.Minute m = new WeatherData.Minute();
                    m.time = base + i * T.MIN;
                    double sum = 0;
                    for (int k = i; k < Math.min(i + 15, p2h.length()); k++) {
                        sum += p2h.optDouble(k, 0);
                    }
                    m.precip = sum / 15.0;
                    m.pop = prob == null ? 0 : (int) prob.optDouble(i, 0);
                    d.minutes.add(m);
                }
            }
        }

        // ---------- 逐小时 ----------
        JSONObject hourly = result.optJSONObject("hourly");
        if (hourly != null) {
            JSONArray temps = hourly.optJSONArray("temperature");
            JSONArray skies = hourly.optJSONArray("skycon");
            JSONArray pr = hourly.optJSONArray("precipitation");
            JSONArray pp = hourly.optJSONArray("precipitation_probability");
            int n = temps == null ? 0 : temps.length();
            for (int i = 0; i < n && d.hours.size() < 48; i++) {
                JSONObject to = temps.optJSONObject(i);
                if (to == null) continue;
                WeatherData.Hour h = new WeatherData.Hour();
                h.time = T.parseIso(to.optString("time"));
                h.temp = to.optDouble("value", 0);
                String sky = skies == null ? "" : skies.optJSONObject(i) == null ? "" : skies.optJSONObject(i).optString("value");
                h.code = Wx.fromSkycon(sky);
                h.isDay = !sky.endsWith("_NIGHT");
                if (pr != null && pr.optJSONObject(i) != null) {
                    h.precip = pr.optJSONObject(i).optDouble("value", 0);
                }
                if (pp != null) h.pop = (int) pp.optDouble(i, 0);
                if (i == 0) {
                    h.label = "现在";
                    h.isNow = true;
                } else {
                    h.label = T.hourLabel(h.time);
                }
                d.hours.add(h);
            }
        }

        // ---------- 逐日 ----------
        JSONObject daily = result.optJSONObject("daily");
        if (daily != null) {
            JSONArray tArr = daily.optJSONArray("temperature");
            JSONArray sArr = daily.optJSONArray("skycon");
            JSONArray astro = daily.optJSONArray("astro");
            int n = tArr == null ? 0 : tArr.length();
            for (int i = 0; i < n && d.days.size() < 7; i++) {
                JSONObject to = tArr.optJSONObject(i);
                if (to == null) continue;
                WeatherData.Day dd = new WeatherData.Day();
                long t = T.parseIso(to.optString("date"));
                dd.date = T.md2(t);
                dd.label = T.dayLabel(t);
                dd.tmax = to.optDouble("max", 0);
                dd.tmin = to.optDouble("min", 0);
                String sky = sArr == null || sArr.optJSONObject(i) == null ? "" : sArr.optJSONObject(i).optString("value");
                dd.codeDay = Wx.fromSkycon(sky);
                dd.textDay = skyconText(sky);
                dd.textNight = dd.textDay;
                if (astro != null && astro.optJSONObject(i) != null) {
                    JSONObject ao = astro.optJSONObject(i);
                    dd.sunrise = ao.optJSONObject("sunrise") == null ? "" : ao.optJSONObject("sunrise").optString("time");
                    dd.sunset = ao.optJSONObject("sunset") == null ? "" : ao.optJSONObject("sunset").optString("time");
                    if (i == 0) {
                        d.sunrise = fmtClock(dd.sunrise);
                        d.sunset = fmtClock(dd.sunset);
                    }
                }
                d.days.add(dd);
            }
        }

        d.tip = buildTip(d);
        return d;
    }

    private static String fmtClock(String s) {
        // "HH:mm" 或 ISO 时间
        if (s == null || s.isEmpty()) return "";
        if (s.length() <= 5) return s;
        long t = T.parseIso(s);
        return t > 0 ? T.hm(t) : s;
    }

    static String skyconText(String s) {
        if (s == null) return "多云";
        switch (s) {
            case "CLEAR_DAY": return "晴";
            case "CLEAR_NIGHT": return "晴";
            case "PARTLY_CLOUDY_DAY": return "多云";
            case "PARTLY_CLOUDY_NIGHT": return "多云";
            case "CLOUDY": return "阴";
            case "LIGHT_HAZE": return "轻度雾霾";
            case "MODERATE_HAZE": return "中度雾霾";
            case "HEAVY_HAZE": return "重度雾霾";
            case "LIGHT_RAIN": return "小雨";
            case "MODERATE_RAIN": return "中雨";
            case "HEAVY_RAIN": return "大雨";
            case "STORM_RAIN": return "暴雨";
            case "FOG": return "雾";
            case "LIGHT_SNOW": return "小雪";
            case "MODERATE_SNOW": return "中雪";
            case "HEAVY_SNOW": return "大雪";
            case "STORM_SNOW": return "暴雪";
            case "DUST": return "浮尘";
            case "SAND": return "沙尘";
            case "WIND": return "大风";
            default: return "多云";
        }
    }

    private static String buildTip(WeatherData d) {
        if (d.minutes.isEmpty()) return "";
        for (int i = 0; i < d.minutes.size(); i++) {
            if (d.minutes.get(i).precip > 0.03) {
                if (i == 0) return "正在下雨，出门记得带伞";
                return (i * 15) + " 分钟后开始下雨，记得带伞";
            }
        }
        return "未来两小时无降水";
    }
}