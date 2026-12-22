package co.rutaband.app

import android.content.Context
import co.rutaband.app.screen.Orientation

class Preferences(context: Context) {
    private val store = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var orientation: Orientation
        get() = Orientation.entries.find { it.name == store.getString("orientation", null) } ?: Orientation.LEFT_ARM
        set(value) = store.edit().putString("orientation", value.name).apply()
}
