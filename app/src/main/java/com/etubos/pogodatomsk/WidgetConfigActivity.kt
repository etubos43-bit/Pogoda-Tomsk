package com.etubos.pogodatomsk

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import java.util.concurrent.Executors

class WidgetConfigActivity : AppCompatActivity() {

    private var appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
    private val executor = Executors.newSingleThreadExecutor()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)
        setContentView(R.layout.activity_widget_config)

        appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        val tvInfo = findViewById<TextView>(R.id.tv_widget_id_info)
        val btnTomsk = findViewById<Button>(R.id.btn_preset_tomsk)
        val etSearch = findViewById<EditText>(R.id.et_search_city)
        val btnSearch = findViewById<Button>(R.id.btn_search_city)
        val tvStatus = findViewById<TextView>(R.id.tv_search_status)
        val llResults = findViewById<LinearLayout>(R.id.ll_search_results)

        val etCityName = findViewById<EditText>(R.id.et_city_name)
        val etLat = findViewById<EditText>(R.id.et_lat)
        val etLon = findViewById<EditText>(R.id.et_lon)
        val etTimezone = findViewById<EditText>(R.id.et_timezone)
        val btnSave = findViewById<Button>(R.id.btn_save_widget)

        if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            tvInfo.text = "Настройка виджета #$appWidgetId"
            val existing = WidgetPrefs.loadConfig(this, appWidgetId)
            etCityName.setText(existing.cityName)
            etLat.setText(existing.lat.toString())
            etLon.setText(existing.lon.toString())
            etTimezone.setText(existing.timeZone)
        } else {
            tvInfo.text = "Чтобы добавить виджет, зажмите пустое место на рабочем столе -> Виджеты -> Погода Виджет"
        }

        btnTomsk.setOnClickListener {
            etCityName.setText("Томск")
            etLat.setText("56.4846")
            etLon.setText("84.9476")
            etTimezone.setText("Asia/Tomsk")
            llResults.removeAllViews()
            tvStatus.text = "Выбран г. Томск (Asia/Tomsk)"
        }

        btnSearch.setOnClickListener {
            val query = etSearch.text.toString().trim()
            if (query.isEmpty()) {
                Toast.makeText(this, "Введите название города", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            tvStatus.text = "Поиск города..."
            llResults.removeAllViews()

            executor.execute {
                val found = WeatherRepository.searchCities(query)
                runOnUiThread {
                    if (found.isEmpty()) {
                        tvStatus.text = "Города не найдены. Проверьте название или интернет."
                    } else {
                        tvStatus.text = "Нажмите на нужный город из списка:"
                        for (city in found) {
                            val itemBtn = Button(this).apply {
                                text = "${city.cityName} (${city.timeZone})"
                                isAllCaps = false
                                setOnClickListener {
                                    etCityName.setText(city.cityName.substringBefore(",").trim())
                                    etLat.setText(city.lat.toString())
                                    etLon.setText(city.lon.toString())
                                    etTimezone.setText(city.timeZone)
                                    tvStatus.text = "Выбрано: ${city.cityName}"
                                }
                            }
                            llResults.addView(itemBtn)
                        }
                    }
                }
            }
        }

        btnSave.setOnClickListener {
            val city = etCityName.text.toString().trim().ifEmpty { "Томск" }
            val lat = etLat.text.toString().trim().toDoubleOrNull() ?: 56.4846
            val lon = etLon.text.toString().trim().toDoubleOrNull() ?: 84.9476
            val tz = etTimezone.text.toString().trim().ifEmpty { "Asia/Tomsk" }

            val config = WidgetCityConfig(city, lat, lon, tz)

            if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                WidgetPrefs.saveConfig(this, appWidgetId, config)
                val manager = AppWidgetManager.getInstance(this)
                WeatherWidgetProvider.updateAppWidget(this, manager, appWidgetId, showLoading = true)

                val resultValue = Intent().apply {
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                }
                setResult(RESULT_OK, resultValue)
                finish()
            } else {
                Toast.makeText(
                    this,
                    "Настройки проверены! Теперь добавьте виджет через рабочий стол.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }
}
