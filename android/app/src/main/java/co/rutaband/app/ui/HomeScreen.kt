package co.rutaband.app.ui

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import co.rutaband.app.R

class HomeActions(val setUp: () -> Unit, val customize: () -> Unit, val release: () -> Unit, val start: () -> Unit,
                  val stop: () -> Unit, val giveBack: () -> Unit)

@Composable
fun HomeScreen(stage: HomeStage, status: Status, running: Boolean, detail: String, guided: Boolean,
               live: Bitmap?, sample: Bitmap?, landscape: Boolean, actions: HomeActions) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Con letra muy grande el contenido crece y se puede desplazar.
        Column(Modifier.verticalScroll(rememberScrollState()).heightIn(min = maxHeight).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.SpaceBetween) {
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.logo), stringResource(R.string.app_name), Modifier.height(32.dp), Color.Unspecified)
                IconButton(actions.customize) { Icon(painterResource(R.drawable.ic_customize), stringResource(R.string.customize)) }
            }
            Column(Modifier.padding(vertical = 16.dp)) {
                Wrist(live ?: sample, landscape)
                Text(if (live == null) stringResource(R.string.example) else "", Modifier.fillMaxWidth().padding(top = 12.dp),
                    MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
            }
            Column(Modifier.padding(horizontal = 24.dp)) {
                Message(stage, status, detail, guided)
                Spacer(Modifier.height(28.dp))
                Buttons(stage, status, running, actions)
            }
        }
    }
}

@Composable
private fun Message(stage: HomeStage, status: Status, detail: String, guided: Boolean) {
    val title = when (stage) {
        HomeStage.SETUP -> pluralStringResource(R.plurals.missing_steps, status.missing, status.missing)
        HomeStage.BUSY -> stringResource(R.string.busy_title)
        HomeStage.READY -> stringResource(R.string.ready_title)
        HomeStage.CONNECTING -> stringResource(R.string.connecting_title)
        HomeStage.CONNECTED -> stringResource(R.string.state_ready)
        HomeStage.ERROR -> stringResource(R.string.error_title)
        HomeStage.RETURN -> stringResource(R.string.return_home_title)
    }
    val body = when (stage) {
        HomeStage.SETUP -> stringResource(R.string.setup_text)
        HomeStage.BUSY -> stringResource(R.string.busy_text)
        HomeStage.READY -> stringResource(R.string.ready_text)
        HomeStage.CONNECTED -> stringResource(if (guided) R.string.connected_route else R.string.connected_waiting)
        HomeStage.RETURN -> stringResource(R.string.return_text)
        HomeStage.CONNECTING, HomeStage.ERROR -> detail
    }
    Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (stage == HomeStage.CONNECTED) Box(Modifier.padding(end = 12.dp).size(18.dp).background(Connected, CircleShape))
            Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineLarge)
        }
        Text(body, Modifier.padding(top = 10.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun Buttons(stage: HomeStage, status: Status, running: Boolean, actions: HomeActions) {
    val released = status.miFitness && !status.holdsBand
    when (stage) {
        HomeStage.SETUP -> Main(R.string.continue_setup, actions.setUp)
        HomeStage.BUSY -> {
            Main(R.string.release, actions.release)
            if (running) Secondary(R.string.stop, actions.stop)
        }
        HomeStage.READY -> {
            Main(R.string.start, actions.start)
            if (released) Secondary(R.string.give_back, actions.giveBack)
        }
        HomeStage.RETURN -> {
            Main(R.string.give_back, actions.giveBack)
            Secondary(R.string.start_again, actions.start)
        }
        HomeStage.CONNECTING, HomeStage.CONNECTED, HomeStage.ERROR ->
            OutlinedButton(actions.stop, Modifier.fillMaxWidth().heightIn(min = 76.dp), border = BorderStroke(2.dp, Color.White)) {
                Text(stringResource(R.string.stop), color = Color.White, style = MaterialTheme.typography.titleLarge)
            }
    }
}

/** Alto a propósito: se toca con guantes. */
@Composable
private fun Main(label: Int, action: () -> Unit) = Button(action, Modifier.fillMaxWidth().heightIn(min = 76.dp)) {
    Text(stringResource(label), style = MaterialTheme.typography.titleLarge)
}

@Composable
private fun Secondary(label: Int, action: () -> Unit) =
    TextButton(action, Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 52.dp)) {
        Text(stringResource(label), style = MaterialTheme.typography.labelLarge)
    }
