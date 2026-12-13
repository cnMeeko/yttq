package com.skyweather.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

import com.skyweather.model.WeatherData;
import com.skyweather.util.T;

import java.util.ArrayList;
import java.util.List;

/** 未来两小时降水柱状图（15 分钟一格，类似彩云天气的降水趋势） */
public class PrecipChartView extends View {

    private final List<WeatherData.Minute> items = new ArrayList<>();
    private final Paint barP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float d;

    public PrecipChartView(Context c) {
        this(c, null);
    }

    public PrecipChartView(Context c, AttributeSet a) {
        super(c, a);
        d = c.getResources().getDisplayMetrics().density;
        gridP.setColor(0x22FFFFFF);
        gridP.setStrokeWidth(1);
        textP.setColor(0x99FFFFFF);
        textP.setTextSize(9 * d);
        textP.setTextAlign(Paint.Align.CENTER);
    }

    public void setData(List<WeatherData.Minute> m) {
        items.clear();
        if (m != null) items.addAll(m);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w == 0 || h == 0) return;

        float labelH = 16 * d;
        float top = 14 * d;
        float bottom = h - labelH;
        float chartH = bottom - top;

        // 网格
        for (int i = 1; i <= 2; i++) {
            float y = bottom - chartH * i / 3f;
            canvas.drawLine(0, y, w, y, gridP);
        }

        if (items.isEmpty()) {
            textP.setTextSize(11 * d);
            canvas.drawText("暂无降水数据", w / 2f, h / 2f, textP);
            return;
        }

        double max = 0.4;
        for (WeatherData.Minute m : items) max = Math.max(max, m.precip);

        int n = items.size();
        float slot = (float) w / n;
        float barW = Math.min(slot * 0.56f, 26 * d);

        for (int i = 0; i < n; i++) {
            WeatherData.Minute m = items.get(i);
            float cx = slot * i + slot / 2f;
            float v = (float) Math.min(1.0, m.precip / max);
            float hgt = Math.max(m.precip > 0.02 ? 4 * d : 2 * d, chartH * v);
            float left = cx - barW / 2f;
            float right = cx + barW / 2f;
            float bottomY = bottom;
            RectF r = new RectF(left, bottomY - hgt, right, bottomY);

            if (m.precip > 0.02) {
                barP.setShader(new LinearGradient(0, bottomY - hgt, 0, bottomY,
                        new int[]{0xFF7FD4FF, 0xFF2D7FE0}, null, Shader.TileMode.CLAMP));
            } else {
                barP.setShader(null);
                barP.setColor(0x33FFFFFF);
            }
            canvas.drawRoundRect(r, barW / 2f, barW / 2f, barP);

            // 时间标签：每两格显示一次
            if (i % 2 == 0 || i == n - 1) {
                String lb = i == 0 ? "现在" : T.hm(m.time);
                canvas.drawText(lb, cx, h - 4 * d, textP);
            }
        }
    }
}