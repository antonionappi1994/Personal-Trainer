package app.lampo.ui.pro

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import app.lampo.LampoApplication
import app.lampo.R

/** Finestra per inserire un coupon che sblocca Lampo Pro gratuitamente. */
@Composable
fun CouponDialog(onDismiss: () -> Unit, onRedeemed: () -> Unit = {}) {
    val app = LocalContext.current.applicationContext as LampoApplication
    var code by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    val submit = {
        if (app.pro.redeemCoupon(code)) done = true else error = true
    }
    if (done) {
        AlertDialog(
            onDismissRequest = { onDismiss(); onRedeemed() },
            title = { Text(stringResource(R.string.coupon_success_title)) },
            text = { Text(stringResource(R.string.coupon_success)) },
            confirmButton = { TextButton(onClick = { onDismiss(); onRedeemed() }) { Text(stringResource(R.string.ok)) } },
        )
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.coupon_title)) },
        text = {
            Column {
                Text(stringResource(R.string.coupon_desc), style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it; error = false },
                    label = { Text(stringResource(R.string.coupon_field)) },
                    singleLine = true,
                    isError = error,
                    supportingText = if (error) {
                        { Text(stringResource(R.string.coupon_invalid)) }
                    } else null,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp).testTag("coupon_field"),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { submit() }, enabled = code.isNotBlank()) { Text(stringResource(R.string.coupon_redeem)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
