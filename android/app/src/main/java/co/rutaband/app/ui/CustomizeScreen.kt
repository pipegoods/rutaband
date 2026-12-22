package co.rutaband.app.ui

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import co.rutaband.app.R
import co.rutaband.app.screen.Orientation
import co.rutaband.app.settings.Accent
import co.rutaband.app.settings.AlertMode
import co.rutaband.app.settings.Layout
import co.rutaband.app.settings.Settings
import co.rutaband.app.settings.Zoom
import co.rutaband.navigation.TurnBuzz

@Composable
fun CustomizeScreen(settings: Settings, sample: Bitmap?, change: (Settings) -> Unit, setUp: () -> Unit, back: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        TopBar(R.string.customize, back)
        Wrist(sample, settings.orientation.landscape, Modifier.padding(vertical = 12.dp), portraitHeight = 270.dp)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 32.dp)) {
            Section(R.string.wearing)
            Positions(settings.orientation) { change(settings.copy(orientation = it)) }
            Section(R.string.accent)
            Accents(settings.accent) { change(settings.copy(accent = it)) }
            Section(R.string.layout)
            Choice(Layout.entries, settings.layout, { when (it) {
                Layout.BOTH -> R.string.layout_both
                Layout.ARROW -> R.string.layout_arrow
                Layout.MAP -> R.string.layout_map
            } }) { change(settings.copy(layout = it)) }
            if (settings.layout != Layout.ARROW) {
                Section(R.string.zoom)
                Choice(Zoom.entries, settings.zoom, { when (it) {
                    Zoom.CLOSE -> R.string.zoom_close
                    Zoom.NORMAL -> R.string.normal
                    Zoom.FAR -> R.string.zoom_far
                } }) { change(settings.copy(zoom = it)) }
            }
            Section(R.string.visible)
            Toggle(R.string.show_speed, settings.speed) { change(settings.copy(speed = it)) }
            Toggle(R.string.show_limit, settings.limit) { change(settings.copy(limit = it)) }
            Toggle(R.string.show_clock, settings.clock) { change(settings.copy(clock = it)) }
            Toggle(R.string.show_arrival, settings.arrival) { change(settings.copy(arrival = it)) }
            if (settings.layout != Layout.ARROW) Toggle(R.string.show_streets, settings.streets) { change(settings.copy(streets = it)) }
            Section(R.string.alerts)
            Alert(R.string.cameras, settings.camera) { change(settings.copy(camera = it)) }
            Alert(R.string.bumps, settings.bump) { change(settings.copy(bump = it)) }
            Alert(R.string.rails, settings.rail) { change(settings.copy(rail = it)) }
            Section(R.string.turn_buzz)
            Choice(TurnBuzz.entries, settings.turn, { when (it) {
                TurnBuzz.OFF -> R.string.turn_off
                TurnBuzz.NORMAL -> R.string.normal
                TurnBuzz.EARLY -> R.string.turn_early
            } }) { change(settings.copy(turn = it)) }
            Text(stringResource(R.string.setup_link), Modifier.fillMaxWidth().padding(top = 24.dp).clickable(role = Role.Button, onClick = setUp)
                .padding(vertical = 18.dp), style = MaterialTheme.typography.labelLarge)
            Text(stringResource(R.string.map_credit), Modifier.padding(top = 8.dp), MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun Positions(selected: Orientation, pick: (Orientation) -> Unit) {
    Column(Modifier.selectableGroup(), Arrangement.spacedBy(10.dp)) {
        for (pair in Orientation.entries.chunked(2)) Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(10.dp)) {
            for (option in pair) {
                val (label, angle) = when (option) {
                    Orientation.LEFT_ARM -> R.string.left_arm to 0f
                    Orientation.RIGHT_ARM -> R.string.right_arm to 180f
                    Orientation.PORTRAIT -> R.string.portrait to -90f
                    Orientation.PORTRAIT_FLIPPED -> R.string.portrait_flipped to 90f
                }
                val on = option == selected
                val ink = if (on) Color.Black else Color.White
                Column(Modifier.weight(1f).fillMaxHeight().heightIn(min = 88.dp).clip(RoundedCornerShape(16.dp))
                    .background(if (on) Color.White else MaterialTheme.colorScheme.surfaceContainer)
                    .selectable(on, role = Role.RadioButton) { pick(option) }.padding(8.dp),
                    Arrangement.Center, Alignment.CenterHorizontally) {
                    Icon(painterResource(R.drawable.ic_position), null, Modifier.size(40.dp).rotate(angle), ink)
                    Text(stringResource(label), color = ink, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun Accents(selected: Accent, pick: (Accent) -> Unit) {
    // Con letra grande los nombres no caben en una sola fila.
    val columns = if (LocalDensity.current.fontScale > 1.1f) 3 else Accent.entries.size
    Column(Modifier.selectableGroup()) {
        for (row in Accent.entries.chunked(columns)) Row(Modifier.fillMaxWidth()) {
            for (option in row) {
                val on = option == selected
                Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).selectable(on, role = Role.RadioButton) { pick(option) }
                    .padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(56.dp).border(if (on) 3.dp else 0.dp, if (on) Color.White else Color.Transparent, CircleShape)
                        .padding(6.dp).background(Color(option.argb), CircleShape))
                    Text(stringResource(when (option) {
                        Accent.GREEN -> R.string.green
                        Accent.WHITE -> R.string.white
                        Accent.YELLOW -> R.string.yellow
                        Accent.CYAN -> R.string.cyan
                        Accent.ORANGE -> R.string.orange
                    }), Modifier.padding(top = 4.dp), maxLines = 1, fontWeight = if (on) FontWeight.ExtraBold else FontWeight.Normal,
                        style = MaterialTheme.typography.bodyMedium)
                }
            }
            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun <T> Choice(options: List<T>, selected: T, label: (T) -> Int, pick: (T) -> Unit) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).clip(RoundedCornerShape(26.dp))
        .border(1.5.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(26.dp)).selectableGroup()) {
        for (option in options) {
            val on = option == selected
            Box(Modifier.weight(1f).fillMaxHeight().heightIn(min = 52.dp).background(if (on) Color.White else Color.Transparent)
                .selectable(on, role = Role.RadioButton) { pick(option) }.padding(6.dp), Alignment.Center) {
                Text(stringResource(label(option)), color = if (on) Color.Black else Color.White, textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun Toggle(label: Int, on: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = change).heightIn(min = 60.dp),
        Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text(stringResource(label), Modifier.weight(1f).padding(end = 16.dp), style = MaterialTheme.typography.bodyLarge)
        Switch(on, onCheckedChange = null)
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun Alert(label: Int, mode: AlertMode, change: (AlertMode) -> Unit) {
    var open by remember { mutableStateOf(false) }
    fun text(mode: AlertMode) = when (mode) {
        AlertMode.BUZZ -> R.string.alert_buzz
        AlertMode.SHOW -> R.string.alert_show
        AlertMode.HIDE -> R.string.alert_hide
    }
    Row(Modifier.fillMaxWidth().clickable(role = Role.DropdownList) { open = true }.heightIn(min = 60.dp),
        Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text(stringResource(label), Modifier.weight(1f).padding(end = 16.dp), style = MaterialTheme.typography.bodyLarge)
        Box {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(text(mode)), style = MaterialTheme.typography.labelLarge)
                Icon(painterResource(R.drawable.ic_expand), null, Modifier.padding(start = 4.dp).size(24.dp))
            }
            DropdownMenu(open, { open = false }) {
                for (option in AlertMode.entries) DropdownMenuItem({ Text(stringResource(text(option)), style = MaterialTheme.typography.bodyLarge) },
                    onClick = { open = false; change(option) })
            }
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}
