package com.skyweather.data;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * 彩云「雷达预报图」v1 接口：按经纬度返回带地理范围（西南/东北角）的单张雷达图，
 * 其中既有实况也有未来推算帧，用它补上 RainViewer 已经停掉的"未来两小时"。
 * 需要 token 在彩云开放平台额外开通该接口权限。
 */
public class CaiyunRadar {

    public static class Shot {
        public long time;      // 毫秒
        public String url;
        public double sLat, sLon, nLat, nLon;
    }

    public static List<Shot> load(String token, double lat, double lon) throws Exception {
        if (token == null || token.trim().isEmpty()) throw new Exception("没填彩云 token");
        String u = "https://api.caiyunapp.com/v1/radar/forecast_images?lon=" + lon
                + "&lat=" + lat + "&level=2&token=" + token.trim();
        JSONObject o = new JSONObject(Http.get(u));
        String st = o.optString("status");
        if (!"ok".equals(st)) throw new Exception(o.optString("msg", st));

        JSONArray arr = o.optJSONArray("images");
        List<Shot> list = new ArrayList<>();
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                JSONArray it = arr.optJSONArray(i);
                if (it == null || it.length() < 3) continue;
                String url = it.optString(0);
                long ts = it.optLong(1) * 1000L;
                JSONArray bb = it.optJSONArray(2);
                if (url == null || url.isEmpty() || bb == null || bb.length() < 4) continue;
                if (url.startsWith("//")) url = "https:" + url;
                else if (url.startsWith("/")) url = "https://cdn.caiyunapp.com" + url;
                Shot s = new Shot();
                s.url = url;
                s.time = ts;
                s.sLat = bb.optDouble(0);
                s.sLon = bb.optDouble(1);
                s.nLat = bb.optDouble(2);
                s.nLon = bb.optDouble(3);
                if (s.nLat <= s.sLat || s.nLon <= s.sLon) continue;
                list.add(s);
            }
        }
        Collections.sort(list, new Comparator<Shot>() {
            @Override
            public int compare(Shot a, Shot b) {
                return Long.compare(a.time, b.time);
            }
        });
        if (list.isEmpty()) throw new Exception("没返回雷达图");
        return list;
    }
}