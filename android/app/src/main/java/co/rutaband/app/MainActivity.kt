package co.rutaband.app

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import co.rutaband.app.mifitness.MiFitness.OneTouch
import co.rutaband.app.screen.Sample
import co.rutaband.app.ui.CustomizeScreen
import co.rutaband.app.ui.HomeActions
import co.rutaband.app.ui.HomeScreen
import co.rutaband.app.ui.RutaBandTheme
import co.rutaband.app.ui.SetupActions
import co.rutaband.app.ui.SetupScreen
import co.rutaband.app.ui.Status
import co.rutaband.app.ui.homeStage
import co.rutaband.band.BandKeyStore
import co.rutaband.band.MiFitnessLog
import co.rutaband.navigation.MapsListener
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private enum class Page { HOME, SETUP, CUSTOMIZE }

    private val sample = lazy { Sample(this) }
    private var status by mutableStateOf<Status?>(null)
    private var keyMessage by mutableStateOf<Int?>(null)
    private var waiting: Job? = null
    private val askPermissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        // Tras dos negativas Android ya no pregunta: solo queda la página de ajustes.
        if (granted.isNotEmpty() && granted.values.none { it } && granted.keys.none(::shouldShowRequestPermissionRationale))
            open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
    }
    private val chooseLog = registerForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(::importKey) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        status = Status.read(this)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (true) {
                    status = Status.read(this@MainActivity).also { if (it.holdsBand) RouteOffer(this@MainActivity).hideReturn() }
                    delay(1_000)
                }
            }
        }
        setContent { RutaBandTheme { Surface(Modifier.fillMaxSize()) { Box(Modifier.safeDrawingPadding()) { Pages() } } } }
    }

    override fun onResume() {
        super.onResume()
        waiting?.cancel()
    }

    override fun onStart() {
        super.onStart()
        rutaBand.visible = true
    }

    override fun onStop() {
        rutaBand.visible = false
        super.onStop()
    }

    override fun onDestroy() {
        if (sample.isInitialized()) sample.value.close()
        super.onDestroy()
    }

    @Composable
    private fun Pages() {
        var page by rememberSaveable { mutableStateOf(Page.HOME) }
        val status = status ?: return
        val settings by rutaBand.settings.current.collectAsState()
        val example by produceState<Pair<Bitmap, Boolean>?>(null, settings) {
            value = sample.value.render(settings) to settings.orientation.landscape
        }
        BackHandler(page != Page.HOME) { page = Page.HOME }
        when (page) {
            Page.HOME -> Home(status, example?.first?.takeIf { example?.second == settings.orientation.landscape }, settings.orientation.landscape,
                setUp = { page = Page.SETUP }, customize = { page = Page.CUSTOMIZE })
            Page.CUSTOMIZE -> CustomizeScreen(settings, example?.first?.takeIf { example?.second == settings.orientation.landscape },
                rutaBand.settings::save, setUp = { page = Page.SETUP }, back = { page = Page.HOME })
            Page.SETUP -> SetupScreen(status, keyMessage, remember { SetupActions(
                bluetooth = { askPermissions.launch(arrayOf(Manifest.permission.BLUETOOTH_CONNECT)) },
                maps = ::openMapsAccess,
                key = { chooseLog.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) },
                location = { askPermissions.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) },
                notifications = { askPermissions.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS)) },
                oneTouch = { rutaBand.miFitness.run { if (oneTouch == OneTouch.NOT_ALLOWED) askOneTouch() else open(oneTouchSetup()) } },
                back = { page = Page.HOME },
            ) })
        }
    }

    @Composable
    private fun Home(status: Status, example: Bitmap?, landscape: Boolean, setUp: () -> Unit, customize: () -> Unit) {
        val state by NavigationService.state.collectAsState()
        val live by NavigationService.image.collectAsState()
        val rideEnded by NavigationService.rideEnded.collectAsState()
        val maneuver by MapsListener.current.collectAsState()
        val stage = homeStage(status.missing, state, status.holdsBand, status.oneTouch == OneTouch.READY, rideEnded, status.miFitness)
        LaunchedEffect(state) { this@MainActivity.status = Status.read(this@MainActivity) }
        HomeScreen(stage, status, state != null, state?.let { NavigationService.describe(this, it) }.orEmpty(), maneuver != null,
            live, example, live?.let { it.width > it.height } ?: landscape, HomeActions(
                setUp = setUp,
                customize = customize,
                release = { start(); changePermission(allowed = false) },
                start = ::start,
                stop = { startService(NavigationService.stopIntent(this)) },
                giveBack = ::giveBack,
            ))
    }

    private fun start() {
        startForegroundService(Intent(this, NavigationService::class.java))
    }

    private fun giveBack() {
        val miFitness = rutaBand.miFitness
        rutaBand.scope.launch { if (!miFitness.setBluetooth(true)) changePermission(allowed = true) }
    }

    /** Abre los ajustes de Mi Fitness y regresa a RutaBand apenas la persona hace el cambio. */
    private fun changePermission(allowed: Boolean) {
        val miFitness = rutaBand.miFitness
        open(miFitness.settings())
        waiting = lifecycleScope.launch {
            while (miFitness.holdsBand != allowed) delay(300)
            startActivity(Intent(this@MainActivity, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        }
    }

    private fun openMapsAccess() = open(Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
        .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, ComponentName(this, MapsListener::class.java).flattenToString()))

    private fun open(intent: Intent) {
        try { startActivity(intent) } catch (_: ActivityNotFoundException) { }
    }

    private fun importKey(uri: Uri) {
        keyMessage = R.string.key_reading
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { contentResolver.openInputStream(uri)!!.use(MiFitnessLog::read) }.getOrNull() }
            keyMessage = when (result) {
                is MiFitnessLog.Result.Found -> { BandKeyStore(this@MainActivity).save(result.key); R.string.key_saved }
                MiFitnessLog.Result.Several -> R.string.key_several
                MiFitnessLog.Result.None -> R.string.key_none
                null -> R.string.key_unreadable
            }
        }
    }
}
