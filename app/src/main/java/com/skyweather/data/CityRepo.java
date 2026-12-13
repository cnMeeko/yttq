package com.skyweather.data;

import android.content.res.AssetManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/** 内置城市表（assets/cities.json） */
public class CityRepo {

    private static List<City> all;

    public static synchronized List<City> all(AssetManager am) {
        if (all != null) return all;
        List<City> list = new ArrayList<>();
        try {
            InputStream in = am.open("cities.json");
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            in.close();
            JSONArray arr = new JSONArray(new String(bo.toByteArray(), "UTF-8"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                list.add(new City(o.optString("name"), o.optString("prov"),
                        o.optDouble("lat"), o.optDouble("lon")));
            }
        } catch (Exception ignored) {
        }
        if (list.isEmpty()) {
            list.add(new City("漳州", "福建", 24.5130, 117.6471));
        }
        all = list;
        return all;
    }

    public static List<City> search(AssetManager am, String q) {
        List<City> res = new ArrayList<>();
        if (q == null || q.trim().isEmpty()) return all(am);
        String k = q.trim().toLowerCase();
        for (City c : all(am)) {
            if (c.name.contains(k) || (c.prov != null && c.prov.contains(k))) res.add(c);
        }
        return res;
    }

    /** 用最近的已知城市给定位结果起名 */
    public static City nearest(AssetManager am, double lat, double lon) {
        City best = null;
        double bd = Double.MAX_VALUE;
        for (City c : all(am)) {
            double d = Math.pow(c.lat - lat, 2) + Math.pow(c.lon - lon, 2);
            if (d < bd) {
                bd = d;
                best = c;
            }
        }
        return best;
    }
}