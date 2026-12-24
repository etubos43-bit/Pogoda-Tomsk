package com.etubos.pogodatomsk

import android.content.Context

data class WidgetCityConfig(
    val cityName: String,
    val lat: Double,
    val lon: Double,
    val timeZone: String
)

object WidgetPrefs {
    private const val PREFS_NAME = "pogoda_widget_prefs"

    fun saveConfig(context: Context, widgetId: Int, config: WidgetCityConfig) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString("city_$widgetId", config.cityName)
            .putString("lat_$widgetId", config.lat.toString())
            .putString("lon_$widgetId", config.lon.toString())
            .putString("tz_$widgetId", config.timeZone)
            .apply()
    }

    fun loadConfig(context: Context, widgetId: Int): WidgetCityConfig {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val city = prefs.getString("city_$widgetId", "Томск") ?: "Томск"
        val lat = prefs.getString("lat_$widgetId", "56.4846")?.toDoubleOrNull() ?: 56.4846
        val lon = prefs.getString("lon_$widgetId", "84.9476")?.toDoubleOrNull() ?: 84.9476
        val tz = prefs.getString("tz_$widgetId", "Asia/Tomsk") ?: "Asia/Tomsk"
        return WidgetCityConfig(city, lat, lon, tz)
    }

    fun deleteConfig(context: Context, widgetId: Int) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .remove("city_$widgetId")
            .remove("lat_$widgetId")
            .remove("lon_$widgetId")
            .remove("tz_$widgetId")
            .apply()
    }
}
