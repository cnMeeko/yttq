package com.skyweather.util;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/** 时间格式化工具（全部按本地时区） */
public class T {

    public static final long MIN = 60 * 1000L;
    public static final long HOUR = 60 * MIN;

    public static SimpleDateFormat fmt(String p) {
        return new SimpleDateFormat(p, Locale.CHINA);
    }

    public static String hm(long ms) {
        return fmt("HH:mm").format(new Date(ms));
    }

    /** 21时 / 0时 */
    public static String hourLabel(long ms) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ms);
        return c.get(Calendar.HOUR_OF_DAY) + "时";
    }

    public static String hourLabel0(long ms) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ms);
        int h = c.get(Calendar.HOUR_OF_DAY);
        return (h < 10 ? "0" : "") + h + "时";
    }

    public static String md(long ms) {
        return fmt("M月d日").format(new Date(ms));
    }

    public static String md2(long ms) {
        return fmt("M/d").format(new Date(ms));
    }

    public static String week(long ms) {
        String[] w = {"周日", "周一", "周二", "周三", "周四", "周五", "周六"};
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ms);
        return w[c.get(Calendar.DAY_OF_WEEK) - 1];
    }

    public static boolean sameDay(long a, long b) {
        Calendar ca = Calendar.getInstance();
        ca.setTimeInMillis(a);
        Calendar cb = Calendar.getInstance();
        cb.setTimeInMillis(b);
        return ca.get(Calendar.YEAR) == cb.get(Calendar.YEAR)
                && ca.get(Calendar.DAY_OF_YEAR) == cb.get(Calendar.DAY_OF_YEAR);
    }

    public static long dayStart(long ms) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ms);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    public static int dayDiff(long from, long to) {
        return (int) Math.round((dayStart(to) - dayStart(from)) / (double) (24 * HOUR));
    }

    /** 今天/明天/后天/周X */
    public static String dayLabel(long ms) {
        long now = System.currentTimeMillis();
        int d = dayDiff(now, ms);
        if (d == 0) return "今天";
        if (d == 1) return "明天";
        if (d == 2) return "后天";
        return week(ms);
    }

    /** 解析 "2026-12-12T20:45" 和 "2026-12-12" */
    public static long parseIso(String s) {
        try {
            if (s == null) return 0;
            s = s.trim();
            if (s.length() >= 16) {
                return fmt("yyyy-MM-dd'T'HH:mm").parse(s.substring(0, 16)).getTime();
            } else if (s.length() >= 10) {
                return fmt("yyyy-MM-dd").parse(s.substring(0, 10)).getTime();
            }
        } catch (Exception ignored) {
        }
        return 0;
    }

    /** 相对时间：刚刚 / 3分钟前 */
    public static String ago(long ms) {
        long d = System.currentTimeMillis() - ms;
        if (d < 60 * 1000) return "刚刚更新";
        if (d < HOUR) return (d / MIN) + "分钟前更新";
        if (d < 24 * HOUR) return (d / HOUR) + "小时前更新";
        return hm(ms) + " 更新";
    }

    public static long align15(long ms) {
        return ms - (ms % (15 * MIN));
    }
}