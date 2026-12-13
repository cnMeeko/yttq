package com.skyweather.util;

import android.icu.util.ChineseCalendar;

/** 农历（ICU ChineseCalendar，API 24+ 可用） */
public final class Lunar {

    private static final String[] MONTHS = {
            "正月", "二月", "三月", "四月", "五月", "六月",
            "七月", "八月", "九月", "十月", "冬月", "腊月"};

    private static final String[] NUM = {"一", "二", "三", "四", "五", "六", "七", "八", "九", "十"};

    /** 返回诸如「冬月初四」；失败返回空串 */
    public static String monthDay(long millis) {
        try {
            int[] md = monthDayInt(millis);
            if (md == null) return "";
            StringBuilder sb = new StringBuilder();
            if (md[2] == 1) sb.append("闰");
            int m = md[0];
            if (m < 1) m = 1;
            if (m > 12) m = 12;
            sb.append(MONTHS[m - 1]);
            sb.append(dayName(md[1]));
            return sb.toString();
        } catch (Throwable t) {
            return "";
        }
    }

    /** {农历月 1-12, 农历日 1-30, 是否闰月} */
    public static int[] monthDayInt(long millis) {
        ChineseCalendar cc = new ChineseCalendar();
        cc.setTimeInMillis(millis);
        int m = cc.get(ChineseCalendar.MONTH); // 0 起
        int d = cc.get(ChineseCalendar.DAY_OF_MONTH);
        int leap = cc.get(ChineseCalendar.IS_LEAP_MONTH);
        return new int[]{m + 1, d, leap};
    }

    public static String dayName(int d) {
        if (d <= 0) return "";
        if (d == 10) return "初十";
        if (d == 20) return "二十";
        if (d == 30) return "三十";
        int tens = d / 10;
        int unit = d % 10;
        if (tens == 0) return "初" + NUM[unit - 1];
        if (tens == 1) return unit == 0 ? "十" : "十" + NUM[unit - 1];
        if (tens == 2) return "廿" + NUM[unit - 1];
        return "三十";
    }
}