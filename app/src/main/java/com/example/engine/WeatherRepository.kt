package com.example.engine

import android.net.Uri
import android.util.Log
import com.example.model.WeatherInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

private const val TAG = "WeatherRepository"

/**
 * Fetches real live weather via the free, no-key Open-Meteo Geocoding & Forecast API.
 */
class WeatherRepository {

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    suspend fun fetchWeatherForCity(cityName: String): WeatherInfo? = withContext(Dispatchers.IO) {
        val cleanCity = cityName.trim().ifBlank { "Dhaka" }
        try {
            val geoUrl = "https://geocoding-api.open-meteo.com/v1/search?name=${Uri.encode(cleanCity)}&count=1&language=en&format=json"
            val geoReq = Request.Builder().url(geoUrl).build()
            val geoJson = client.newCall(geoReq).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                JSONObject(resp.body?.string().orEmpty())
            }
            val results = geoJson.optJSONArray("results") ?: return@withContext null
            if (results.length() == 0) return@withContext null

            val place = results.getJSONObject(0)
            val lat = place.getDouble("latitude")
            val lon = place.getDouble("longitude")
            val resolvedName = place.optString("name", cleanCity)

            val weatherUrl =
                "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                    "&current=temperature_2m,relative_humidity_2m,weather_code&timezone=auto"
            val weatherReq = Request.Builder().url(weatherUrl).build()
            val weatherJson = client.newCall(weatherReq).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                JSONObject(resp.body?.string().orEmpty())
            }
            val current = weatherJson.optJSONObject("current") ?: return@withContext null
            val tempC = current.optDouble("temperature_2m", Double.NaN)
            if (tempC.isNaN()) return@withContext null

            val humidity = current.optInt("relative_humidity_2m", -1)
            val code = current.optInt("weather_code", -1)
            WeatherInfo(
                city = resolvedName,
                temperatureC = tempC.roundToInt(),
                humidityPercent = humidity,
                conditionLabel = mapWmoCodeToBengali(code),
                weatherCode = code
            )
        } catch (e: Exception) {
            Log.e(TAG, "Weather fetch failed for city=$cleanCity", e)
            null
        }
    }

    private fun mapWmoCodeToBengali(code: Int): String = when (code) {
        0 -> "পরিষ্কার"
        1, 2 -> "হালকা মেঘ"
        3 -> "মেঘলা"
        45, 48 -> "কুয়াশা"
        51, 53, 55, 56, 57 -> "গুঁড়ি বৃষ্টি"
        61, 63, 65, 66, 67, 80, 81, 82 -> "বৃষ্টি"
        71, 73, 75, 77, 85, 86 -> "তুষারপাত"
        95, 96, 99 -> "বজ্রবৃষ্টি"
        else -> "স্বাভাবিক"
    }
}
