package com.cardashboard.tablet

import android.content.Context
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

data class WeatherSnapshot(
    val temperatureC: Double,
    val weatherCode: Int,
    val windKmh: Double,
    val humidity: Int?,
    val fetchedAtMs: Long,
    val fromCache: Boolean
)

class WeatherClient(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun loadCached(): WeatherSnapshot? {
        val raw = prefs.getString(KEY_JSON, null) ?: return null
        return parse(raw, prefs.getLong(KEY_TIME, 0L), fromCache = true)
    }

    fun fetch(lat: Double, lon: Double): WeatherSnapshot {
        val url = URL(
            String.format(
                Locale.US,
                "https://api.open-meteo.com/v1/forecast?latitude=%.5f&longitude=%.5f" +
                    "&current=temperature_2m,relative_humidity_2m,weather_code,wind_speed_10m" +
                    "&timezone=auto",
                lat,
                lon
            )
        )
        val conn = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000
            readTimeout = 8000
            requestMethod = "GET"
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "CarDashboard/0.1 (tablet; Open-Meteo)")
        }
        try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = BufferedReader(InputStreamReader(stream)).use { it.readText() }
            if (code !in 200..299) {
                throw IllegalStateException("Open-Meteo HTTP $code")
            }
            val now = System.currentTimeMillis()
            prefs.edit().putString(KEY_JSON, body).putLong(KEY_TIME, now).apply()
            return parse(body, now, fromCache = false)
                ?: throw IllegalStateException("Open-Meteo response missing current weather")
        } finally {
            conn.disconnect()
        }
    }

    private fun parse(raw: String, fetchedAtMs: Long, fromCache: Boolean): WeatherSnapshot? {
        return try {
            val current = JSONObject(raw).getJSONObject("current")
            WeatherSnapshot(
                temperatureC = current.getDouble("temperature_2m"),
                weatherCode = current.getInt("weather_code"),
                windKmh = current.optDouble("wind_speed_10m", Double.NaN),
                humidity = if (current.has("relative_humidity_2m")) current.getInt("relative_humidity_2m") else null,
                fetchedAtMs = fetchedAtMs,
                fromCache = fromCache
            )
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private const val PREFS = "weather_cache"
        private const val KEY_JSON = "json"
        private const val KEY_TIME = "time"
    }
}
