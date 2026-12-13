package com.skyweather.data;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import com.skyweather.util.Geo;

import java.util.List;

/**
 * 用相邻两帧雷达回波做块匹配，估算雨带移动方向和速度。
 * 回波瓦片本身是 Web 墨卡托，像素位移可以直接换算成公里。
 */
public class RadarMotion {

    public static class Result {
        public double dir;       // 方位角，正北为 0，顺时针
        public double speed;     // km/h
        public double coverage;  // 附近回波占比 0~1
        public float shiftX;     // 相邻两帧之间，回波在 7 级瓦片像素上的位移（向右为正）
        public float shiftY;     // 向下为正
        public long stepMs;      // 这两帧相隔多少毫秒
    }

    private static final int GRID = 128;
    private static final int SEARCH = 16;

    public static Result estimate(RadarClient.Frame older, RadarClient.Frame newer,
                                  double lat, double lon) {
        try {
            if (older == null || newer == null) return null;
            int z = 7;
            int x = tileX(lon, z);
            int y = tileY(lat, z);
            Bitmap ba = fetch(RadarClient.tileUrl(older, z, x, y));
            Bitmap bb = fetch(RadarClient.tileUrl(newer, z, x, y));
            if (ba == null || bb == null) return null;

            float[] ga = grid(ba);
            float[] gb = grid(bb);
            return fit(ga, gb, older.time, newer.time, lat, z);
        } catch (Exception e) {
            return null;
        }
    }

    /** 同一张观测点、两帧网格之间的块匹配，estimate/forecast 共用 */
    private static Result fit(float[] ga, float[] gb, long ta, long tb, double lat, int z) {
        double covA = coverage(ga);
            double covB = coverage(gb);
            Result r = new Result();
            r.coverage = covB;
            if (covA < 0.008 || covB < 0.008) return r;   // 附近没回波，谈不上移动

            double best = -1;
            int bsx = 0, bsy = 0;
            for (int sy = -SEARCH; sy <= SEARCH; sy++) {
                for (int sx = -SEARCH; sx <= SEARCH; sx++) {
                    double s = score(ga, gb, sx, sy);
                    if (s > best) {
                        best = s;
                        bsx = sx;
                        bsy = sy;
                    }
                }
            }
            if (best < 0.55) return r;  // 相关性太差，不可信
            // 大片糊成一团的回波会让正反两个方向都相关，这种不能拿来外推
            double opp = score(ga, gb, -bsx, -bsy);
            if (best - opp < 0.02) return r;

            double kmPerGrid = 2.0 * Geo.kmPerPixel(z, lat);   // 256->128 降采样，1 格 = 2 像素
            double dx = bsx * kmPerGrid;
            double dy = bsy * kmPerGrid;
            double dist = Math.hypot(dx, dy);
            double seconds = Math.max(60, (tb - ta) / 1000.0);
            double speed = dist / (seconds / 3600.0);
            if (speed > 100 || dist < 0.5) return r;   // 明显不合理就当没测到

            r.speed = speed;
            // score 里 a[y][x] 对应 b[y+sy][x+sx]，也就是这块回波从 a 往 (+sx, +sy) 挪了
            r.shiftX = bsx * 2f;
            r.shiftY = bsy * 2f;
            r.stepMs = Math.max(60000L, tb - ta);
            double deg = Math.toDegrees(Math.atan2(dx, -dy));
            r.dir = (deg + 360) % 360;
            return r;
    }

    /** 未来若干步的累计位移：方向可以随时间变，不是一条直线 */
    public static class Trend {
        public float[] cumX;   // 第 i 步相对最后一帧历史，在 7 级瓦片像素上往右挪多少
        public float[] cumY;
        public long stepMs;
        public double speed;   // 最新一段的速度 km/h
        public double dir;     // 最新一段的方位角（正北 0，顺时针）
        public double turnDeg; // 最近这段观测里转向了多少度（正为顺时针）
        public int pairs;      // 参与拟合的帧对数
    }

