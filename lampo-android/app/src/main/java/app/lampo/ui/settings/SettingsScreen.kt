package app.lampo.ui.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Redeem
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lampo.BuildConfig
import app.lampo.LampoApplication
import app.lampo.R
import app.lampo.ui.pro.CouponDialog
import app.lampo.data.ReaderFont
import app.lampo.data.ReaderTheme
import app.lampo.data.VolumeKeyAction
import app.lampo.ui.components.BoltMark
import app.lampo.ui.reader.LockableChip
import app.lampo.ui.reader.SectionLabel
import app.lampo.ui.reader.ToggleRow
import app.lampo.ui.reader.fontName
import app.lampo.ui.reader.themeName
import app.lampo.ui.theme.LampoTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    onPro: () -> Unit,
    onPrivacy: () -> Unit,
    onLicenses: () -> Unit,
    onHowItWorks: () -> Unit,
    bottomBar: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val app = context.applicationContext as LampoApplication
    val settings by app.settings.settings.collectAsStateWithLifecycle()
    val isPro by app.pro.isPro.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val exportedMsg = stringResource(R.string.backup_done)
    val restoredMsg = stringResource(R.string.restore_done)
    val failedMsg = stringResource(R.string.backup_failed)

    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching { app.backup.export(uri) }.isSuccess }
            snackbar.showSnackbar(if (ok) exportedMsg else failedMsg)
        }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val n = withContext(Dispatchers.IO) { runCatching { app.backup.import(uri) }.getOrNull() }
            snackbar.showSnackbar(if (n != null) restoredMsg.format(n) else failedMsg)
        }
    }

    Scaffold(bottomBar = bottomBar, snackbarHost = { SnackbarHost(snackbar) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.displaySmall, modifier = Modifier.padding(top = 20.dp, bottom = 16.dp))

            // Pro
            Surface(
                onClick = onPro,
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.background,
            ) {
                Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    BoltMark(size = 52.dp, bolt = MaterialTheme.colorScheme.onPrimary, guides = MaterialTheme.colorScheme.background.copy(alpha = 0.4f))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(if (isPro) R.string.pro_active else R.string.pro_get), style = MaterialTheme.typography.titleLarge)
                        Text(stringResource(if (isPro) R.string.pro_thanks else R.string.pro_pitch_short), style = MaterialTheme.typography.bodyMedium)
                    }
                    if (isPro) Icon(Icons.Rounded.Verified, null, tint = MaterialTheme.colorScheme.onPrimary)
                }
            }
            if (!isPro) {
                var showCoupon by remember { mutableStateOf(false) }
                if (showCoupon) CouponDialog(onDismiss = { showCoupon = false })
                Row_(Icons.Rounded.Redeem, stringResource(R.string.coupon_button), stringResource(R.string.coupon_settings_desc)) { showCoupon = true }
            }

            Header(stringResource(R.string.section_reading))
            SectionLabel(stringResource(R.string.theme))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReaderTheme.entries.forEach { t ->
                    LockableChip(themeName(t), settings.theme == t, t.pro && !isPro) {
                        if (t.pro && !isPro) onPro() else app.settings.update { it.copy(theme = t) }
                    }
                }
            }
            SectionLabel(stringResource(R.string.font))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReaderFont.entries.forEach { f ->
                    LockableChip(fontName(f), settings.font == f, f.pro && !isPro) {
                        if (f.pro && !isPro) onPro() else app.settings.update { it.copy(font = f) }
                    }
                }
            }
            SectionLabel(stringResource(R.string.volume_keys))
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                VolumeKeyAction.entries.forEachIndexed { i, v ->
                    SegmentedButton(
                        selected = settings.volumeKeys == v,
                        onClick = { app.settings.update { it.copy(volumeKeys = v) } },
                        shape = SegmentedButtonDefaults.itemShape(i, VolumeKeyAction.entries.size),
                    ) {
                        Text(
                            stringResource(
                                when (v) {
                                    VolumeKeyAction.OFF -> R.string.volume_off
                                    VolumeKeyAction.SPEED -> R.string.volume_speed
                                    VolumeKeyAction.NAVIGATE -> R.string.volume_navigate
                                }
                            )
                        )
                    }
                }
            }
            ToggleRow(stringResource(R.string.punctuation_pause), stringResource(R.string.punctuation_pause_desc), settings.punctuationPause) { v ->
                app.settings.update { it.copy(punctuationPause = v) }
            }
            ToggleRow(stringResource(R.string.length_weighting), stringResource(R.string.length_weighting_desc), settings.lengthWeighting) { v ->
                app.settings.update { it.copy(lengthWeighting = v) }
            }
            ToggleRow(stringResource(R.string.highlight_orp), stringResource(R.string.highlight_orp_desc), settings.highlightOrp) { v ->
                app.settings.update { it.copy(highlightOrp = v) }
            }
            ToggleRow(stringResource(R.string.ramp_up), stringResource(R.string.ramp_up_desc), settings.rampUp) { v ->
                app.settings.update { it.copy(rampUp = v) }
            }

            Header(stringResource(R.string.section_data))
            Row_(Icons.Rounded.Backup, stringResource(R.string.backup_export), stringResource(R.string.backup_export_desc), pro = !isPro) {
                if (isPro) exporter.launch("lampo-backup-${LocalDate.now()}.zip") else onPro()
            }
            Row_(Icons.Rounded.Restore, stringResource(R.string.backup_import), stringResource(R.string.backup_import_desc), pro = !isPro) {
                if (isPro) importer.launch(arrayOf("application/zip", "application/octet-stream")) else onPro()
            }
            Text(
                stringResource(R.string.auto_backup_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )

            Header(stringResource(R.string.section_app))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Row_(Icons.Rounded.Language, stringResource(R.string.app_language), stringResource(R.string.app_language_desc)) {
                    runCatching {
                        context.startActivity(Intent(Settings.ACTION_APP_LOCALE_SETTINGS, Uri.fromParts("package", context.packageName, null)))
                    }
                }
            }
            Row_(Icons.AutoMirrored.Rounded.HelpOutline, stringResource(R.string.how_it_works), null, onClick = onHowItWorks)
            Row_(Icons.Rounded.Star, stringResource(R.string.rate_app), null) {
                val id = context.packageName
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$id")))
                } catch (e: ActivityNotFoundException) {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$id")))
                }
            }
            val shareText = stringResource(R.string.share_app_text, "https://play.google.com/store/apps/details?id=${context.packageName}")
            Row_(Icons.Rounded.Share, stringResource(R.string.share_app), null) {
                context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, shareText), null))
            }
            Row_(Icons.Rounded.PrivacyTip, stringResource(R.string.privacy_policy), null, onClick = onPrivacy)
            Row_(Icons.Rounded.Code, stringResource(R.string.licenses), null, onClick = onLicenses)

            if (BuildConfig.DEBUG) {
                Header("Debug")
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Pro (solo debug)", Modifier.weight(1f))
                    Switch(checked = isPro, onCheckedChange = { app.pro.setProForTesting(it) })
                }
            }
            Text(
                stringResource(R.string.version, BuildConfig.VERSION_NAME),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.outline,
                modifier = Modifier.padding(16.dp),
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun Header(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelLarge,
        color = LampoTheme.colors.pivot,
        modifier = Modifier.padding(top = 28.dp, bottom = 4.dp),
    )
}

@Composable
private fun Row_(icon: ImageVector, title: String, subtitle: String?, pro: Boolean = false, onClick: () -> Unit) {
    ListItem(
        headlineContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title)
                if (pro) {
                    Spacer(Modifier.width(8.dp))
                    app.lampo.ui.components.ProBadge()
                }
            }
        },
        supportingContent = subtitle?.let { { Text(it) } },
        leadingContent = { Icon(icon, null, Modifier.size(24.dp)) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClick = onClick),
    )
}
