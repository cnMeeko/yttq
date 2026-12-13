package com.skyweather.model;

import java.util.ArrayList;
import java.util.List;

/** 统一天气数据模型，所有数据源最终都转换到这里 */
public class WeatherData {

    public String cityName = "";
    public double lat, lon;
    public long updatedAt;

    public double temp;
    public double feelsLike;
    public int humidity;
    public double windSpeed;      // km/h
    public double windDeg;
    public String windDir = "";
    public String windLevel = "";
    public double pressure;
    public double precip;         // mm/h
    public int code;              // WMO 天气码
    public String text = "";
    public int aqi = -1;
    public String aqiLevel = "";
    public int isDay = 1;
    public String sunrise = "";
    public String sunset = "";
    public String source = "";
    public String tip = "";

    public List<Hour> hours = new ArrayList<>();
    public List<Day> days = new ArrayList<>();
    public List<Minute> minutes = new ArrayList<>();

    public static class Hour {
        public long time;
        public String label = "";
        public double temp;
        public int code;
        public int pop;
        public double precip;
        public boolean isDay = true;
        public boolean isNow = false;
    }

    public static class Day {
        public String date = "";   // 12/13
        public String label = "";  // 今天 / 明天 / 后天 / 周一
        public int codeDay, codeNight;
        public String textDay = "";
        public String textNight = "";
        public double tmax, tmin;
        public int pop;
        public String sunrise = "";
        public String sunset = "";
    }

    public static class Minute {
        public long time;
        public double precip;
        public int pop;
    }
}