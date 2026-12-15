package app.lampo.ui.pro

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Redeem
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.ViewWeek
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lampo.LampoApplication
import app.lampo.R
import app.lampo.billing.PurchaseStatus
import app.lampo.ui.components.boltPath
import app.lampo.ui.theme.Brand
import app.lampo.ui.theme.LampoTheme
import kotlinx.coroutines.launch

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** Pagina di acquisto di Lampo Pro (acquisto unico, nessun abbonamento). */
@Composable
fun PaywallScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as LampoApplication
    val isPro by app.pro.isPro.collectAsStateWithLifecycle()
    val price by app.pro.price.collectAsStateWithLifecycle()
    val status by app.pro.status.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var showCoupon by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    if (showCoupon) CouponDialog(onDismiss = { showCoupon = false })

    LaunchedEffect(Unit) { app.pro.clearStatus(); runCatching { app.pro.refresh() } }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brand.Ink)
    ) {
        // Bagliore del lampo
        Canvas(Modifier.fillMaxWidth().height(360.dp)) {
            drawCircle(
                Brush.radialGradient(listOf(Brand.Voltage.copy(alpha = 0.35f), Brand.Voltage.copy(alpha = 0f)), center = Offset(size.width / 2, size.height * 0.45f), radius = size.width * 0.6f),
                radius = size.width * 0.6f,
                center = Offset(size.width / 2, size.height * 0.45f),
            )
            val s = size.height * 0.5f
            translate(left = size.width / 2 - s / 2, top = size.height * 0.45f - s / 2) {
                drawPath(boltPath(s), Brand.Voltage)
            }
        }
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, stringResource(R.string.close), tint = Brand.Paper) }
            }
            Spacer(Modifier.height(260.dp))
            Text(
                stringResource(R.string.pro_title),
                style = MaterialTheme.typography.displayMedium,
                color = Brand.Paper,
                textAlign = TextAlign.Center,
            )
            Text(
                stringResource(R.string.pro_subtitle),
                style = MaterialTheme.typography.bodyLarge,
                color = Brand.Paper.copy(alpha = 0.75f),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp, bottom = 24.dp),
            )
            Column(Modifier.widthIn(max = 520.dp)) {
                Feature(Icons.Rounded.AllInclusive, R.string.pro_f_books)
                Feature(Icons.Rounded.Speed, R.string.pro_f_speed)
                Feature(Icons.Rounded.ViewWeek, R.string.pro_f_chunks)
                Feature(Icons.Rounded.FitnessCenter, R.string.pro_f_training)
                Feature(Icons.Rounded.DocumentScanner, R.string.pro_f_ocr)
                Feature(Icons.Rounded.Palette, R.string.pro_f_themes)
                Feature(Icons.Rounded.Insights, R.string.pro_f_stats)
                Feature(Icons.Rounded.Backup, R.string.pro_f_backup)
            }
            Spacer(Modifier.height(28.dp))
            if (isPro) {
                Text(stringResource(R.string.pro_thanks), style = MaterialTheme.typography.titleLarge, color = Brand.Voltage, textAlign = TextAlign.Center)
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = onClose,
                    colors = ButtonDefaults.buttonColors(containerColor = Brand.Voltage, contentColor = Brand.Ink),
                    modifier = Modifier.fillMaxWidth().widthIn(max = 520.dp).height(56.dp),
                ) { Text(stringResource(R.string.pro_start_reading), style = MaterialTheme.typography.titleMedium) }
            } else {
                Button(
                    onClick = { context.findActivity()?.let { app.pro.purchase(it) } },
                    enabled = status != PurchaseStatus.PENDING,
                    colors = ButtonDefaults.buttonColors(containerColor = Brand.Voltage, contentColor = Brand.Ink),
                    modifier = Modifier.fillMaxWidth().widthIn(max = 520.dp).height(60.dp),
                ) {
                    if (status == PurchaseStatus.PENDING) {
                        CircularProgressIndicator(Modifier.size(20.dp), color = Brand.Ink, strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                    }
                    Text(
                        if (price != null) stringResource(R.string.pro_buy_price, price!!) else stringResource(R.string.pro_buy),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                Text(
                    stringResource(R.string.pro_once),
                    style = MaterialTheme.typography.bodySmall,
                    color = Brand.Paper.copy(alpha = 0.7f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 10.dp),
                )
                val message = when (status) {
                    PurchaseStatus.PENDING -> R.string.pro_pending
                    PurchaseStatus.ERROR -> R.string.pro_error
                    PurchaseStatus.UNAVAILABLE -> R.string.pro_unavailable
                    PurchaseStatus.IDLE -> null
                }
                if (message != null) {
                    Text(
                        stringResource(message),
                        style = MaterialTheme.typography.bodyMedium,
                        color = LampoTheme.colors.pivot,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
                TextButton(onClick = { scope.launch { runCatching { app.pro.refresh() } } }) {
                    Text(stringResource(R.string.pro_restore), color = Brand.Paper)
                }
                TextButton(onClick = { showCoupon = true }) {
                    Icon(Icons.Rounded.Redeem, null, tint = Brand.Voltage, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.coupon_button), color = Brand.Voltage)
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun Feature(icon: ImageVector, text: Int) {
    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(36.dp).background(Brand.Voltage.copy(alpha = 0.14f), CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Brand.Voltage, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(14.dp))
        Text(stringResource(text), style = MaterialTheme.typography.bodyLarge, color = Brand.Paper)
    }
}
