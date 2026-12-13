package com.skyweather.data;

import com.skyweather.model.WeatherData;
import com.skyweather.util.T;
import com.skyweather.util.Wx;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Open-Meteo 数据源：免 key、全球覆盖、逐小时 / 逐日 / 15 分钟降水。
 * 作为默认数据源，保证任何设备装上即可出数据。
 */
public class OpenMeteoClient {

    public static WeatherData fetch(City city) throws Exception {
        String u = "https://api.open-meteo.com/v1/forecast?latitude=" + city.lat
                + "&longitude=" + city.lon
                + "&current=temperature_2m,relative_humidity_2m,apparent_temperature,is_day,"
                + "precipitation,weather_code,pressure_msl,wind_speed_10m,wind_direction_10m,cloud_cover"
                + "&hourly=temperature_2m,precipitation_probability,precipitation,weather_code,is_day,"
                + "relative_humidity_2m,wind_speed_10m"
                + "&daily=weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset,"
                + "precipitation_probability_max,precipitation_sum"
                + "&minutely_15=precipitation,precipitation_probability"
                + "&timezone=Asia%2FShanghai&forecast_days=7&wind_speed_unit=kmh";
        String body = Http.get(u);
        JSONObject root = new JSONObject(body);

        WeatherData d = new WeatherData();
        d.cityName = city.name;
        d.lat = city.lat;
        d.lon = city.lon;
        d.updatedAt = System.currentTimeMillis();
        d.source = "Open-Meteo";

        JSONObject cur = root.optJSONObject("current");
        if (cur != null) {
            d.temp = cur.optDouble("temperature_2m", 0);
            d.feelsLike = cur.optDouble("apparent_temperature", d.temp);
            d.humidity = cur.optInt("relative_humidity_2m", 0);
            d.precip = cur.optDouble("precipitation", 0);
            d.code = cur.optInt("weather_code", 0);
            d.pressure = cur.optDouble("pressure_msl", 0);
            d.windSpeed = cur.optDouble("wind_speed_10m", 0);
            d.windDeg = cur.optDouble("wind_direction_10m", 0);
            d.windDir = Wx.windDir(d.windDeg);
            d.windLevel = Wx.windLevel(d.windSpeed);
            d.isDay = cur.optInt("is_day", 1);
            d.text = Wx.text(d.code);
        }

        // ---------- 逐小时 ----------
        JSONObject hourly = root.optJSONObject("hourly");
        if (hourly != null) {
            JSONArray times = hourly.optJSONArray("time");
            JSONArray temps = hourly.optJSONArray("temperature_2m");
            JSONArray pops = hourly.optJSONArray("precipitation_probability");
            JSONArray precs = hourly.optJSONArray("precipitation");
            JSONArray codes = hourly.optJSONArray("weather_code");
            JSONArray days = hourly.optJSONArray("is_day");
            if (times != null) {
                long nowHour = System.currentTimeMillis() - (System.currentTimeMillis() % T.HOUR);
                int start = 0;
                for (int i = 0; i < times.length(); i++) {
                    long t = parseTime(times.optString(i));
                    if (t >= nowHour - T.HOUR) {
                        start = i;
                        break;
                    }
                }
                for (int i = start; i < times.length() && d.hours.size() < 48; i++) {
                    WeatherData.Hour h = new WeatherData.Hour();
                    h.time = parseTime(times.optString(i));
                    h.temp = v(temps, i, d.temp);
                    h.pop = (int) v(pops, i, 0);
                    h.precip = v(precs, i, 0);
                    h.code = (int) v(codes, i, d.code);
                    h.isDay = (int) v(days, i, 1) == 1;
                    if (d.hours.isEmpty()) {
                        h.label = "现在";
                        h.isNow = true;
                    } else {
                        h.label = T.hourLabel(h.time);
                    }
                    d.hours.add(h);
                }
            }
        }

        // ---------- 逐日 ----------
        JSONObject daily = root.optJSONObject("daily");
        if (daily != null) {
            JSONArray dates = daily.optJSONArray("time");
            JSONArray mx = daily.optJSONArray("temperature_2m_max");
            JSONArray mn = daily.optJSONArray("temperature_2m_min");
            JSONArray codes = daily.optJSONArray("weather_code");
            JSONArray pops = daily.optJSONArray("precipitation_probability_max");
            JSONArray sr = daily.optJSONArray("sunrise");
            JSONArray ss = daily.optJSONArray("sunset");
            if (dates != null) {
                for (int i = 0; i < dates.length() && d.days.size() < 7; i++) {
                    WeatherData.Day dd = new WeatherData.Day();
                    long t = T.parseIso(dates.optString(i));
                    dd.date = T.md2(t);
                    dd.label = T.dayLabel(t);
                    dd.tmax = v(mx, i, 0);
                    dd.tmin = v(mn, i, 0);
                    dd.codeDay = (int) v(codes, i, 0);
                    dd.textDay = Wx.text(dd.codeDay);
                    dd.textNight = dd.textDay;
                    dd.pop = (int) v(pops, i, 0);
                    dd.sunrise = sr == null ? "" : sr.optString(i, "");
                    dd.sunset = ss == null ? "" : ss.optString(i, "");
                    if (i == 0) {
                        d.sunrise = fmtTime(dd.sunrise);
                        d.sunset = fmtTime(dd.sunset);
                    }
                    d.days.add(dd);
                }
            }
        }

        // ---------- 未来两小时（15 分钟粒度） ----------
        JSONObject m15 = root.optJSONObject("minutely_15");
        if (m15 != null) {
            JSONArray times = m15.optJSONArray("time");
            JSONArray precs = m15.optJSONArray("precipitation");
            JSONArray pops = m15.optJSONArray("precipitation_probability");
            if (times != null) {
                long now = System.currentTimeMillis();
                for (int i = 0; i < times.length(); i++) {
                    long t = parseTime(times.optString(i));
                    if (t + 15 * T.MIN < now) continue;
                    WeatherData.Minute m = new WeatherData.Minute();
                    m.time = t;
                    m.precip = v(precs, i, 0);
                    m.pop = (int) v(pops, i, 0);
                    d.minutes.add(m);
                    if (d.minutes.size() >= 8) break;
                }
            }
        }

        d.tip = buildTip(d);
        return d;
    }

    private static String buildTip(WeatherData d) {
        if (d.minutes.isEmpty()) return "";
        double maxP = 0;
        boolean raining = false;
        for (WeatherData.Minute m : d.minutes) {
            maxP = Math.max(maxP, m.precip);
            if (m.precip > 0.05) raining = true;
        }
        if (raining) {
            for (int i = 0; i < d.minutes.size(); i++) {
                if (d.minutes.get(i).precip > 0.05) {
                    if (i == 0) return "正在下雨，出门记得带伞";
                    return (i * 15) + " 分钟后开始下雨，记得带伞";
                }
            }
        }
        if (maxP > 0 && maxP <= 0.05) return "未来两小时有零星小雨哦";
        return "未来两小时不会下雨呢";
    }

    static long parseTime(String iso) {
        // "2026-12-12T20:45"
        try {
            return T.fmt("yyyy-MM-dd'T'HH:mm").parse(iso.substring(0, 16)).getTime();
        } catch (Exception e) {
            return 0;
        }
    }

    static String fmtTime(String iso) {
        long t = parseTime(iso);
        return t > 0 ? T.hm(t) : "";
    }

    static double v(JSONArray a, int i, double def) {
        if (a == null || i >= a.length()) return def;
        if (a.isNull(i)) return def;
        return a.optDouble(i, def);
    }
}