package com.skyweather.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;

import com.skyweather.data.CaiyunRadar;
import com.skyweather.data.City;
import com.skyweather.data.RadarClient;
import com.skyweather.data.TileCache;
import com.skyweather.util.Geo;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * 地图 + 雷达回波叠加：
 * 底图是高德路网瓦片（用颜色矩阵压成深色，城市名变浅色），上层是 RainViewer 回波瓦片
 * （同为 Web 墨卡托，天然对齐），再画城市红点标注与手机定位点。
 * 云雨动向靠回波帧循环播放直接看出来，不再画方向箭头。
 */
public class MapView extends View {

    public interface Listener {
        void onViewChanged();
    }

    private static final int TILE = 256;
    private static final float MIN_ZOOM = 4f;
    private static final float MAX_ZOOM = 11f;
    /** RainViewer 有效回波瓦片最高到 7 级，再高都是空白图 */
    private static final int RADAR_MAX_Z = 7;

    private TileCache tiles;
    private final TileCache.OnTile onTile = new TileCache.OnTile() {
        @Override
        public void onTile(Bitmap b) {
            postInvalidateOnAnimation();
        }
    };

    private double lat = 24.513, lon = 117.647;
    private float zoom = 7f;
    private boolean satellite;

    private List<RadarClient.Frame> frames;
    private int frameIdx = -1;

    private boolean hasMe;
    private double myLat, myLon;
    private float myAcc;

    private List<City> cities;
    private final List<RectF> labelRects = new ArrayList<>();
    private List<CaiyunRadar.Shot> shots;
    private int radarDrawn;
    /** 未来帧外推：每步的累计位移（7 级瓦片像素），方向允许逐步变化 */
    private float[] exX, exY;
    private long exMs = 600000L;

    private final Paint pBase = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final Paint pRadar = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final Paint pDot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pRing = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pCityFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pCityRing = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pCityText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final ColorMatrixColorFilter darkFilter;

    private float downX, downY;
    private double downLat, downLon;
    private float lastSpan;
    private boolean pinch;
    private GestureDetector gesture;

