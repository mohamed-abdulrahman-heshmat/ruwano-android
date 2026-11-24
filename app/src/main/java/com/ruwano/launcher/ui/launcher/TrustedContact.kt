package com.ruwano.launcher.ui.launcher

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import com.ruwano.launcher.R
import com.ruwano.launcher.ui.PrimaryButton
import com.ruwano.launcher.ui.RuwanoAccent
import com.ruwano.launcher.ui.RuwanoCard
import com.ruwano.launcher.ui.RuwanoLightGray
import com.ruwano.launcher.ui.RuwanoMuted
import com.ruwano.launcher.ui.RuwanoWhite
import com.ruwano.launcher.ui.TonalButton

/** One person the user chose to reach in a hard moment. Kept on this phone only; never sent anywhere. */
private data class Trusted(val name: String, val number: String)

private const val FILE = "ruwano_trusted"

private fun load(context: Context): Trusted? {
    val p = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    val number = p.getString("number", null) ?: return null
    return Trusted(p.getString("name", null).orEmpty().ifBlank { number }, number)
}

private fun save(context: Context, t: Trusted?) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit {
    if (t == null) clear() else putString("name", t.name).putString("number", t.number)
}

/**
 * Android's own phone-number picker. It hands back only the one number chosen, with a short read grant for it,
 * so Ruwano needs no contacts permission and never sees the rest of the address book.
 */
private object PickPhone : ActivityResultContract<Unit, Uri?>() {
    override fun createIntent(context: Context, input: Unit) =
        Intent(Intent.ACTION_PICK).setType(ContactsContract.CommonDataKinds.Phone.CONTENT_TYPE)

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? =
        if (resultCode == android.app.Activity.RESULT_OK) intent?.data else null
}

private fun read(context: Context, uri: Uri): Trusted? = runCatching {
    context.contentResolver.query(
        uri,
        arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER),
        null,
        null,
        null,
    )?.use { c ->
        if (!c.moveToFirst()) return@use null
        val number = c.getString(1)?.trim().orEmpty()
        if (number.isEmpty()) null else Trusted(c.getString(0).orEmpty(), number)
    }
}.getOrNull()

/**
 * SU-03: "Contact someone you trust", as a button, not only advice. Call opens the dialer with the number filled
 * in, Message opens the messages app; the person still presses Call or Send there, and Ruwano sends nothing.
 */
@Composable
internal fun TrustedContactCard() {
    val context = LocalContext.current
    var who by remember { mutableStateOf(load(context)) }
    val pick = rememberLauncherForActivityResult(PickPhone) { uri ->
        val t = uri?.let { read(context, it) } ?: return@rememberLauncherForActivityResult
        save(context, t)
        who = t
    }
    fun open(intent: Intent) {
        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
    RuwanoCard(padded = true) {
        Text(stringResource(R.string.trusted_title), style = MaterialTheme.typography.titleMedium, color = RuwanoWhite)
        val t = who
        if (t == null) {
            Text(stringResource(R.string.trusted_body), style = MaterialTheme.typography.bodyMedium, color = RuwanoLightGray)
            Spacer(Modifier.height(12.dp))
            TonalButton(stringResource(R.string.trusted_choose), { runCatching { pick.launch(Unit) } })
        } else {
            Text(t.name, style = MaterialTheme.typography.bodyLarge, color = RuwanoLightGray)
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryButton(
                    stringResource(R.string.trusted_call),
                    { open(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", t.number, null))) },
                    Modifier.weight(1f),
                )
                TonalButton(
                    stringResource(R.string.trusted_message),
                    { open(Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", t.number, null))) },
                    Modifier.weight(1f),
                    compact = true,
                )
            }
            Row {
                TextButton(onClick = { runCatching { pick.launch(Unit) } }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.trusted_change), color = RuwanoAccent)
                }
                TextButton(onClick = { save(context, null); who = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.trusted_remove), color = RuwanoMuted)
                }
            }
        }
    }
}
