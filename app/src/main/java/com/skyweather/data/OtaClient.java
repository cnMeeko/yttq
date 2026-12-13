package com.skyweather.data;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/**
 * OTA 更新：从 GitHub Releases 取最新版本，测速挑最快的下载通道，再下载 APK。
 * 通道都是「前缀 + 原始 GitHub 地址」的形式，国内直连 github.com 经常不通，所以多备几个加速镜像。
 */
public class OtaClient {

    public static final String REPO = "cnMeeko/yttq";

    /** 下载通道：prefix 为空表示直连 */
    public static class Channel {
        public final String name;
        public final String prefix;
        public float speed;      // KB/s，测速后填
        public boolean ok;

        Channel(String name, String prefix) {
            this.name = name;
            this.prefix = prefix;
        }
    }

    public static List<Channel> channels() {
        List<Channel> list = new ArrayList<>();
        list.add(new Channel("直连 GitHub", ""));
        list.add(new Channel("ghproxy.net", "https://ghproxy.net/"));
        list.add(new Channel("gh-proxy.com", "https://gh-proxy.com/"));
        list.add(new Channel("ghfast.top", "https://ghfast.top/"));
        list.add(new Channel("moeyy 镜像", "https://github.moeyy.xyz/"));
        list.add(new Channel("llkk 镜像", "https://gh.llkk.cc/"));
        return list;
    }

    public static class Release {
        public String tag;        // v2.2.0
        public String version;    // 2.2.0
        public String notes;      // 更新说明
        public String apkName;
        public String apkUrl;
        public long size;
        public String htmlUrl;
    }

    private static final String[] API_URLS = {
            "https://api.github.com/repos/" + REPO + "/releases/latest",
            "https://gh-proxy.com/https://api.github.com/repos/" + REPO + "/releases/latest",
            "https://ghproxy.net/https://api.github.com/repos/" + REPO + "/releases/latest"
    };

    /** 取最新 release，全部接口都失败时抛异常 */
    public static Release latest(Context ctx) throws Exception {
        Exception last = null;
        for (String api : API_URLS) {
            try {
                String json = Http.get(api);
                return parse(json);
            } catch (Exception e) {
                last = e;
            }
        }
        throw last == null ? new Exception("连不上更新服务") : last;
    }

    private static Release parse(String json) throws Exception {
        JSONObject o = new JSONObject(json);
        Release r = new Release();
        r.tag = o.optString("tag_name", "");
        r.version = r.tag.startsWith("v") ? r.tag.substring(1) : r.tag;
        r.notes = o.optString("body", "");
        r.htmlUrl = o.optString("html_url", "");
        JSONArray arr = o.optJSONArray("assets");
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                JSONObject a = arr.getJSONObject(i);
                String name = a.optString("name", "");
                if (!name.toLowerCase().endsWith(".apk")) continue;
                if (name.toLowerCase().contains("debug")) continue;   // 跳过调试包
                r.apkName = name;
                r.size = a.optLong("size", 0);
                r.apkUrl = a.optString("browser_download_url", "");
                break;
            }
        }
        if (r.apkUrl == null || r.apkUrl.isEmpty()) throw new Exception("这个版本没有 APK");
        return r;
    }

    /** 版本号比较：a>b 返回正数 */
    public static int compare(String a, String b) {
        String[] x = a.split("[^0-9]");
        String[] y = b.split("[^0-9]");
        int n = Math.max(x.length, y.length);
        for (int i = 0; i < n; i++) {
            int xi = i < x.length && !x[i].isEmpty() ? Integer.parseInt(x[i]) : 0;
            int yi = i < y.length && !y[i].isEmpty() ? Integer.parseInt(y[i]) : 0;
            if (xi != yi) return xi - yi;
        }
        return 0;
    }

    /** 单通道测速：拉前 200KB，返回 KB/s；失败返回 0 */
    public static float test(Channel c, String url) {
        HttpURLConnection conn = null;
        long t0 = System.currentTimeMillis();
        long got = 0;
        try {
            conn = (HttpURLConnection) new URL(c.prefix + url).openConnection();
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(6000);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("User-Agent", "SkyWeather-OTA");
            conn.setRequestProperty("Range", "bytes=0-204799");
            int code = conn.getResponseCode();
            if (code != 200 && code != 206) return 0;
            InputStream in = conn.getInputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) {
                got += n;
                if (got >= 204800 || System.currentTimeMillis() - t0 > 6000) break;
            }
            in.close();
            long ms = Math.max(1, System.currentTimeMillis() - t0);
            float kbs = got / 1024f / (ms / 1000f);
            c.speed = kbs;
            c.ok = got > 20480;
            return c.ok ? kbs : 0;
        } catch (Exception e) {
            c.speed = 0;
            c.ok = false;
            return 0;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    /** 并行测所有通道，返回最快的那个（都失败则返回直连） */
    public static Channel fastest(final String url, final List<Channel> list) {
        ExecutorService pool = Executors.newFixedThreadPool(list.size());
        List<Future<Float>> fs = new ArrayList<>();
        for (final Channel c : list) {
            fs.add(pool.submit(new Callable<Float>() {
                @Override
                public Float call() {
                    return test(c, url);
                }
            }));
        }
        Channel best = null;
        float bestSpeed = 0;
        for (int i = 0; i < list.size(); i++) {
            try {
                float s = fs.get(i).get(12, TimeUnit.SECONDS);
                if (s > bestSpeed) {
                    bestSpeed = s;
                    best = list.get(i);
                }
            } catch (Exception ignored) {
            }
        }
        pool.shutdownNow();
        return best == null ? list.get(0) : best;
    }

    public interface Progress {
        void onProgress(long done, long total);
    }

    /** 下载 APK 到 dest，支持断点续传（.part 文件） */
    public static void download(String prefix, String url, File dest, Progress p) throws Exception {
        File part = new File(dest.getAbsolutePath() + ".part");
        long start = part.exists() ? part.length() : 0;
        HttpURLConnection conn = (HttpURLConnection) new URL(prefix + url).openConnection();
        try {
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(20000);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("User-Agent", "SkyWeather-OTA");
            if (start > 0) conn.setRequestProperty("Range", "bytes=" + start + "-");
            int code = conn.getResponseCode();
            if (code != 200 && code != 206) throw new Exception("HTTP " + code);
            if (code == 200) start = 0;                       // 服务器不支持续传，重头下
            long total = start + conn.getContentLengthLong();
            InputStream in = conn.getInputStream();
            FileOutputStream out = new FileOutputStream(part, start > 0);
            byte[] buf = new byte[32768];
            long done = start;
            long last = 0;
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                done += n;
                long now = System.currentTimeMillis();
                if (p != null && now - last > 200) {
                    last = now;
                    p.onProgress(done, total);
                }
            }
            out.flush();
            out.close();
            in.close();
            if (dest.exists()) dest.delete();
            if (!part.renameTo(dest)) throw new Exception("保存失败");
            if (p != null) p.onProgress(done, total);
        } finally {
            conn.disconnect();
        }
    }
}