package com.skyweather.widget;

import android.content.Context;
import android.widget.RemoteViews;

import com.skyweather.R;
import com.skyweather.model.WeatherData;

public class DailyWidgetProvider extends BaseWidgetProvider {

    @Override
    protected int layoutId() {
        return R.layout.widget_daily;
    }

    @Override
    protected RemoteViews build(Context c, WeatherData d, int widthDp) {
        return WidgetBuilder.daily(c, d, widthDp);
    }
}
