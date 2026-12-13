package com.skyweather.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.View;

import androidx.core.content.ContextCompat;

import com.skyweather.R;
import com.skyweather.model.WeatherData;
import com.skyweather.util.Wx;

import java.util.ArrayList;
import java.util.List;

/** 24 小时预报横条：时间 / 温度曲线 / 天气图标 / 降水概率 */
public class HourlyBandView extends View {

    private final List<WeatherData.Hour> items = new ArrayList<>();
    private final Paint timeP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tempP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint curveP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint popP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path curve = new Path();
    private final Path fillPath = new Path();

    private float colW;
    private float d;

    public HourlyBandView(Context c) {
        this(c, null);
    }

    public HourlyBandView(Context c, AttributeSet a) {
        super(c, a);
        d = c.getResources().getDisplayMetrics().density;
        colW = 58 * d;

        timeP.setTextAlign(Paint.Align.CENTER);
        timeP.setTextSize(11 * d);
        timeP.setColor(0xCCFFFFFF);

        tempP.setTextAlign(Paint.Align.CENTER);
        tempP.setTextSize(15 * d);
        tempP.setColor(Color.WHITE);
        tempP.setFakeBoldText(true);

        curveP.setStyle(Paint.Style.STROKE);
        curveP.setStrokeWidth(1.8f * d);
        curveP.setColor(0xFFFFFFFF);
        curveP.setAlpha(230);

        popP.setTextAlign(Paint.Align.CENTER);
        popP.setTextSize(11 * d);
        popP.setColor(0xFF7FD4FF);

        dotP.setColor(0xFF7FD4FF);
    }

    public void setData(List<WeatherData.Hour> hours) {
        items.clear();
        if (hours != null) items.addAll(hours);
        requestLayout();
        invalidate();
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int w = (int) Math.max(getSuggestedMinimumWidth(), items.size() * colW);
        setMeasuredDimension(w, (int) (188 * d));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (items.isEmpty()) return;
        int n = items.size();

        float timeY = 20 * d;
        float tempY = 46 * d;
        float chartTop = 58 * d;
        float chartBottom = 116 * d;
        float iconCenterY = 138 * d;
        float iconSize = 30 * d;
        float popY = 178 * d;

        double min = 999, max = -999;
        for (WeatherData.Hour h : items) {
            min = Math.min(min, h.temp);
            max = Math.max(max, h.temp);
        }
        if (max - min < 3) {
            max = min + 3;
        }
        float pad = 8 * d;
        float top = chartTop + pad;
        float bottom = chartBottom - pad;

        // 温度曲线路径
        curve.reset();
        fillPath.reset();
        float[] xs = new float[n];
        float[] ys = new float[n];
        for (int i = 0; i < n; i++) {
            xs[i] = colW * i + colW / 2f;
            ys[i] = (float) (bottom - (items.get(i).temp - min) / (max - min) * (bottom - top));
        }
        curve.moveTo(xs[0], ys[0]);
        for (int i = 1; i < n; i++) {
            float midX = (xs[i - 1] + xs[i]) / 2f;
            curve.cubicTo(midX, ys[i - 1], midX, ys[i], xs[i], ys[i]);
        }
        fillPath.addPath(curve);
        fillPath.lineTo(xs[n - 1], chartBottom);
        fillPath.lineTo(xs[0], chartBottom);
        fillPath.close();

        fillP.setShader(new LinearGradient(0, top, 0, chartBottom,
                new int[]{0x45FFFFFF, 0x00FFFFFF}, null, Shader.TileMode.CLAMP));
        canvas.drawPath(fillPath, fillP);
        canvas.drawPath(curve, curveP);

        Drawable icon = null;
        for (int i = 0; i < n; i++) {
            WeatherData.Hour h = items.get(i);
            float cx = xs[i];

            // 时间
            timeP.setColor(h.isNow ? 0xFFFFFFFF : 0xCCFFFFFF);
            timeP.setFakeBoldText(h.isNow);
            canvas.drawText(h.label, cx, timeY, timeP);

            // 温度
            canvas.drawText(Math.round(h.temp) + "°", cx, tempY, tempP);

            // 曲线节点
            canvas.drawCircle(cx, ys[i], 2.4f * d, dotP);

            // 图标
            icon = ContextCompat.getDrawable(getContext(), Wx.icon(h.code, h.isDay));
            if (icon != null) {
                int s = (int) iconSize;
                icon.setBounds((int) (cx - s / 2f), (int) (iconCenterY - s / 2f),
                        (int) (cx + s / 2f), (int) (iconCenterY + s / 2f));
                icon.setAlpha(h.isNow ? 255 : 235);
                icon.draw(canvas);
            }

            // 降水概率
            if (h.pop >= 20) {
                canvas.drawText(h.pop + "%", cx, popY, popP);
            }
        }

        // 分隔线（今日/明日）
        for (int i = 1; i < n; i++) {
            if (!com.skyweather.util.T.sameDay(items.get(i - 1).time, items.get(i).time)) {
                Paint p = new Paint();
                p.setColor(0x33FFFFFF);
                p.setStrokeWidth(1);
                canvas.drawLine(colW * i, 8 * d, colW * i, chartBottom + 40 * d, p);
                Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
                tp.setColor(0x99FFFFFF);
                tp.setTextSize(9 * d);
                canvas.drawText(com.skyweather.util.T.md2(items.get(i).time),
                        colW * i + colW / 2f - 10 * d, 10 * d, tp);
            }
        }
    }

    public void setColumnWidthDp(float dp) {
        colW = dp * d;
        requestLayout();
    }

    private RectF rr(float l, float t, float r, float b) {
        return new RectF(l, t, r, b);
    }
}