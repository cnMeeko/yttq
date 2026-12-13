package com.skyweather.data;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.LruCache;

import java.io.File;
import java.io.FileOutputStream;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 地图瓦片缓存：内存 LRU + 磁盘缓存，后台线程下载 */
public class TileCache {

    public interface OnTile {
        void onTile(Bitmap b);
    }

    private final LruCache<String, Bitmap> mem;
    private final File dir;
    private final ExecutorService pool = Executors.newFixedThreadPool(4);
    private final ConcurrentHashMap<String, Boolean> loading = new ConcurrentHashMap<>();

    public TileCache(File dir) {
        this.dir = dir;
        if (!dir.exists()) dir.mkdirs();
        int maxKb = (int) Math.min(32 * 1024, Runtime.getRuntime().maxMemory() / 1024 / 8);
        mem = new LruCache<String, Bitmap>(maxKb) {
            @Override
            protected int sizeOf(String key, Bitmap value) {
                return Math.max(1, value.getByteCount() / 1024);
            }
        };
    }

    public Bitmap get(String key) {
        Bitmap b = mem.get(key);
        if (b != null && !b.isRecycled()) return b;
        File f = fileOf(key);
        if (f.exists() && f.length() > 200) {
            Bitmap d = BitmapFactory.decodeFile(f.getAbsolutePath(), decodeOpts(key));
            if (d != null) {
                d = tune(key, d);
                mem.put(key, d);
                return d;
            }
        }
        return null;
    }

    public void load(final String key, final String url, final OnTile cb) {
        Bitmap b = get(key);
        if (b != null) {
            cb.onTile(b);
            return;
        }
        if (loading.putIfAbsent(key, Boolean.TRUE) != null) return;
        pool.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    byte[] data = Http.getBytes(url, 15000);
                    Bitmap bmp = BitmapFactory.decodeByteArray(data, 0, data.length, decodeOpts(key));
                    if (bmp != null) {
                        bmp = tune(key, bmp);
                        mem.put(key, bmp);
                        FileOutputStream fo = new FileOutputStream(fileOf(key));
                        try {
                            fo.write(data);
                        } finally {
                            fo.close();
                        }
                        cb.onTile(bmp);
                    }
                } catch (Exception ignored) {
                } finally {
                    loading.remove(key);
                }
            }
        });
    }

    private File fileOf(String key) {
        return new File(dir, key.replaceAll("[^A-Za-z0-9_.-]", "_") + ".png");
    }

    /** 雷达瓦片按"不预乘"解码：颜色重映射要拿直通 RGB，否则半透明处会越算越暗 */
    private static BitmapFactory.Options decodeOpts(String key) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inPreferredConfig = Bitmap.Config.ARGB_8888;
        if (key != null && key.startsWith("radar/")) o.inPremultiplied = false;
        return o;
    }

    /** 雷达瓦片换成"绿→黄→红"的雨量配色，弱回波不再是一片蓝 */
    private static Bitmap tune(String key, Bitmap src) {
        if (key == null || !key.startsWith("radar/")) return src;
        int w = src.getWidth();
        int h = src.getHeight();
        if (w <= 0 || h <= 0) return src;
        try {
            int[] px = new int[w * h];
            src.getPixels(px, 0, w, 0, 0, w, h);
            for (int i = 0; i < px.length; i++) {
                int c = px[i];
                int a = (c >>> 24) & 0xFF;
                if (a == 0) continue;
                int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
                // 弱回波给个透明度下限，深色底图上才看得见
                int na = a + (255 - a) * 45 / 100;
                if (b > g) {
                    // 蓝/青色系＝小到中雨，换成同亮度的绿
                    int ng = Math.min(255, (int) (g * 0.82f + 26));
                    int nr = Math.min(255, (int) (g * 0.60f));
                    int nb = Math.min(255, (int) (b * 0.18f));
                    px[i] = (na << 24) | (nr << 16) | (ng << 8) | nb;
                } else {
                    px[i] = (na << 24) | (r << 16) | (g << 8) | b;
                }
            }
            return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888);
        } catch (Throwable t) {
            return src;
        }
    }
}