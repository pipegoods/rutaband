package co.rutaband.app

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import co.rutaband.app.map.MapRenderer
import co.rutaband.app.map.Position
import co.rutaband.app.screen.Orientation
import co.rutaband.app.screen.Screen
import co.rutaband.app.screen.ScreenRenderer
import co.rutaband.band.BandKeyStore
import co.rutaband.navigation.Maneuver
import co.rutaband.navigation.MapsListener
import co.rutaband.navigation.MapsText
import co.rutaband.roads.AlertKind
import co.rutaband.roads.RoadAlert
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.File

/** Pone en marcha la navegación y muestra un ejemplo de cómo se verá en la pulsera. */
class MainActivity : Activity() {
    private val scope = MainScope()
    private val preferences by lazy { Preferences(this) }
    private val map by lazy { MapRenderer(this) }
    private lateinit var status: TextView
    private lateinit var toggle: Button
    private lateinit var allowMaps: Button
    private lateinit var preview: ImageView
    private var previewJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        importDebugKey()
        status = label(22f)
        toggle = button(R.string.start) { toggle() }
        allowMaps = button(R.string.allow_maps) { openMapsAccess() }
        preview = ImageView(this).apply { adjustViewBounds = true }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundColor(Color.rgb(24, 26, 30))
            setPadding(48, 160, 48, 180)
            addView(status)
            addView(allowMaps)
            addView(button(R.string.mi_fitness) { openMiFitness() })
            addView(toggle)
            addView(button(R.string.rotate) { rotate() })
            addView(preview, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f).apply { setMargins(0, 32, 0, 16) })
            addView(label(12f).apply { setText(R.string.map_credit) })
        })
        scope.launch { NavigationService.state.collect { refresh() } }
        showPreview()
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    override fun onDestroy() {
        map.close()
        scope.cancel()
        super.onDestroy()
    }

    private fun refresh() {
        val state = NavigationService.state.value
        val canRead = canReadMaps()
        allowMaps.visibility = if (canRead) View.GONE else View.VISIBLE
        toggle.setText(if (state == null) R.string.start else R.string.stop)
        status.text = if (state == null && !canRead) getString(R.string.maps_missing) else NavigationService.describe(this, state)
    }

    private fun toggle() {
        if (NavigationService.state.value != null) {
            startService(NavigationService.stopIntent(this))
            return
        }
        val missing = PERMISSIONS.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isEmpty()) start() else requestPermissions(missing.toTypedArray(), 1)
    }

    // La ubicación y los avisos son opcionales; sin Bluetooth no hay pulsera.
    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) {
        if (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED) start()
    }

    private fun start() {
        startForegroundService(Intent(this, NavigationService::class.java))
    }

    private fun canReadMaps() = getSystemService(NotificationManager::class.java)
        .isNotificationListenerAccessGranted(ComponentName(this, MapsListener::class.java))

    private fun openMapsAccess() = startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
        .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, ComponentName(this, MapsListener::class.java).flattenToString()))

    private fun openMiFitness() = startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:com.xiaomi.wearable")))

    private fun rotate() {
        val all = Orientation.entries
        preferences.orientation = all[(preferences.orientation.ordinal + 1) % all.size]
        showPreview()
    }

    /** Ejemplo fijo en el centro de Cali, dibujado con el mismo código que usa la pulsera. */
    private fun showPreview() {
        previewJob?.cancel()
        previewJob = scope.launch {
            val orientation = preferences.orientation
            val (width, height) = orientation.mapSize(guided = true)
            val screen = Screen(sampleManeuver(), map.render(SAMPLE_POSITION, width, height), SAMPLE_POSITION.speedKmh,
                NavigationService.clock(), limit = 30, alert = RoadAlert(AlertKind.CAMERA, 180, 30, 0))
            val image = ScreenRenderer().render(screen, orientation)
            preview.setImageBitmap(if (orientation.landscape) upright(image, orientation) else image)
            if (BuildConfig.DEBUG) File(cacheDir, "screen.png").writeBytes(ScreenRenderer.png(image))
        }
    }

    private fun upright(image: Bitmap, orientation: Orientation): Bitmap {
        val matrix = Matrix().apply { postRotate(-orientation.degrees.toFloat()) }
        return Bitmap.createBitmap(image, 0, 0, image.width, image.height, matrix, true)
    }

    private fun sampleManeuver(): Maneuver {
        val icon = Bitmap.createBitmap(180, 180, Bitmap.Config.ARGB_8888)
        getDrawable(R.drawable.ic_turn)!!.apply { setBounds(0, 0, 180, 180) }.draw(Canvas(icon))
        return Maneuver(MapsText("120", "m", "Cl. 5", "4,2 km · 8:55 pm"), icon)
    }

    /** Solo en depuración: recoge la clave copiada con `adb run-as`, la cifra y borra el archivo. */
    private fun importDebugKey() {
        if (!BuildConfig.DEBUG) return
        val file = File(filesDir, "band-key.txt").takeIf(File::exists) ?: return
        BandKeyStore(this).save(file.readText())
        file.delete()
    }

    private fun label(size: Float) = TextView(this).apply {
        textSize = size
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
    }

    private fun button(label: Int, action: () -> Unit) = Button(this).apply {
        setText(label)
        setOnClickListener { action() }
    }

    private companion object {
        val PERMISSIONS = listOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.POST_NOTIFICATIONS)
        val SAMPLE_POSITION = Position(3.4516, -76.5320, 30f, 38)
    }
}
