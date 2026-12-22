package co.rutaband.app.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import co.rutaband.app.R

@Composable
fun TopBar(title: Int, back: () -> Unit) = Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 24.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
    IconButton(back) { Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back)) }
    Text(stringResource(title), Modifier.padding(start = 4.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
}

@Composable
fun Section(title: Int) = Text(stringResource(title), Modifier.padding(top = 30.dp, bottom = 12.dp).semantics { heading() },
    style = MaterialTheme.typography.titleMedium)
