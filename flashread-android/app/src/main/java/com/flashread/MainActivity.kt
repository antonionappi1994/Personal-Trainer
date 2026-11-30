package com.flashread

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.flashread.ui.FlashReadTheme
import com.flashread.ui.ImportDialog
import com.flashread.ui.LibraryEvent
import com.flashread.ui.LibraryScreen
import com.flashread.ui.LibraryViewModel
import com.flashread.ui.ReaderScreen
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    /** File ricevuto da "Apri con" / "Condividi", in attesa di importazione. */
    private val pendingUri = MutableStateFlow<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handleIntent(intent)
        setContent {
            AppRoot(pendingUri) { pendingUri.value = null }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        val uri = when (intent?.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> if (Build.VERSION.SDK_INT >= 33) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_STREAM)
            }
            else -> null
        }
        if (uri != null) pendingUri.value = uri
    }
}

private const val LIBRARY = "library"

@Composable
private fun AppRoot(pendingUri: StateFlow<Uri?>, onUriConsumed: () -> Unit) {
    val libraryVm: LibraryViewModel = viewModel()
    val app = libraryVm.getApplication<FlashReadApplication>()
    val settings by app.repository.settings.collectAsStateWithLifecycle()

    FlashReadTheme(settings.theme) {
        val nav = rememberNavController()
        val snackbar = remember { SnackbarHostState() }
        val importing by libraryVm.importing.collectAsStateWithLifecycle()
        val uri by pendingUri.collectAsStateWithLifecycle()

        LaunchedEffect(uri) {
            uri?.let {
                libraryVm.import(it)
                onUriConsumed()
            }
        }
        LaunchedEffect(libraryVm) {
            libraryVm.events.collect { event ->
                when (event) {
                    is LibraryEvent.Open -> nav.navigate("reader/${event.bookId}") {
                        popUpTo(LIBRARY)
                        launchSingleTop = true
                    }
                    is LibraryEvent.Error -> launch { snackbar.showSnackbar(event.message) }
                }
            }
        }

        NavHost(navController = nav, startDestination = LIBRARY) {
            composable(LIBRARY) {
                LibraryScreen(libraryVm, snackbar, onOpen = { id -> nav.navigate("reader/$id") })
            }
            composable(
                route = "reader/{bookId}",
                arguments = listOf(navArgument("bookId") { type = NavType.StringType }),
            ) {
                ReaderScreen(onBack = { nav.popBackStack(LIBRARY, inclusive = false) })
            }
        }

        importing?.let { ImportDialog(it) }
    }
}
