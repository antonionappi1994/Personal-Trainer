package app.lampo

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.LibraryBooks
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.lampo.parser.ParseError
import app.lampo.ui.components.parseErrorMessage
import app.lampo.ui.library.ImportDialog
import app.lampo.ui.library.LibraryEvent
import app.lampo.ui.library.LibraryScreen
import app.lampo.ui.library.LibraryViewModel
import app.lampo.ui.onboarding.OnboardingScreen
import app.lampo.ui.pro.PaywallScreen
import app.lampo.ui.progress.ProgressScreen
import app.lampo.ui.progress.TestScreen
import app.lampo.ui.reader.ReaderScreen
import app.lampo.ui.reader.VolumeKeys
import app.lampo.ui.settings.LicensesScreen
import app.lampo.ui.settings.PrivacyScreen
import app.lampo.ui.settings.SettingsScreen
import app.lampo.ui.theme.LampoTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Contenuto ricevuto da un'altra app, in attesa di importazione. */
sealed interface Incoming {
    data class File(val uri: Uri) : Incoming
    data class Url(val url: String) : Incoming
    data class Text(val text: String, val title: String?) : Incoming

    companion object {
        private val URL = Regex("""https?://\S+""")

        /** Interpreta il testo condiviso: un link (anche dentro un breve testo) diventa un articolo. */
        fun fromSharedText(text: String, subject: String?): Incoming? {
            val t = text.trim()
            if (t.isEmpty()) return null
            val link = URL.find(t)?.value?.trimEnd('.', ',', ')', ']', '>', '"', '\'')
            return if (link != null && t.length - link.length < 200) Url(link) else Text(t, subject?.takeIf { it.isNotBlank() })
        }
    }
}

