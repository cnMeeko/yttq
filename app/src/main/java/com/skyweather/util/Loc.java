package com.skyweather.util;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationManager;

import com.skyweather.data.City;
import com.skyweather.data.CityRepo;

import java.util.List;

/** 手机当前位置（桌面卡片固定显示这里的天气） */
public class Loc {

    public static boolean granted(Context c) {
        return c.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED
                || c.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    /** 最近一次已知坐标；取不到返回 null */
    public static Location last(Context ctx) {
        if (!granted(ctx)) return null;
        try {
            LocationManager lm = (LocationManager) ctx.getSystemService(Context.LOCATION_SERVICE);
            if (lm == null) return null;
            Location best = null;
            String[] ps = {LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER,
                    LocationManager.PASSIVE_PROVIDER};
            for (String p : ps) {
                Location l;
                try {
                    l = lm.getLastKnownLocation(p);
                } catch (Exception e) {
                    continue;
                }
                if (l == null) continue;
                if (best == null || l.getTime() > best.getTime()) best = l;
            }
            if (best != null) return best;
            List<String> providers = lm.getProviders(true);
            for (String p : providers) {
                Location l = lm.getLastKnownLocation(p);
                if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
            }
            return best;
        } catch (Exception e) {
            return null;
        }
    }

    /** 当前位置对应的城市（名字取最近的城市，坐标用真实定位） */
    public static City here(Context ctx) {
        Location l = last(ctx);
        if (l == null) return null;
        City near = CityRepo.nearest(ctx.getAssets(), l.getLatitude(), l.getLongitude());
        City c = new City(near == null ? "当前位置" : near.name,
                near == null ? "" : near.prov, l.getLatitude(), l.getLongitude());
        c.current = true;
        return c;
    }
}