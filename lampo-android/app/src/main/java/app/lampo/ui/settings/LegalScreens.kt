package app.lampo.ui.settings

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.lampo.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LegalScaffold(title: String, onBack: () -> Unit, content: @Composable (Modifier) -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.back)) }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding -> content(Modifier.fillMaxSize().padding(padding)) }
}

/** Informativa sulla privacy, leggibile anche offline. */
@Composable
fun PrivacyScreen(onBack: () -> Unit) {
    LegalScaffold(stringResource(R.string.privacy_policy), onBack) { m ->
        Column(m.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
            Text(stringResource(R.string.privacy_updated), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            // Blocchi separati da una riga vuota; nei blocchi di più righe la prima è il titolo.
            stringResource(R.string.privacy_body).split("\n\n").forEach { block ->
                val lines = block.split("\n", limit = 2)
                if (lines.size == 2) {
                    Text(lines[0], style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
                    Text(lines[1], style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 24.sp))
                } else {
                    Text(block, style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 24.sp))
                }
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}

private class License(val name: String, val detail: String, val license: String, val raw: Int?)

/** Licenze dei componenti open source e dei caratteri inclusi. */
@Composable
fun LicensesScreen(onBack: () -> Unit) {
    val items = remember {
        listOf(
            License("PdfBox-Android", "Tom Roush, The Apache Software Foundation", "Apache License 2.0", R.raw.license_apache2),
            License("jsoup", "Jonathan Hedley", "MIT License", R.raw.license_mit_jsoup),
            License("Android Jetpack, Jetpack Compose, Material Icons", "The Android Open Source Project", "Apache License 2.0", R.raw.license_apache2),
            License("Kotlin, kotlinx.coroutines", "JetBrains s.r.o.", "Apache License 2.0", R.raw.license_apache2),
            License("Google Play Billing Library", "Google LLC", "Android Software Development Kit License — developer.android.com/studio/terms", null),
            License("ML Kit Text Recognition", "Google LLC", "ML Kit Terms of Service — developers.google.com/ml-kit/terms", null),
            License("Bricolage Grotesque", "The Bricolage Grotesque Project Authors", "SIL Open Font License 1.1", R.raw.license_ofl_bricolage),
            License("Atkinson Hyperlegible", "Braille Institute of America", "SIL Open Font License 1.1", R.raw.license_ofl_atkinson),
            License("Literata", "The Literata Project Authors", "SIL Open Font License 1.1", R.raw.license_ofl_literata),
            License("JetBrains Mono", "The JetBrains Mono Project Authors", "SIL Open Font License 1.1", R.raw.license_ofl_jbmono),
            License("OpenDyslexic", "Abbie Gonzalez", "SIL Open Font License 1.1", R.raw.license_ofl_opendyslexic),
        )
    }
    val context = LocalContext.current
    LegalScaffold(stringResource(R.string.licenses), onBack) { m ->
        LazyColumn(m.padding(horizontal = 20.dp)) {
            item {
                Text(stringResource(R.string.licenses_intro), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 12.dp))
            }
            items(items) { item ->
                var open by remember { mutableStateOf(false) }
                Column(Modifier.fillMaxWidth().clickable(enabled = item.raw != null) { open = !open }.padding(vertical = 12.dp).animateContentSize()) {
                    Text(item.name, style = MaterialTheme.typography.titleMedium)
                    Text("${item.detail} · ${item.license}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (open && item.raw != null) {
                        val text = remember(item.raw) { context.resources.openRawResource(item.raw).bufferedReader().use { it.readText() } }
                        Spacer(Modifier.height(8.dp))
                        Text(text, fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 15.sp)
                    }
                }
                HorizontalDivider()
            }
        }
    }
}