class MainActivity : ComponentActivity() {
    private val incoming = MutableStateFlow<Incoming?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        (application as LampoApplication).pro.start()
        if (savedInstanceState == null) handleIntent(intent)
        setContent { AppRoot(incoming) { incoming.value = null } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            if (VolumeKeys.handler?.invoke(keyCode == KeyEvent.KEYCODE_VOLUME_UP) == true) return true
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun handleIntent(intent: Intent?) {
        intent ?: return
        incoming.value = when (intent.action) {
            Intent.ACTION_VIEW -> intent.data?.let { uri ->
                if (uri.scheme == "http" || uri.scheme == "https") Incoming.Url(uri.toString()) else Incoming.File(uri)
            }
            Intent.ACTION_SEND -> {
                val stream = if (Build.VERSION.SDK_INT >= 33) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                stream?.let { Incoming.File(it) }
                    ?: intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()?.let {
                        Incoming.fromSharedText(it, intent.getStringExtra(Intent.EXTRA_SUBJECT))
                    }
            }
            Intent.ACTION_PROCESS_TEXT -> intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()
                ?.takeIf { it.isNotBlank() }?.let { Incoming.Text(it, null) }
            else -> null
        } ?: incoming.value
    }
}

object Routes {
    const val LIBRARY = "library"
    const val PROGRESS = "progress"
    const val SETTINGS = "settings"
    const val READER = "reader/{bookId}"
    const val TEST = "test"
    const val PRO = "pro"
    const val PRIVACY = "privacy"
    const val LICENSES = "licenses"
    const val ONBOARDING = "onboarding"
    fun reader(id: String) = "reader/$id"
}

private class Tab(val route: String, val label: Int, val icon: ImageVector)

@Composable
private fun AppRoot(incoming: StateFlow<Incoming?>, onConsumed: () -> Unit) {
    val libraryVm: LibraryViewModel = viewModel()
    val app = libraryVm.getApplication<LampoApplication>()
    val settings by app.settings.settings.collectAsStateWithLifecycle()

    LampoTheme(settings.theme) {
        val nav = rememberNavController()
        val snackbar = remember { SnackbarHostState() }
        val importing by libraryVm.importing.collectAsStateWithLifecycle()
        val pending by incoming.collectAsStateWithLifecycle()
        var error by remember { mutableStateOf<ParseError?>(null) }
        var ocrNeedsPro by remember { mutableStateOf(false) }
        val startDestination = remember { if (settings.onboardingDone) Routes.LIBRARY else Routes.ONBOARDING }
        val fullMsg = stringResource(R.string.library_full)
        val proAction = stringResource(R.string.pro_short)

        LaunchedEffect(pending) {
            when (val p = pending) {
                is Incoming.File -> libraryVm.importUri(p.uri)
                is Incoming.Url -> libraryVm.importUrl(p.url)
                is Incoming.Text -> libraryVm.importText(p.text, p.title)
                null -> return@LaunchedEffect
            }
            onConsumed()
        }
        LaunchedEffect(libraryVm) {
            libraryVm.events.collect { event ->
                when (event) {
                    is LibraryEvent.Open -> nav.navigate(Routes.reader(event.bookId)) {
                        popUpTo(Routes.LIBRARY)
                        launchSingleTop = true
                    }
                    is LibraryEvent.Error -> error = event.reason
                    LibraryEvent.OcrNeedsPro -> ocrNeedsPro = true
                    LibraryEvent.LibraryFull -> launch {
                        val r = snackbar.showSnackbar(fullMsg, actionLabel = proAction, duration = SnackbarDuration.Long)
                        if (r == SnackbarResult.ActionPerformed) nav.navigate(Routes.PRO)
                    }
                }
            }
        }

        val tabs = listOf(
            Tab(Routes.LIBRARY, R.string.tab_library, Icons.AutoMirrored.Rounded.LibraryBooks),
            Tab(Routes.PROGRESS, R.string.tab_progress, Icons.Rounded.Insights),
            Tab(Routes.SETTINGS, R.string.tab_settings, Icons.Rounded.Tune),
        )
        val bottomBar: @Composable () -> Unit = { BottomBar(nav, tabs) }

        NavHost(navController = nav, startDestination = startDestination) {
            composable(Routes.ONBOARDING) {
                OnboardingScreen(onDone = {
                    app.settings.update { it.copy(onboardingDone = true) }
                    nav.navigate(Routes.LIBRARY) { popUpTo(Routes.ONBOARDING) { inclusive = true } }
                })
            }
            composable(Routes.LIBRARY) {
                LibraryScreen(
                    viewModel = libraryVm,
                    snackbar = snackbar,
                    onOpen = { id -> nav.navigate(Routes.reader(id)) },
                    onPro = { nav.navigate(Routes.PRO) },
                    bottomBar = bottomBar,
                )
            }
            composable(Routes.PROGRESS) {
                ProgressScreen(onTest = { nav.navigate(Routes.TEST) }, onPro = { nav.navigate(Routes.PRO) }, bottomBar = bottomBar)
            }
            composable(Routes.SETTINGS) {
                SettingsScreen(
                    onPro = { nav.navigate(Routes.PRO) },
                    onPrivacy = { nav.navigate(Routes.PRIVACY) },
                    onLicenses = { nav.navigate(Routes.LICENSES) },
                    onHowItWorks = { nav.navigate(Routes.ONBOARDING) },
                    bottomBar = bottomBar,
                )
            }
            composable(Routes.READER, arguments = listOf(navArgument("bookId") { type = NavType.StringType })) {
                ReaderScreen(onBack = { nav.popBackStack() }, onPro = { nav.navigate(Routes.PRO) })
            }
            composable(Routes.TEST) { TestScreen(onBack = { nav.popBackStack() }) }
            composable(Routes.PRO) { PaywallScreen(onClose = { nav.popBackStack() }) }
            composable(Routes.PRIVACY) { PrivacyScreen(onBack = { nav.popBackStack() }) }
            composable(Routes.LICENSES) { LicensesScreen(onBack = { nav.popBackStack() }) }
        }

        importing?.let { ImportDialog(it, onCancel = libraryVm::cancelImport) }

        error?.let { reason ->
            AlertDialog(
                onDismissRequest = { error = null },
                title = { Text(stringResource(R.string.import_failed)) },
                text = { Text(parseErrorMessage(reason)) },
                confirmButton = { TextButton(onClick = { error = null }) { Text(stringResource(R.string.ok)) } },
            )
        }
        if (ocrNeedsPro) {
            AlertDialog(
                onDismissRequest = { ocrNeedsPro = false },
                title = { Text(stringResource(R.string.ocr_pro_title)) },
                text = { Text(stringResource(R.string.ocr_pro_body)) },
                confirmButton = {
                    TextButton(onClick = { ocrNeedsPro = false; nav.navigate(Routes.PRO) }) { Text(stringResource(R.string.pro_discover)) }
                },
                dismissButton = { TextButton(onClick = { ocrNeedsPro = false }) { Text(stringResource(R.string.cancel)) } },
            )
        }
    }
}

@Composable
private fun BottomBar(nav: NavHostController, tabs: List<Tab>) {
    val entry by nav.currentBackStackEntryAsState()
    val current = entry?.destination?.route
    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
        tabs.forEach { tab ->
            NavigationBarItem(
                selected = current == tab.route,
                onClick = {
                    if (current != tab.route) nav.navigate(tab.route) {
                        popUpTo(Routes.LIBRARY) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                icon = { Icon(tab.icon, contentDescription = null) },
                label = { Text(stringResource(tab.label)) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                    indicatorColor = MaterialTheme.colorScheme.primary,
                ),
            )
        }
    }
}
