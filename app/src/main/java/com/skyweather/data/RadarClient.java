package com.skyweather.data;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** RainViewer 雷达回波：全球雷达拼图瓦片（Web 墨卡托，可直接叠在地图上） */
public class RadarClient {

    public static class Frame {
        public long time;      // 毫秒
        public String path;    // /v2/radar/xxxx
    }

    /** 地图底图：高德栅格瓦片（国内速度快） */
    public static final String AMAP_ROAD =
            "https://webrd0%d.is.autonavi.com/appmaptile?lang=zh_cn&size=1&scale=1&style=8&x=%d&y=%d&z=%d";
    public static final String AMAP_SAT =
            "https://webst0%d.is.autonavi.com/appmaptile?style=6&x=%d&y=%d&z=%d";
    /** 备用：OpenStreetMap */
    public static final String OSM =
            "https://tile.openstreetmap.org/%d/%d/%d.png";

    private static List<Frame> cache;
    private static long cacheAt;
    private static String host = "https://tilecache.rainviewer.com";

    public static synchronized List<Frame> frames() throws Exception {
        if (cache != null && System.currentTimeMillis() - cacheAt < 5 * 60 * 1000L) return cache;
        String json = Http.get("https://api.rainviewer.com/public/weather-maps.json");
        JSONObject o = new JSONObject(json);
        host = o.optString("host", host);
        JSONObject radar = o.optJSONObject("radar");
        if (radar == null) throw new Exception("no radar data");
        JSONArray past = radar.optJSONArray("past");
        List<Frame> list = new ArrayList<>();
        if (past != null) {
            for (int i = 0; i < past.length(); i++) {
                JSONObject f = past.optJSONObject(i);
                if (f == null) continue;
                Frame fr = new Frame();
                fr.time = f.optLong("time") * 1000L;
                fr.path = f.optString("path");
                if (fr.path != null && !fr.path.isEmpty()) list.add(fr);
            }
        }
        if (list.isEmpty()) throw new Exception("empty radar frames");
        cache = list;
        cacheAt = System.currentTimeMillis();
        return list;
    }

    /** 雷达瓦片地址（256px，配色 2，平滑 1，含雪 1） */
    public static String tileUrl(Frame f, int z, int x, int y) {
        return host + f.path + "/256/" + z + "/" + x + "/" + y + "/2/1_1.png";
    }

    public static String amapRoad(int z, int x, int y) {
        return String.format(AMAP_ROAD, (x + y) % 4 + 1, x, y, z);
    }

    public static String amapSat(int z, int x, int y) {
        return String.format(AMAP_SAT, (x + y) % 4 + 1, x, y, z);
    }

    public static String osm(int z, int x, int y) {
        return String.format(OSM, z, x, y);
    }
}