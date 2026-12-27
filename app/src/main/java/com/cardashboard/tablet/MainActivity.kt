package com.cardashboard.tablet

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

class MainActivity : Activity(), LocationListener {
    private val mainHandler = Handler(Looper.getMainLooper())
    private lateinit var locationManager: LocationManager
    private lateinit var weatherClient: WeatherClient
    private lateinit var musicControls: MusicControls

    private lateinit var speedView: TextView
    private lateinit var gpsStatusView: TextView
    private lateinit var gpsDetailView: TextView
    private lateinit var weatherTempView: TextView
    private lateinit var weatherDescView: TextView
    private lateinit var weatherExtraView: TextView
    private lateinit var musicTitleView: TextView
    private lateinit var musicArtistView: TextView
    private lateinit var musicAccessButton: Button
    private lateinit var mapView: MapView

    private var locationMarker: Marker? = null
    private var lastLocation: Location? = null
    private var lastWeatherFetchMs = 0L
    private var lastWeatherLat = Double.NaN
    private var lastWeatherLon = Double.NaN
    private var weatherInFlight = false
    private var followMap = true

    private val musicTicker = object : Runnable {
        override fun run() {
            refreshMusic()
            mainHandler.postDelayed(this, 2000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemUi()

        val prefs = getSharedPreferences("osmdroid", MODE_PRIVATE)
        Configuration.getInstance().load(this, prefs)
        Configuration.getInstance().userAgentValue = packageName
        val osmBase = File(cacheDir, "osmdroid")
        Configuration.getInstance().osmdroidBasePath = osmBase
        Configuration.getInstance().osmdroidTileCache = File(osmBase, "tiles")
        Configuration.getInstance().tileFileSystemCacheMaxBytes = 24L * 1024L * 1024L
        Configuration.getInstance().tileFileSystemCacheTrimBytes = 16L * 1024L * 1024L

        setContentView(R.layout.activity_main)

        locationManager = getSystemService(LOCATION_SERVICE) as LocationManager
        weatherClient = WeatherClient(this)
        musicControls = MusicControls(this)

        speedView = findViewById(R.id.speed)
        gpsStatusView = findViewById(R.id.gps_status)
        gpsDetailView = findViewById(R.id.gps_detail)
        weatherTempView = findViewById(R.id.weather_temp)
        weatherDescView = findViewById(R.id.weather_desc)
        weatherExtraView = findViewById(R.id.weather_extra)
        musicTitleView = findViewById(R.id.music_title)
        musicArtistView = findViewById(R.id.music_artist)
        musicAccessButton = findViewById(R.id.music_access)
        mapView = findViewById(R.id.map)

        setupMap()
        bindButtons()
        showCachedWeather()

        if (!hasLocationPermission()) {
            requestLocationPermission()
            gpsStatusView.setText(R.string.location_needed)
        }
    }

    override fun onResume() {
        super.onResume()
        hideSystemUi()
        mapView.onResume()
        startLocationUpdates()
        ListenerBus.callback = { mainHandler.post { refreshMusic() } }
        refreshMusic()
        mainHandler.removeCallbacks(musicTicker)
        mainHandler.post(musicTicker)
    }

    override fun onPause() {
        mainHandler.removeCallbacks(musicTicker)
        ListenerBus.callback = null
        stopLocationUpdates()
        mapView.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        mapView.onDetach()
        super.onDestroy()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemUi()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_LOCATION) {
            if (hasLocationPermission()) {
                startLocationUpdates()
            } else {
                gpsStatusView.setText(R.string.location_needed)
            }
        }
    }

    override fun onLocationChanged(location: Location) {
        val previous = lastLocation
        if (previous != null && previous.provider == LocationManager.GPS_PROVIDER &&
            location.provider != LocationManager.GPS_PROVIDER &&
            location.time - previous.time < 8000L
        ) {
            return
        }
        lastLocation = location
        updateSpeed(location)
        updateGpsLabels(location)
        updateMap(location)
        maybeFetchWeather(location)
    }

    @Deprecated("Deprecated in Java")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit

    override fun onProviderEnabled(provider: String) {
        gpsStatusView.text = "Waiting for $provider"
    }

    override fun onProviderDisabled(provider: String) {
        if (lastLocation == null) {
            gpsStatusView.text = "$provider disabled"
        }
    }

    private fun setupMap() {
        mapView.setTileSource(TileSourceFactory.MAPNIK)
        mapView.setMultiTouchControls(true)
        mapView.minZoomLevel = 3.0
        mapView.maxZoomLevel = 19.0
        mapView.controller.setZoom(15.0)
        mapView.controller.setCenter(GeoPoint(20.0, 0.0))
        mapView.setOnTouchListener { _, _ ->
            followMap = false
            false
        }
        val marker = Marker(mapView)
        marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
        marker.title = "Current location"
        locationMarker = marker
    }

    private fun bindButtons() {
        findViewById<Button>(R.id.navigate).setOnClickListener { openNavigation() }
        findViewById<Button>(R.id.music_prev).setOnClickListener {
            musicControls.previous()
            mainHandler.postDelayed({ refreshMusic() }, 400L)
        }
        findViewById<Button>(R.id.music_play).setOnClickListener {
            musicControls.playPause()
            mainHandler.postDelayed({ refreshMusic() }, 400L)
        }
        findViewById<Button>(R.id.music_next).setOnClickListener {
            musicControls.next()
            mainHandler.postDelayed({ refreshMusic() }, 400L)
        }
        musicAccessButton.setOnClickListener {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
    }

    private fun hideSystemUi() {
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                or View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            )
    }

    private fun hasLocationPermission(): Boolean {
        val fine = checkSelfPermissionCompat(Manifest.permission.ACCESS_FINE_LOCATION)
        val coarse = checkSelfPermissionCompat(Manifest.permission.ACCESS_COARSE_LOCATION)
        return fine || coarse
    }

    private fun checkSelfPermissionCompat(permission: String): Boolean {
        return if (Build.VERSION.SDK_INT >= 23) {
            checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
        } else {
            packageManager.checkPermission(permission, packageName) == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun requestLocationPermission() {
        if (Build.VERSION.SDK_INT >= 23) {
            requestPermissions(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                ),
                REQ_LOCATION
            )
        }
    }

    private fun startLocationUpdates() {
        if (!hasLocationPermission()) return
        try {
            val providers = listOf(
                LocationManager.GPS_PROVIDER,
                LocationManager.NETWORK_PROVIDER,
                LocationManager.PASSIVE_PROVIDER
            )
            var requested = false
            for (provider in providers) {
                try {
                    val enabled = provider == LocationManager.PASSIVE_PROVIDER ||
                        locationManager.isProviderEnabled(provider)
                    if (enabled) {
                        locationManager.requestLocationUpdates(provider, 1000L, 0f, this)
                        requested = true
                        locationManager.getLastKnownLocation(provider)?.let { onLocationChanged(it) }
                    }
                } catch (_: IllegalArgumentException) {
                    // Provider missing on this tablet.
                }
            }
            if (!requested) {
                gpsStatusView.text = "Turn on location"
            }
        } catch (_: SecurityException) {
            gpsStatusView.setText(R.string.location_needed)
        } catch (_: IllegalArgumentException) {
            gpsStatusView.text = "No location provider"
        }
    }

    private fun stopLocationUpdates() {
        try {
            locationManager.removeUpdates(this)
        } catch (_: Exception) {
        }
    }

    private fun updateSpeed(location: Location) {
        val kmh = if (location.hasSpeed()) {
            (location.speed * 3.6f).coerceAtLeast(0f)
        } else {
            0f
        }
        speedView.text = kmh.roundToInt().toString()
    }

    private fun updateGpsLabels(location: Location) {
        val source = when (location.provider) {
            LocationManager.GPS_PROVIDER -> getString(R.string.gps_fix)
            LocationManager.NETWORK_PROVIDER -> getString(R.string.network_fix)
            else -> location.provider ?: "Location"
        }
        gpsStatusView.text = source
        val acc = if (location.hasAccuracy()) "±${location.accuracy.roundToInt()} m" else "accuracy n/a"
        gpsDetailView.text = String.format(
            Locale.US,
            "%.5f, %.5f  %s",
            location.latitude,
            location.longitude,
            acc
        )
    }

    private fun updateMap(location: Location) {
        val point = GeoPoint(location.latitude, location.longitude)
        val marker = locationMarker ?: return
        if (!mapView.overlays.contains(marker)) {
            mapView.overlays.add(marker)
        }
        marker.position = point
        if (followMap) {
            mapView.controller.setCenter(point)
            if (mapView.zoomLevelDouble < 14.0) {
                mapView.controller.setZoom(16.0)
            }
        }
        mapView.invalidate()
    }

    private fun maybeFetchWeather(location: Location) {
        val now = System.currentTimeMillis()
        val moved = lastWeatherLat.isNaN() ||
            distanceMeters(lastWeatherLat, lastWeatherLon, location.latitude, location.longitude) > 5000.0
        if (!moved && now - lastWeatherFetchMs < 15 * 60 * 1000L) return
        if (weatherInFlight) return
        weatherInFlight = true
        lastWeatherFetchMs = now
        lastWeatherLat = location.latitude
        lastWeatherLon = location.longitude
        Thread {
            try {
                val snapshot = weatherClient.fetch(location.latitude, location.longitude)
                mainHandler.post { showWeather(snapshot, offline = false) }
            } catch (_: Exception) {
                val cached = weatherClient.loadCached()
                mainHandler.post {
                    if (cached != null) {
                        showWeather(cached, offline = true)
                    } else {
                        weatherTempView.text = "--°"
                        weatherDescView.setText(R.string.weather_offline)
                        weatherExtraView.text = ""
                    }
                }
            } finally {
                weatherInFlight = false
            }
        }.start()
    }

    private fun showCachedWeather() {
        weatherClient.loadCached()?.let { showWeather(it, offline = true) }
    }

    private fun showWeather(snapshot: WeatherSnapshot, offline: Boolean) {
        weatherTempView.text = "${snapshot.temperatureC.roundToInt()}°"
        val desc = WmoWeather.describe(snapshot.weatherCode)
        weatherDescView.text = if (offline || snapshot.fromCache) "$desc · cached" else desc
        val wind = if (snapshot.windKmh.isNaN()) "" else "Wind ${snapshot.windKmh.roundToInt()} km/h"
        val humidity = snapshot.humidity?.let { "Humidity $it%" } ?: ""
        weatherExtraView.text = listOf(wind, humidity).filter { it.isNotEmpty() }.joinToString("  ·  ")
    }

    private fun refreshMusic() {
        val now = musicControls.readNowPlaying()
        if (!now.hasSessionAccess) {
            musicAccessButton.visibility = View.VISIBLE
            musicTitleView.text = if (now.playing) "Playing on this tablet" else getString(R.string.music_idle)
            musicArtistView.text = "Track info needs notification access"
        } else {
            musicAccessButton.visibility = View.GONE
            musicTitleView.text = now.title?.takeIf { it.isNotBlank() }
                ?: if (now.playing) "Playing" else getString(R.string.music_idle)
            musicArtistView.text = now.artist.orEmpty()
        }
        findViewById<Button>(R.id.music_play).text = if (now.playing) "Pause" else "Play"
    }

    private fun openNavigation() {
        val location = lastLocation
        if (location == null) {
            Toast.makeText(this, "Need a location fix first", Toast.LENGTH_SHORT).show()
            followMap = true
            return
        }
        followMap = true
        mapView.controller.setCenter(GeoPoint(location.latitude, location.longitude))
        val uri = Uri.parse(
            String.format(
                Locale.US,
                "geo:%f,%f?q=%f,%f(Current location)",
                location.latitude,
                location.longitude,
                location.latitude,
                location.longitude
            )
        )
        val intent = Intent(Intent.ACTION_VIEW, uri)
        if (intent.resolveActivity(packageManager) != null) {
            startActivity(intent)
        } else {
            Toast.makeText(this, "No maps app installed", Toast.LENGTH_SHORT).show()
        }
    }

    private fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val result = FloatArray(1)
        Location.distanceBetween(lat1, lon1, lat2, lon2, result)
        return result[0].toDouble()
    }

    companion object {
        private const val REQ_LOCATION = 42
    }
}
