package co.rutaband.app.settings

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Guarda la personalización. Un valor que esta versión no conoce vuelve al inicial. */
class SettingsStore(context: Context) {
    private val store = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val mutableCurrent = MutableStateFlow(read())
    val current = mutableCurrent.asStateFlow()

    fun save(settings: Settings) {
        store.edit()
            .putString("orientation", settings.orientation.name)
            .putString("accent", settings.accent.name)
            .putString("layout", settings.layout.name)
            .putString("zoom", settings.zoom.name)
            .putBoolean("speed", settings.speed)
            .putBoolean("limit", settings.limit)
            .putBoolean("clock", settings.clock)
            .putBoolean("arrival", settings.arrival)
            .putBoolean("streets", settings.streets)
            .putString("camera", settings.camera.name)
            .putString("bump", settings.bump.name)
            .putString("rail", settings.rail.name)
            .putString("turn", settings.turn.name)
            .apply()
        mutableCurrent.value = settings
    }

    private fun read(): Settings {
        val initial = Settings()
        return Settings(
            orientation = store.enum("orientation", initial.orientation),
            accent = store.enum("accent", initial.accent),
            layout = store.enum("layout", initial.layout),
            zoom = store.enum("zoom", initial.zoom),
            speed = store.getBoolean("speed", initial.speed),
            limit = store.getBoolean("limit", initial.limit),
            clock = store.getBoolean("clock", initial.clock),
            arrival = store.getBoolean("arrival", initial.arrival),
            streets = store.getBoolean("streets", initial.streets),
            camera = store.enum("camera", initial.camera),
            bump = store.enum("bump", initial.bump),
            rail = store.enum("rail", initial.rail),
            turn = store.enum("turn", initial.turn),
        )
    }

    private inline fun <reified T : Enum<T>> SharedPreferences.enum(key: String, initial: T): T =
        enumValues<T>().find { it.name == getString(key, null) } ?: initial
}
