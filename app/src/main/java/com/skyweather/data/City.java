package com.skyweather.data;

import org.json.JSONObject;

/** 城市 */
public class City {
    public String name;
    public String prov;
    public double lat, lon;
    public boolean current;   // 是否为"当前位置"

    public City() {
    }

    public City(String name, String prov, double lat, double lon) {
        this.name = name;
        this.prov = prov;
        this.lat = lat;
        this.lon = lon;
    }

    public String full() {
        return prov != null && !prov.isEmpty() ? prov + " · " + name : name;
    }

    public JSONObject toJson() {
        try {
            JSONObject o = new JSONObject();
            o.put("name", name);
            o.put("prov", prov == null ? "" : prov);
            o.put("lat", lat);
            o.put("lon", lon);
            o.put("current", current);
            return o;
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    public static City fromJson(JSONObject o) {
        if (o == null) return null;
        City c = new City();
        c.name = o.optString("name", "");
        c.prov = o.optString("prov", "");
        c.lat = o.optDouble("lat", 0);
        c.lon = o.optDouble("lon", 0);
        c.current = o.optBoolean("current", false);
        return c;
    }
}