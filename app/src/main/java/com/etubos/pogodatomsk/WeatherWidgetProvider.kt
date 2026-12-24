package com.etubos.pogodatomsk

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import java.util.concurrent.Executors

class WeatherWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (widgetId in appWidgetIds) {
            updateAppWidget(context, appWidgetManager, widgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) {
            val widgetId = intent.getIntExtra(
                AppWidgetManager.EXTRA_APPWIDGET_ID,
                AppWidgetManager.INVALID_APPWIDGET_ID
            )
            if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                val manager = AppWidgetManager.getInstance(context)
                updateAppWidget(context, manager, widgetId, showLoading = true)
            }
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        for (widgetId in appWidgetIds) {
            WidgetPrefs.deleteConfig(context, widgetId)
        }
    }

    companion object {
        const val ACTION_REFRESH = "com.etubos.pogodatomsk.ACTION_REFRESH"
        private val executor = Executors.newSingleThreadExecutor()

        fun updateAppWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            widgetId: Int,
            showLoading: Boolean = false
        ) {
            val config = WidgetPrefs.loadConfig(context, widgetId)
            val views = RemoteViews(context.packageName, R.layout.widget_weather)

            val shortCityName = config.cityName.substringBefore(",").trim()
            views.setTextViewText(R.id.tv_city, shortCityName)
            views.setString(R.id.tc_time, "setTimeZone", config.timeZone)
            views.setString(R.id.tc_date, "setTimeZone", config.timeZone)

            if (showLoading) {
                views.setTextViewText(R.id.tv_condition, "Обновление...")
            }

            // Кнопка ручного обновления
            val refreshIntent = Intent(context, WeatherWidgetProvider::class.java).apply {
                action = ACTION_REFRESH
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
            }
            val refreshPending = PendingIntent.getBroadcast(
                context,
                widgetId,
                refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.btn_refresh, refreshPending)

            // Нажатие на город открывает настройки конкретного виджета
            val configIntent = Intent(context, WidgetConfigActivity::class.java).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val configPending = PendingIntent.getActivity(
                context,
                widgetId + 10000,
                configIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.tv_city, configPending)

            appWidgetManager.updateAppWidget(widgetId, views)

            executor.execute {
                val data = WeatherRepository.fetchWeather(config)
                val updatedViews = RemoteViews(context.packageName, R.layout.widget_weather)

                updatedViews.setTextViewText(R.id.tv_city, shortCityName)
                updatedViews.setString(R.id.tc_time, "setTimeZone", config.timeZone)
                updatedViews.setString(R.id.tc_date, "setTimeZone", config.timeZone)
                updatedViews.setOnClickPendingIntent(R.id.btn_refresh, refreshPending)
                updatedViews.setOnClickPendingIntent(R.id.tv_city, configPending)

                if (data != null) {
                    updatedViews.setTextViewText(R.id.tv_temp_now, formatTemp(data.tempNow))
                    updatedViews.setTextViewText(R.id.tv_condition, data.conditionText)
                    updatedViews.setTextViewText(
                        R.id.tv_day_night,
                        "Днём ${formatTemp(data.dayMaxTemp)} • Ночью ${formatTemp(data.nightMinTemp)}"
                    )
                    updatedViews.setTextViewText(
                        R.id.tv_details,
                        "Ощущ. ${formatTemp(data.apparentTemp)} • ${data.windSpeed} м/с • ${data.humidity}% • ${data.pressureMmHg} мм"
                    )

                    val hourViews = listOf(
                        R.id.tv_hour_1,
                        R.id.tv_hour_2,
                        R.id.tv_hour_3,
                        R.id.tv_hour_4
                    )
                    for (i in hourViews.indices) {
                        if (i < data.hourly.size) {
                            val h = data.hourly[i]
                            updatedViews.setTextViewText(
                                hourViews[i],
                                "${h.time}\n${formatTemp(h.temp)}"
                            )
                        }
                    }

                    updatedViews.setTextViewText(R.id.tv_updated, "Обновлено: ${data.updatedAt}")
                } else {
                    updatedViews.setTextViewText(R.id.tv_condition, "Нет связи с метеосервером")
                }

                appWidgetManager.updateAppWidget(widgetId, updatedViews)
            }
        }

        private fun formatTemp(t: Int): String {
            return if (t > 0) "+$t°" else "$t°"
        }
    }
}