    public MapView(Context c, AttributeSet a) {
        super(c, a);
        // 回波压得比底图更"实"，颜色要能看清楚
        pRadar.setAlpha(205);
        pDot.setColor(0xFF2F9BFF);
        pRing.setStyle(Paint.Style.STROKE);
        pRing.setStrokeWidth(dp(2));
        pRing.setColor(0xFF2F9BFF);

        // 把浅色路网瓦片压成深色底图：先取灰度再反相（浅底→深底，深字→浅字），最后加一点蓝
        darkFilter = new ColorMatrixColorFilter(new ColorMatrix(new float[]{
                -.30f, -.30f, -.30f, 0, 230f,
                -.30f, -.30f, -.30f, 0, 240f,
                -.30f, -.30f, -.30f, 0, 252f,
                0, 0, 0, 1, 0}));

        pCityFill.setStyle(Paint.Style.FILL);
        pCityFill.setColor(0xFFE23B2E);
        pCityRing.setStyle(Paint.Style.STROKE);
        pCityRing.setStrokeWidth(dp(1.4f));
        pCityRing.setColor(0xFFE23B2E);
        pCityText.setColor(Color.WHITE);
        pCityText.setTextSize(dp(13));
        pCityText.setTextAlign(Paint.Align.CENTER);
        pCityText.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        pCityText.setShadowLayer(dp(2.5f), 0, dp(1), 0xE6000000);

        gesture = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDoubleTap(MotionEvent e) {
                zoomAt(2f, e.getX(), e.getY());
                return true;
            }
        });
    }

    public void init(File cacheDir) {
        tiles = new TileCache(cacheDir);
    }

    public void setFrames(List<RadarClient.Frame> f) {
        frames = f;
        if (f != null && !f.isEmpty()) frameIdx = f.size() - 1;
        invalidate();
    }

    /** 彩云雷达预报图：接在历史帧后面，时间轴后半段就是"未来" */
    public void setShots(List<CaiyunRadar.Shot> s) {
        shots = s;
        if (frameIdx >= frameCount()) frameIdx = frameCount() - 1;
        invalidate();
    }

    private int radarCount() {
        return frames == null ? 0 : frames.size();
    }

    /**
     * 未来帧：有彩云预报图就用彩云的整张图；
     * 没有就走本地外推——把最后一帧历史回波按当前雨带速度往后平移。
     */
    public void setExtrapolation(float[] cumX, float[] cumY, long stepMs) {
        if (cumX == null || cumY == null || cumX.length != cumY.length) {
            exX = null;
            exY = null;
            return;
        }
        exX = cumX;
        exY = cumY;
        if (stepMs >= 60000L) exMs = stepMs;
        if (frameIdx >= frameCount()) frameIdx = frameCount() - 1;
        invalidate();
    }

    /** 当前未来帧是不是本地外推出来的（不是真实的预报数据） */
    public boolean isExtrapolated() {
        return frameIdx >= radarCount() && shots == null && exX != null;
    }

    private int forecastCount() {
        if (shots != null) return shots.size();
        return exX == null ? 0 : exX.length;
    }

    public int frameCount() {
        return radarCount() + forecastCount();
    }

    public int frameIndex() {
        return frameIdx;
    }

    /** 当前帧是不是"未来"的预报帧 */
    public boolean isForecast() {
        return frameIdx >= radarCount();
    }

    public long frameTime() {
        return timeAt(frameIdx);
    }

    public long timeAt(int idx) {
        int n = radarCount();
        if (idx < 0) return 0;
        if (idx < n) return frames.get(idx).time;
        int k = idx - n;
        if (shots != null) return k < shots.size() ? shots.get(k).time : 0;
        if (frames == null || frames.isEmpty() || exX == null || k >= exX.length) return 0;
        return frames.get(n - 1).time + (k + 1) * exMs;
    }

    public void setFrame(int idx) {
        int total = frameCount();
        if (total <= 0) return;
        frameIdx = ((idx % total) + total) % total;
        invalidate();
    }

    public void setBase(boolean sat) {
        satellite = sat;
        invalidate();
    }

    public boolean isSatellite() {
        return satellite;
    }

    public void centerOn(double la, double lo, float z) {
        lat = Geo.clampLat(la);
        lon = lo;
        zoom = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, z));
        invalidate();
    }

    /** 以地图中心为基准缩放多少级（±1） */
    public void zoomBy(float dz) {
        if (getWidth() == 0 || getHeight() == 0) {
            zoom = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, zoom + dz));
            invalidate();
            return;
        }
        zoomAt((float) Math.pow(2, dz), getWidth() / 2f, getHeight() / 2f);
    }

    public void setMyLocation(double la, double lo, float acc) {
        hasMe = true;
        myLat = la;
        myLon = lo;
        myAcc = acc;
        invalidate();
    }

    public boolean hasLocation() {
        return hasMe;
    }

    public double myLat() {
        return myLat;
    }

    public double myLon() {
        return myLon;
    }

    /** 地图上要标注的城市（红色圆点 + 地名） */
    public void setCities(List<City> list) {
        cities = list;
        invalidate();
    }

    /** 上一帧真正画出来的回波瓦片数（0 表示瓦片没下载成功），用来判断"是不是没回波" */
    public int radarTilesDrawn() {
        return radarDrawn;
    }

    @Override
    protected void onDraw(Canvas c) {
        c.drawColor(0xFF0B1622);
        radarDrawn = 0;
        if (tiles == null) return;
        int w = getWidth();
        int h = getHeight();
        if (w == 0 || h == 0) return;

        int tz = zoomLevel();
        float scale = (float) Math.pow(2, zoom - tz);
        double cx = Geo.lonToX(lon, tz);
        double cy = Geo.latToY(lat, tz);
        double halfW = w / (2.0 * scale);
        double halfH = h / (2.0 * scale);

        int tx0 = (int) Math.floor((cx - halfW) / TILE);
        int tx1 = (int) Math.floor((cx + halfW) / TILE);
        int ty0 = (int) Math.floor((cy - halfH) / TILE);
        int ty1 = (int) Math.floor((cy + halfH) / TILE);
        int n = 1 << tz;

        pBase.setColorFilter(satellite ? null : darkFilter);
        RectF dst = new RectF();
        for (int tx = tx0; tx <= tx1; tx++) {
            for (int ty = ty0; ty <= ty1; ty++) {
                if (ty < 0 || ty >= n) continue;
                int wx = ((tx % n) + n) % n;
                float left = (float) (((double) tx * TILE - cx) * scale + w / 2.0);
                float top = (float) (((double) ty * TILE - cy) * scale + h / 2.0);
                dst.set(left, top, left + TILE * scale, top + TILE * scale);

                String bk = (satellite ? "sat" : "road") + "/" + tz + "/" + wx + "/" + ty;
                Bitmap bb = tiles.get(bk);
                if (bb != null) {
                    c.drawBitmap(bb, null, dst, pBase);
                } else {
                    tiles.load(bk, satellite
                            ? RadarClient.amapSat(tz, wx, ty)
                            : RadarClient.amapRoad(tz, wx, ty), onTile);
                }
            }
        }

        drawRadar(c, w, h);

        if (cities != null && !cities.isEmpty()) drawCities(c, tz, scale, cx, cy);
        if (hasMe) drawMe(c);
    }

    /**
     * 回波单独画一层：RainViewer 只提供到 7 级的有效瓦片（8 级往上都是空白图），
     * 所以放大后仍取 7 级瓦片，按放大倍数拉大铺满，街镇级也能看到雨层。
     */
    private void drawRadar(Canvas c, int w, int h) {
        int n = radarCount();
        if (frameIdx >= n) {           // 未来帧
            int k = frameIdx - n;
            if (shots != null) {        // 彩云整张预报雷达图按经纬度贴合
                if (k >= 0 && k < shots.size()) drawShot(c, w, h, shots.get(k));
            } else if (exX != null && k >= 0 && k < exX.length) {
                drawAdvected(c, w, h, k + 1);
            }
            return;
        }
        if (frames == null || frameIdx < 0 || frameIdx >= frames.size()) return;
        RadarClient.Frame f = frames.get(frameIdx);
        int rz = Math.min(zoomLevel(), RADAR_MAX_Z);
        float rscale = (float) Math.pow(2, zoom - rz);
        double rcx = Geo.lonToX(lon, rz);
        double rcy = Geo.latToY(lat, rz);
        double halfW = w / (2.0 * rscale);
        double halfH = h / (2.0 * rscale);

        int tx0 = (int) Math.floor((rcx - halfW) / TILE);
        int tx1 = (int) Math.floor((rcx + halfW) / TILE);
        int ty0 = (int) Math.floor((rcy - halfH) / TILE);
        int ty1 = (int) Math.floor((rcy + halfH) / TILE);
        int tn = 1 << rz;

        RectF dst = new RectF();
        for (int tx = tx0; tx <= tx1; tx++) {
            for (int ty = ty0; ty <= ty1; ty++) {
                if (ty < 0 || ty >= tn) continue;
                int wx = ((tx % tn) + tn) % tn;
                float left = (float) (((double) tx * TILE - rcx) * rscale + w / 2.0);
                float top = (float) (((double) ty * TILE - rcy) * rscale + h / 2.0);
                dst.set(left, top, left + TILE * rscale, top + TILE * rscale);

                String rk = "radar/" + f.time + "/" + rz + "/" + wx + "/" + ty;
                Bitmap rb = tiles.get(rk);
                if (rb != null) {
                    c.drawBitmap(rb, null, dst, pRadar);
                    radarDrawn++;
                } else {
                    tiles.load(rk, RadarClient.tileUrl(f, rz, wx, ty), onTile);
                }
            }
        }
    }

    /**
     * 本地外推的"未来帧"：复用最后一帧历史回波瓦片，整层按雨带位移平移。
     * step 是从最后一帧往后第几步（1 = +10 分钟）。
     */
    private void drawAdvected(Canvas c, int w, int h, int step) {
        if (frames == null || frames.isEmpty()) return;
        RadarClient.Frame f = frames.get(frames.size() - 1);
        int rz = Math.min(zoomLevel(), RADAR_MAX_Z);
        float rscale = (float) Math.pow(2, zoom - rz);
        float ox = (step >= 1 && step <= exX.length ? exX[step - 1] : 0) * rscale;
        float oy = (step >= 1 && step <= exY.length ? exY[step - 1] : 0) * rscale;

        double rcx = Geo.lonToX(lon, rz);
        double rcy = Geo.latToY(lat, rz);
        // 回波整层往 (ox, oy) 方向挪，所以视口在瓦片坐标里要反着挪
        double vcx = rcx - ox / rscale;
        double vcy = rcy - oy / rscale;
        double halfW = w / (2.0 * rscale);
        double halfH = h / (2.0 * rscale);

        int tx0 = (int) Math.floor((vcx - halfW) / TILE) - 1;
        int tx1 = (int) Math.floor((vcx + halfW) / TILE) + 1;
        int ty0 = (int) Math.floor((vcy - halfH) / TILE) - 1;
        int ty1 = (int) Math.floor((vcy + halfH) / TILE) + 1;
        int n = 1 << rz;

        RectF dst = new RectF();
        for (int tx = tx0; tx <= tx1; tx++) {
            for (int ty = ty0; ty <= ty1; ty++) {
                if (ty < 0 || ty >= n) continue;
                int wx = ((tx % n) + n) % n;
                float left = (float) (((double) tx * TILE - rcx) * rscale + w / 2.0 + ox);
                float top = (float) (((double) ty * TILE - rcy) * rscale + h / 2.0 + oy);
                dst.set(left, top, left + TILE * rscale, top + TILE * rscale);

                String rk = "radar/" + f.time + "/" + rz + "/" + wx + "/" + ty;
                Bitmap rb = tiles.get(rk);
                if (rb != null) {
                    c.drawBitmap(rb, null, dst, pRadar);
                    radarDrawn++;
                } else {
                    tiles.load(rk, RadarClient.tileUrl(f, rz, wx, ty), onTile);
                }
            }
        }
    }

    /** 彩云预报雷达图：按返回的经纬度范围贴合到当前地图视口 */
    private void drawShot(Canvas c, int w, int h, CaiyunRadar.Shot s) {
        int tz = zoomLevel();
        float scale = (float) Math.pow(2, zoom - tz);
        double cx = Geo.lonToX(lon, tz);
        double cy = Geo.latToY(lat, tz);
        float left = (float) ((Geo.lonToX(s.sLon, tz) - cx) * scale + w / 2.0);
        float right = (float) ((Geo.lonToX(s.nLon, tz) - cx) * scale + w / 2.0);
        float top = (float) ((Geo.latToY(s.nLat, tz) - cy) * scale + h / 2.0);
        float bottom = (float) ((Geo.latToY(s.sLat, tz) - cy) * scale + h / 2.0);
        RectF dst = new RectF(left, top, right, bottom);
        String key = "cy/" + s.time;
        Bitmap b = tiles.get(key);
        if (b != null) {
            c.drawBitmap(b, null, dst, pRadar);
            radarDrawn++;
        } else {
            tiles.load(key, s.url, onTile);
        }
    }

    /** 城市：红圈圆点 + 白色描边地名，重叠的自动让位 */
    private void drawCities(Canvas c, int tz, float scale, double cx, double cy) {
        int w = getWidth();
        int h = getHeight();
        labelRects.clear();
        float padTop = dp(96);
        for (int i = 0; i < cities.size(); i++) {
            City city = cities.get(i);
            float sx = (float) ((Geo.lonToX(city.lon, tz) - cx) * scale + w / 2.0);
            float sy = (float) ((Geo.latToY(city.lat, tz) - cy) * scale + h / 2.0);
            if (sx < dp(20) || sx > w - dp(20) || sy < padTop || sy > h - dp(90)) continue;

            String name = city.name;
            float tw = pCityText.measureText(name);
            RectF r = new RectF(sx - tw / 2f - dp(6), sy - dp(9), sx + tw / 2f + dp(6), sy + dp(22));
            boolean clash = false;
            for (int j = 0; j < labelRects.size(); j++) {
                if (RectF.intersects(labelRects.get(j), r)) {
                    clash = true;
                    break;
                }
            }
            if (clash) continue;
            labelRects.add(r);

            c.drawCircle(sx, sy, dp(7), pCityRing);
            c.drawCircle(sx, sy, dp(3.6f), pCityFill);
            c.drawText(name, sx, sy + dp(19), pCityText);
        }
    }

    private void drawMe(Canvas c) {
        int tz = zoomLevel();
        float scale = (float) Math.pow(2, zoom - tz);
        double mx = Geo.lonToX(myLon, tz);
        double my = Geo.latToY(myLat, tz);
        double cx = Geo.lonToX(lon, tz);
        double cy = Geo.latToY(lat, tz);
        float sx = (float) ((mx - cx) * scale + getWidth() / 2.0);
        float sy = (float) ((my - cy) * scale + getHeight() / 2.0);

        // 精度圈（按公里换算成像素）
        double kmPerPx = Geo.kmPerPixel(tz, myLat) / scale;
        if (myAcc > 30 && kmPerPx > 0) {
            float r = (float) (myAcc / 1000.0 / kmPerPx);
            if (r < getWidth()) {
                pRing.setAlpha(70);
                c.drawCircle(sx, sy, r, pRing);
                pRing.setAlpha(255);
            }
        }
        pDot.setAlpha(50);
        c.drawCircle(sx, sy, dp(11), pDot);
        pDot.setAlpha(255);
        c.drawCircle(sx, sy, dp(5), pDot);
        pDot.setColor(Color.WHITE);
        c.drawCircle(sx, sy, dp(2), pDot);
        pDot.setColor(0xFF2F9BFF);
    }

    private int zoomLevel() {
        int z = (int) Math.floor(zoom);
        return Math.max(4, Math.min(18, z));
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        gesture.onTouchEvent(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                downY = e.getY();
                downLat = lat;
                downLon = lon;
                pinch = false;
                lastSpan = 0;
                return true;
            case MotionEvent.ACTION_POINTER_DOWN:
                pinch = true;
                lastSpan = span(e);
                return true;
            case MotionEvent.ACTION_MOVE:
                if (e.getPointerCount() >= 2) {
                    float s = span(e);
                    if (lastSpan > 1f && s > 1f) {
                        zoomAt(s / lastSpan, (e.getX(0) + e.getX(1)) / 2f, (e.getY(0) + e.getY(1)) / 2f);
                    }
                    lastSpan = s;
                } else if (!pinch) {
                    panBy(e.getX() - downX, e.getY() - downY);
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                pinch = false;
                lastSpan = 0;
                return true;
        }
        return super.onTouchEvent(e);
    }

    private float span(MotionEvent e) {
        if (e.getPointerCount() < 2) return 0;
        float dx = e.getX(0) - e.getX(1);
        float dy = e.getY(0) - e.getY(1);
        return (float) Math.hypot(dx, dy);
    }

    private void panBy(float dx, float dy) {
        int tz = zoomLevel();
        double scale = Math.pow(2, zoom - tz);
        double nx = Geo.lonToX(downLon, tz) - dx / scale;
        double ny = Geo.latToY(downLat, tz) - dy / scale;
        double total = TILE * (double) (1 << tz);
        nx = ((nx % total) + total) % total;
        ny = Math.max(0, Math.min(total - 1, ny));
        lon = Geo.xToLon(nx, tz);
        lat = Geo.yToLat(ny, tz);
        if (lat > 84.5) lat = 84.5;
        if (lat < -84.5) lat = -84.5;
        invalidate();
    }

    private void zoomAt(float factor, float fx, float fy) {
        if (factor <= 0) return;
        int w = getWidth();
        int h = getHeight();
        if (w == 0 || h == 0) return;
        int tz = zoomLevel();
        double scale = Math.pow(2, zoom - tz);
        double gx = Geo.lonToX(lon, tz) + (fx - w / 2.0) / scale;
        double gy = Geo.latToY(lat, tz) + (fy - h / 2.0) / scale;
        float nz = (float) Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, zoom + Math.log(factor) / Math.log(2)));
        if (Math.abs(nz - zoom) < 0.001f) return;
        int ntz = Math.max(4, Math.min(18, (int) Math.floor(nz)));
        double nscale = Math.pow(2, nz - ntz);
        double glon = Geo.xToLon(gx, tz);
        double glat = Geo.yToLat(gy, tz);
        double ngx = Geo.lonToX(glon, ntz);
        double ngy = Geo.latToY(glat, ntz);
        zoom = nz;
        lon = Geo.xToLon(ngx - (fx - w / 2.0) / nscale, ntz);
        lat = Geo.yToLat(ngy - (fy - h / 2.0) / nscale, ntz);
        invalidate();
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }
}
