package com.etubos.pogodatomsk

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

data class HourlyItem(
    val time: String,
    val temp: Int
)

data class DailyItem(
    val dayLabel: String,
    val maxTemp: Int,
    val minTemp: Int
)

data class WeatherData(
    val tempNow: Int,
    val apparentTemp: Int,
    val windSpeed: Int,
    val humidity: Int,
    val pressureMmHg: Int,
    val conditionText: String,
    val dayMaxTemp: Int,
    val nightMinTemp: Int,
    val hourly: List<HourlyItem>,
    val dailyList: List<DailyItem>,
    val updatedAt: String
)

object WeatherRepository {

    fun fetchWeather(config: WidgetCityConfig): WeatherData? {
        return try {
            val tzEncoded = URLEncoder.encode(config.timeZone, "UTF-8")
            val baseApi = "https://api." + "open-meteo" + ".com/v1/forecast"

            val urlStr = "$baseApi" +
                    "?latitude=${config.lat}" +
                    "&longitude=${config.lon}" +
                    "&current=temperature_2m,apparent_temperature,relative_humidity_2m,surface_pressure,wind_speed_10m,weather_code" +
                    "&hourly=temperature_2m" +
                    "&daily=temperature_2m_max,temperature_2m_min" +
                    "&wind_speed_unit=ms" +
                    "&timezone=$tzEncoded" +
                    "&forecast_days=6"

            val jsonStr = httpGet(urlStr) ?: return null
            val root = JSONObject(jsonStr)

            val current = root.getJSONObject("current")
            val tempNow = current.getDouble("temperature_2m").roundToInt()
            val apparentTemp = current.getDouble("apparent_temperature").roundToInt()
            val humidity = current.getInt("relative_humidity_2m")
            val pressureHpa = current.getDouble("surface_pressure")
            val pressureMmHg = (pressureHpa * 0.750062).roundToInt()
            val windSpeed = current.getDouble("wind_speed_10m").roundToInt()
            val weatherCode = current.getInt("weather_code")
            val currentTimeIso = current.getString("time")

            val daily = root.getJSONObject("daily")
            val dailyDates = daily.getJSONArray("time")
            val dailyMaxArr = daily.getJSONArray("temperature_2m_max")
            val dailyMinArr = daily.getJSONArray("temperature_2m_min")

            val dayMax = dailyMaxArr.getDouble(0).roundToInt()
            val nightMin = dailyMinArr.getDouble(0).roundToInt()

            val inDateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val outDayFmt = SimpleDateFormat("EEE, d", Locale("ru"))
            val dailyItems = mutableListOf<DailyItem>()
            for (i in 1 until dailyDates.length()) {
                val rawDate = dailyDates.getString(i)
                val label = try {
                    val parsed = inDateFmt.parse(rawDate)
                    if (parsed != null) outDayFmt.format(parsed).replaceFirstChar { it.uppercase() } else rawDate.takeLast(5)
                } catch (_: Exception) {
                    rawDate.takeLast(5)
                }
                val dMax = dailyMaxArr.getDouble(i).roundToInt()
                val dMin = dailyMinArr.getDouble(i).roundToInt()
                dailyItems.add(DailyItem(label, dMax, dMin))
            }

            val hourlyObj = root.getJSONObject("hourly")
            val timesArr = hourlyObj.getJSONArray("time")
            val tempsArr = hourlyObj.getJSONArray("temperature_2m")

            val currentHourPrefix = currentTimeIso.take(13)
            var startIdx = 0
            for (i in 0 until timesArr.length()) {
                if (timesArr.getString(i).startsWith(currentHourPrefix)) {
                    startIdx = i
                    break
                }
            }

            val hourlyList = mutableListOf<HourlyItem>()
            for (step in listOf(3, 6, 9, 12)) {
                val idx = startIdx + step
                if (idx < timesArr.length()) {
                    val tStr = timesArr.getString(idx).substringAfter("T")
                    val tVal = tempsArr.getDouble(idx).roundToInt()
                    hourlyList.add(HourlyItem(tStr, tVal))
                }
            }

            val sdf = SimpleDateFormat("HH:mm", Locale.getDefault())
            val tz = try {
                TimeZone.getTimeZone(config.timeZone)
            } catch (_: Exception) {
                TimeZone.getDefault()
            }
            sdf.timeZone = tz
            val updatedStr = sdf.format(Date())

            WeatherData(
                tempNow = tempNow,
                apparentTemp = apparentTemp,
                windSpeed = windSpeed,
                humidity = humidity,
                pressureMmHg = pressureMmHg,
                conditionText = decodeWeatherCode(weatherCode),
                dayMaxTemp = dayMax,
                nightMinTemp = nightMin,
                hourly = hourlyList,
                dailyList = dailyItems,
                updatedAt = updatedStr
            )
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    fun searchCities(query: String): List<WidgetCityConfig> {
        return try {
            val encoded = URLEncoder.encode(query.trim(), "UTF-8")
            val geoApi = "https://geocoding-api." + "open-meteo" + ".com/v1/search"

            val urlStr = "$geoApi?name=$encoded&count=5&language=ru&format=json"
            val jsonStr = httpGet(urlStr) ?: return emptyList()
            val root = JSONObject(jsonStr)
            if (!root.has("results")) return emptyList()

            val results = root.getJSONArray("results")
            val list = mutableListOf<WidgetCityConfig>()
            for (i in 0 until results.length()) {
                val item = results.getJSONObject(i)
                val name = item.getString("name")
                val country = item.optString("country", "")
                val admin1 = item.optString("admin1", "")
                val lat = item.getDouble("latitude")
                val lon = item.getDouble("longitude")
                val tz = item.optString("timezone", "Asia/Tomsk")

                val fullLabel = listOf(name, admin1, country)
                    .filter { it.isNotBlank() }
                    .distinct()
                    .joinToString(", ")

                list.add(WidgetCityConfig(fullLabel, lat, lon, tz))
            }
            list
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList()
        }
    }

    private fun httpGet(urlStr: String): String? {
        val conn = URL(urlStr).openConnection() as HttpURLConnection
        conn.requestMethod = "GET"
        conn.connectTimeout = 10000
        conn.readTimeout = 10000
        return try {
            if (conn.responseCode == 200) {
                conn.inputStream.bufferedReader().use { it.readText() }
            } else {
                null
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun decodeWeatherCode(code: Int): String {
        return when (code) {
            0 -> "Ясно"
            1 -> "Преимущественно ясно"
            2 -> "Переменная облачность"
            3 -> "Пасмурно"
            45, 48 -> "Туман"
            51, 53, 55 -> "Морось"
            56, 57 -> "Ледяная морось"
            61, 63, 65 -> "Дождь"
            66, 67 -> "Ледяной дождь"
            71, 73, 75 -> "Снегопад"
            77 -> "Снежные зёрна"
            80, 81, 82 -> "Ливень"
            85, 86 -> "Снежный заряд"
            95 -> "Гроза"
            96, 99 -> "Гроза с градом"
            else -> "Облачно"
        }
    }
}
