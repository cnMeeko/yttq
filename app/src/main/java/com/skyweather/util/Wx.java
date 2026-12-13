package com.skyweather.util;

import com.skyweather.R;

/** 天气码（WMO / 彩云 skycon）到文字、图标、配色的映射 */
public class Wx {

    /** WMO weather code -> 中文 */
    public static String text(int c) {
        switch (c) {
            case 0: return "晴";
            case 1: return "少云";
            case 2: return "多云";
            case 3: return "阴";
            case 45: case 48: return "雾";
            case 51: return "小毛雨";
            case 53: return "毛毛雨";
            case 55: return "浓毛雨";
            case 56: case 57: return "冻雨";
            case 61: return "小雨";
            case 63: return "中雨";
            case 65: return "大雨";
            case 66: case 67: return "冻雨";
            case 71: return "小雪";
            case 73: return "中雪";
            case 75: return "大雪";
            case 77: return "雪粒";
            case 80: return "阵雨";
            case 81: return "强阵雨";
            case 82: return "暴雨";
            case 85: return "阵雪";
            case 86: return "强阵雪";
            case 95: return "雷阵雨";
            case 96: case 99: return "雷阵雨伴冰雹";
            default: return "多云";
        }
    }

    public static boolean isRain(int c) {
        return (c >= 51 && c <= 67) || (c >= 80 && c <= 82) || (c >= 95 && c <= 99);
    }

    public static boolean isSnow(int c) {
        return (c >= 71 && c <= 77) || c == 85 || c == 86;
    }

    /** 返回天气图标资源：雨是"点数 + 粗细 + 有无太阳"三档区分，别只靠颜色 */
    public static int icon(int code, boolean day) {
        if (code == 0) return day ? R.drawable.ic_sun : R.drawable.ic_moon;
        if (code == 1) return day ? R.drawable.ic_sun_cloud : R.drawable.ic_moon_cloud;
        if (code == 2) return day ? R.drawable.ic_sun_cloud : R.drawable.ic_moon_cloud;
        if (code == 3) return R.drawable.ic_cloud;
        if (code == 45 || code == 48) return R.drawable.ic_fog;
        if (isSnow(code)) return R.drawable.ic_snow;
        if (code >= 95) return R.drawable.ic_thunder;          // 雷阵雨：闪电
        if (code == 82) return R.drawable.ic_storm;            // 暴雨：5 条粗雨丝 + 水花
        if (code == 81) return R.drawable.ic_shower_heavy;     // 强阵雨：太阳 + 4 条粗斜雨丝
        if (code == 80) return R.drawable.ic_shower;           // 阵雨：太阳 + 2 条斜雨丝
        if (code == 65) return R.drawable.ic_rain_heavy;       // 大雨：深云 + 4 条粗长雨丝
        if (code == 63) return R.drawable.ic_rain_mid;         // 中雨：3 条中等雨丝
        if (code >= 51 && code <= 55) return R.drawable.ic_drizzle;  // 毛毛雨：只有小圆点
        if (isRain(code)) return R.drawable.ic_rain;           // 小雨：2 条短细雨丝
        return R.drawable.ic_cloud;
    }

    /** 主界面渐变背景色（顶层颜色 -> 底层颜色） */
    public static int[] bg(int code, boolean day, boolean night) {
        if (night) {
            if (isRain(code)) return new int[]{0xFF13293D, 0xFF0B1622};
            if (isSnow(code)) return new int[]{0xFF243B4A, 0xFF101E28};
            if (code == 0) return new int[]{0xFF0B1E3C, 0xFF16233F};
            return new int[]{0xFF16232E, 0xFF0A1218};
        }
        if (isRain(code) || code >= 95) return new int[]{0xFF1B3A5C, 0xFF2C5A83};
        if (isSnow(code)) return new int[]{0xFF3D5A6E, 0xFF6E8CA0};
        if (code == 3) return new int[]{0xFF33454F, 0xFF4E656F};
        if (code == 2) return new int[]{0xFF1D6FB8, 0xFF4C9FD6};
        if (code == 45 || code == 48) return new int[]{0xFF3C4A52, 0xFF5E6E77};
        if (day) return new int[]{0xFF1565C0, 0xFF41A0E8};
        return new int[]{0xFF1A3A63, 0xFF2C5B8F};
    }

    /** 风向角度 -> 中文 */
    public static String windDir(double deg) {
        String[] d = {"北", "东北", "东", "东南", "南", "西南", "西", "西北"};
        int i = (int) Math.round(((deg % 360) + 360) % 360 / 45.0) % 8;
        return d[i];
    }

    /** km/h -> 蒲福风级文字 */
    public static String windLevel(double kmh) {
        double v = kmh / 3.6;
        int lv;
        if (v < 0.3) lv = 0;
        else if (v < 1.6) lv = 1;
        else if (v < 3.4) lv = 2;
        else if (v < 5.5) lv = 3;
        else if (v < 8.0) lv = 4;
        else if (v < 10.8) lv = 5;
        else if (v < 13.9) lv = 6;
        else if (v < 17.2) lv = 7;
        else if (v < 20.8) lv = 8;
        else lv = 9;
        return lv + "级";
    }

    public static String aqiLevel(int aqi) {
        if (aqi < 0) return "";
        if (aqi <= 50) return "优";
        if (aqi <= 100) return "良";
        if (aqi <= 150) return "轻度污染";
        if (aqi <= 200) return "中度污染";
        if (aqi <= 300) return "重度污染";
        return "严重污染";
    }

    public static int aqiColor(int aqi) {
        if (aqi < 0) return 0xFF9E9E9E;
        if (aqi <= 50) return 0xFF4CAF50;
        if (aqi <= 100) return 0xFFFFC107;
        if (aqi <= 150) return 0xFFFF9800;
        if (aqi <= 200) return 0xFFF44336;
        if (aqi <= 300) return 0xFF9C27B0;
        return 0xFF7B1FA2;
    }

    /** 彩云 skycon -> WMO 码 */
    public static int fromSkycon(String s) {
        if (s == null) return 2;
        switch (s) {
            case "CLEAR_DAY": case "CLEAR_NIGHT": return 0;
            case "PARTLY_CLOUDY_DAY": case "PARTLY_CLOUDY_NIGHT": return 2;
            case "CLOUDY": return 3;
            case "LIGHT_HAZE": case "MODERATE_HAZE": case "HEAVY_HAZE": return 45;
            case "LIGHT_RAIN": return 61;
            case "MODERATE_RAIN": return 63;
            case "HEAVY_RAIN": return 65;
            case "STORM_RAIN": return 82;
            case "FOG": return 48;
            case "LIGHT_SNOW": return 71;
            case "MODERATE_SNOW": return 73;
            case "HEAVY_SNOW": return 75;
            case "STORM_SNOW": return 86;
            case "DUST": case "SAND": return 45;
            case "WIND": return 2;
            default: return 2;
        }
    }
}