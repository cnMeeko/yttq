package com.skyweather.widget;

import android.content.Context;
import android.widget.RemoteViews;

import com.skyweather.R;
import com.skyweather.model.WeatherData;

public class HourlyWidgetProvider extends BaseWidgetProvider {

    @Override
    protected int layoutId() {
        return R.layout.widget_hourly;
    }

    @Override
    protected RemoteViews build(Context c, WeatherData d, int widthDp) {
        return WidgetBuilder.hourly(c, d, widthDp);
    }
}