    /**
     * 用连续几帧的位移序列拟合雨带运动趋势再外推。
     * 只拿最后一对帧的位移当常量，雨带一转向（云系演变）就会一路画偏。
     */
    public static Trend forecast(List<RadarClient.Frame> frames, double lat, double lon,
                                 int steps, long stepMs) {
        try {
            if (frames == null || frames.size() < 3 || steps <= 0) return null;
            int z = 7;
            int x = tileX(lon, z);
            int y = tileY(lat, z);
            int pairs = Math.min(5, frames.size() - 1);

            java.util.HashMap<Long, float[]> grids = new java.util.HashMap<>();
            List<float[]> v = new java.util.ArrayList<>();   // 每一步的位移，从旧到新
            for (int k = pairs; k >= 1; k--) {
                RadarClient.Frame older = frames.get(frames.size() - 1 - k);
                RadarClient.Frame newer = frames.get(frames.size() - k);
                float[] ga = gridOf(grids, older, z, x, y);
                float[] gb = gridOf(grids, newer, z, x, y);
                if (ga == null || gb == null) continue;
                Result r = fit(ga, gb, older.time, newer.time, lat, z);
                if (r == null || r.speed <= 0) continue;
                float per = stepMs / (float) r.stepMs;
                v.add(new float[]{r.shiftX * per, r.shiftY * per});
            }
            if (v.isEmpty()) return null;

            float vx = v.get(v.size() - 1)[0];
            float vy = v.get(v.size() - 1)[1];

            // 加速度取最近两段速度差的一半（压噪声），再限制不超过速度本身的 45%
            float ax = 0, ay = 0;
            if (v.size() >= 2) {
                int m = Math.min(2, v.size() - 1);
                for (int i = v.size() - m; i < v.size(); i++) {
                    ax += (v.get(i)[0] - v.get(i - 1)[0]) / m;
                    ay += (v.get(i)[1] - v.get(i - 1)[1]) / m;
                }
                ax *= 0.5f;
                ay *= 0.5f;
                float vm = (float) Math.hypot(vx, vy);
                float am = (float) Math.hypot(ax, ay);
                float cap = vm * 0.45f;
                if (am > cap && am > 0) {
                    ax *= cap / am;
                    ay *= cap / am;
                }
            }

            Trend t = new Trend();
            t.stepMs = stepMs;
            t.pairs = v.size();
            t.cumX = new float[steps];
            t.cumY = new float[steps];
            float px = 0, py = 0, cax = ax, cay = ay;
            for (int i = 0; i < steps; i++) {
                px += vx + cax;
                py += vy + cay;
                t.cumX[i] = px;
                t.cumY[i] = py;
                cax *= 0.75f;   // 转向逐步衰减，避免越推越歪
                cay *= 0.75f;
            }

            double kmPerPx = Geo.kmPerPixel(z, lat);
            t.speed = Math.hypot(vx, vy) * kmPerPx / (stepMs / 3600000.0);
            t.dir = (Math.toDegrees(Math.atan2(vx, -vy)) + 360) % 360;

            double h0 = Math.toDegrees(Math.atan2(v.get(0)[0], -v.get(0)[1]));
            double h1 = Math.toDegrees(Math.atan2(vx, -vy));
            double d = h1 - h0;
            while (d > 180) d -= 360;
            while (d < -180) d += 360;
            t.turnDeg = d;
            return t;
        } catch (Exception e) {
            return null;
        }
    }

    /** 同一帧的网格只算一次，相邻帧对共用 */
    private static float[] gridOf(java.util.HashMap<Long, float[]> cache,
                                  RadarClient.Frame f, int z, int x, int y) {
        float[] g = cache.get(f.time);
        if (g != null) return g;
        Bitmap b = fetch(RadarClient.tileUrl(f, z, x, y));
        if (b == null) return null;
        g = grid(b);
        cache.put(f.time, g);
        return g;
    }

    private static Bitmap fetch(String url) {
        try {
            byte[] data = Http.getBytes(url, 15000);
            return BitmapFactory.decodeByteArray(data, 0, data.length);
        } catch (Exception e) {
            return null;
        }
    }

    /** 把 256 的瓦片降采样成 128x128 的"回波强度"网格（用 alpha 通道） */
    private static float[] grid(Bitmap b) {
        float[] g = new float[GRID * GRID];
        int w = b.getWidth();
        int h = b.getHeight();
        int stepX = Math.max(1, w / GRID);
        int stepY = Math.max(1, h / GRID);
        for (int y = 0; y < GRID; y++) {
            for (int x = 0; x < GRID; x++) {
                int px = Math.min(w - 1, x * stepX);
                int py = Math.min(h - 1, y * stepY);
                int c = b.getPixel(px, py);
                int alpha = (c >>> 24) & 0xFF;
                g[y * GRID + x] = alpha < 24 ? 0f : alpha / 255f;
            }
        }
        return g;
    }

    private static double coverage(float[] g) {
        int n = 0;
        for (float v : g) if (v > 0.1f) n++;
        return n / (double) g.length;
    }

    /** 归一化相关：让 b 平移 (sx, sy) 后和 a 比较 */
    private static double score(float[] a, float[] b, int sx, int sy) {
        double sum = 0, na = 0, nb = 0;
        for (int y = 0; y < GRID; y++) {
            int by = y + sy;
            if (by < 0 || by >= GRID) continue;
            for (int x = 0; x < GRID; x++) {
                int bx = x + sx;
                if (bx < 0 || bx >= GRID) continue;
                float va = a[y * GRID + x];
                float vb = b[by * GRID + bx];
                sum += va * vb;
                na += va * va;
                nb += vb * vb;
            }
        }
        if (na <= 0 || nb <= 0) return 0;
        return sum / Math.sqrt(na * nb);
    }

    static int tileX(double lon, int z) {
        return (int) Math.floor((lon + 180.0) / 360.0 * (1 << z));
    }

    static int tileY(double lat, int z) {
        int n = 1 << z;
        double r = Math.toRadians(Geo.clampLat(lat));
        int y = (int) Math.floor((1 - Math.log(Math.tan(r) + 1 / Math.cos(r)) / Math.PI) / 2 * n);
        return Math.max(0, Math.min(n - 1, y));
    }
}