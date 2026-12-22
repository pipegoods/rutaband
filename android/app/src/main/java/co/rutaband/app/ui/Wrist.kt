package co.rutaband.app.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import co.rutaband.app.R
import co.rutaband.app.screen.ScreenRenderer

private val Strap = Color(0xFF26282B)
private val Metal = Color(0xFF8B9096)
private const val RATIO = ScreenRenderer.LONG / ScreenRenderer.SHORT.toFloat()

/** La pulsera puesta, con la correa de lado a lado de la pantalla. */
@Composable
fun Wrist(image: Bitmap?, landscape: Boolean, modifier: Modifier = Modifier, portraitHeight: Dp = 330.dp) {
    Box(modifier.fillMaxWidth().then(if (landscape) Modifier else Modifier.height(portraitHeight)), Alignment.Center) {
        if (landscape) Box(Modifier.fillMaxWidth().height(104.dp).background(Strap))
        else Box(Modifier.fillMaxHeight().width(portraitHeight / RATIO * 0.7f).background(Strap))
        val shape = if (landscape) Modifier.padding(horizontal = 24.dp).widthIn(max = 420.dp).fillMaxWidth().aspectRatio(RATIO)
        else Modifier.padding(vertical = 14.dp).fillMaxHeight().aspectRatio(1 / RATIO, matchHeightConstraintsFirst = true)
        Box(shape.clip(CircleShape).background(Metal).border(1.dp, Color(0xFFB9BDC2), CircleShape).padding(7.dp)) {
            Box(Modifier.fillMaxSize().clip(CircleShape).background(Color.Black)) {
                if (image != null) Image(image.asImageBitmap(), stringResource(R.string.wrist_description), Modifier.fillMaxSize())
            }
        }
    }
}
