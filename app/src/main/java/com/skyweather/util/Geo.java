package com.skyweather.util;

/** Web 墨卡托（和主流瓦片地图一致）的经纬度 <-> 世界像素换算 */
public class Geo {

    public static final int TILE = 256;
    public static final double EARTH_KM = 40075.017;

    public static double lonToX(double lon, int z) {
        return (lon + 180.0) / 360.0 * TILE * (1 << z);
    }

    public static double latToY(double lat, int z) {
        double s = Math.sin(Math.toRadians(clampLat(lat)));
        s = Math.max(-0.999999, Math.min(0.999999, s));
        double y = 0.5 - Math.log((1 + s) / (1 - s)) / (4 * Math.PI);
        return y * TILE * (1 << z);
    }

    public static double xToLon(double x, int z) {
        return x / (TILE * (double) (1 << z)) * 360.0 - 180.0;
    }

    public static double yToLat(double y, int z) {
        double n = Math.PI - 2.0 * Math.PI * y / (TILE * (double) (1 << z));
        return Math.toDegrees(Math.atan(Math.sinh(n)));
    }

    public static double clampLat(double lat) {
        return Math.max(-85.05, Math.min(85.05, lat));
    }

    /** 当前纬度下，1 个瓦片像素约合多少公里 */
    public static double kmPerPixel(int z, double lat) {
        return EARTH_KM / (TILE * Math.pow(2, z)) * Math.cos(Math.toRadians(clampLat(lat)));
    }

    /** 两点距离（公里） */
    public static double distanceKm(double lat1, double lon1, double lat2, double lon2) {
        double R = 6371.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2 * R * Math.asin(Math.min(1, Math.sqrt(a)));
    }

    /** 方位角 -> 中文（16 方位） */
    public static String bearingText(double deg) {
        String[] dirs = {"北", "东北偏北", "东北", "东北偏东", "东", "东南偏东", "东南", "东南偏南",
                "南", "西南偏南", "西南", "西南偏西", "西", "西北偏西", "西北", "西北偏北"};
        int i = (int) Math.round(((deg % 360) + 360) % 360 / 22.5) % 16;
        return dirs[i];
    }
}