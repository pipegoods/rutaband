package co.rutaband.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import co.rutaband.app.R
import co.rutaband.app.mifitness.MiFitness.OneTouch

class SetupActions(val bluetooth: () -> Unit, val maps: () -> Unit, val key: () -> Unit, val location: () -> Unit,
                   val notifications: () -> Unit, val oneTouch: () -> Unit, val back: () -> Unit)

@Composable
fun SetupScreen(status: Status, keyMessage: Int?, actions: SetupActions) {
    Column(Modifier.fillMaxSize()) {
        TopBar(R.string.setup, actions.back)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 32.dp)) {
            Text(
                if (status.missing == 0) stringResource(R.string.setup_done)
                else pluralStringResource(R.plurals.missing_steps, status.missing, status.missing),
                Modifier.padding(top = 12.dp, bottom = 12.dp).semantics { heading(); liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.headlineLarge)
            Step(R.string.step_bluetooth, R.string.step_bluetooth_text, status.bluetooth, R.string.allow, actions.bluetooth)
            Step(R.string.step_maps, R.string.step_maps_text, status.maps, R.string.allow, actions.maps)
            Step(R.string.step_key, keyMessage ?: R.string.step_key_text, status.key, R.string.choose, actions.key, R.string.change)
            Section(R.string.optional)
            Step(R.string.step_location, R.string.step_location_text, status.location, R.string.allow, actions.location)
            Step(R.string.step_notifications, R.string.step_notifications_text, status.notifications, R.string.allow, actions.notifications)
            if (status.miFitness) Step(R.string.step_one_touch, when (status.oneTouch) {
                OneTouch.MISSING -> R.string.one_touch_missing
                OneTouch.STOPPED -> R.string.one_touch_stopped
                OneTouch.NOT_ALLOWED -> R.string.one_touch_not_allowed
                OneTouch.READY -> R.string.one_touch_ready
            }, status.oneTouch == OneTouch.READY, when (status.oneTouch) {
                OneTouch.MISSING -> R.string.install
                OneTouch.STOPPED -> R.string.activate
                else -> R.string.allow
            }, actions.oneTouch)
        }
    }
}

@Composable
private fun Step(title: Int, text: Int, done: Boolean, label: Int, action: () -> Unit, redo: Int? = null) {
    Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 16.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.bodyLarge)
            Text(stringResource(text), Modifier.padding(top = 3.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
        if (done && redo != null) TextButton(action) { Text(stringResource(redo), style = MaterialTheme.typography.labelLarge) }
        if (done) Icon(painterResource(R.drawable.ic_done), stringResource(R.string.done), Modifier.size(30.dp), Connected)
        else Button(action, Modifier.heightIn(min = 48.dp)) { Text(stringResource(label), style = MaterialTheme.typography.labelLarge) }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}
