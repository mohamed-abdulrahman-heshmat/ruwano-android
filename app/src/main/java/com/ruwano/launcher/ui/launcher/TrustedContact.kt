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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import com.ruwano.launcher.ui.RuwanoCard
import com.ruwano.launcher.ui.RuwanoLightGray
import com.ruwano.launcher.ui.TonalButton
import kotlinx.coroutines.launch

/** One person the user chose to reach in a hard moment. Kept on this phone only; never sent anywhere. */
private data class Trusted(val name: String, val number: String)

private const val FILE = "ruwano_trusted"

/** True when a trusted person is chosen, so the break's confirm can say when there is no one to call. */
internal fun trustedChosen(context: Context): Boolean = load(context) != null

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

private val WHATSAPP_PACKAGES = listOf("com.whatsapp", "com.whatsapp.w4b")

/** The installed WhatsApp (or WhatsApp Business) package, or null. Needs the <queries> entries in the manifest. */
private fun whatsAppPackage(context: Context): String? = WHATSAPP_PACKAGES.firstOrNull { pkg ->
    runCatching { context.packageManager.getPackageInfo(pkg, 0) }.isSuccess
}

/**
 * WhatsApp needs the number with its country code and no symbols. A number saved with "+" or "00" already has
 * it; a local one (for example 01...) gets the country of the SIM, else of the phone's region. Null when the
 * number cannot be made international: the button is then hidden instead of opening a wrong chat.
 */
private fun whatsAppDigits(context: Context, number: String): String? {
    val trimmed = number.trim()
    val international = when {
        trimmed.startsWith("+") -> trimmed
        trimmed.startsWith("00") -> "+" + trimmed.drop(2)
        else -> {
            val tm = context.getSystemService(android.telephony.TelephonyManager::class.java)
            val iso = tm?.simCountryIso?.takeIf { it.isNotBlank() }?.uppercase()
                ?: java.util.Locale.getDefault().country.takeIf { it.isNotBlank() }
                ?: return null
            android.telephony.PhoneNumberUtils.formatNumberToE164(trimmed, iso) ?: return null
        }
    }
    val digits = international.filter { it.isDigit() }
    return digits.takeIf { it.length in 8..15 }
}

/**
 * SU-03: "Someone you trust", as a button, not only advice. Call opens the dialer with the number filled in; the
 * person still presses Call there, and Ruwano calls no one. WhatsApp shows only when it is installed and the number
 * can be made international. There is no SMS button: the dialer is the one main action.
 */
@Composable
internal fun TrustedContactCard(
    callOnly: Boolean = false,
    beforeCall: () -> Unit = {},
    /** Opens WhatsApp under its own rules (paused, hidden, approved); null opens it directly. */
    onOpenApp: ((Intent, Int?) -> Unit)? = null,
    /** A new value opens the contact picker, asked from elsewhere on the page (the break's confirm dialog). */
    pickRequest: Int = 0,
) {
    val context = LocalContext.current
    var who by remember { mutableStateOf(load(context)) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val pick = rememberLauncherForActivityResult(PickPhone) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        // The contacts app answers in its own process: asked off the main thread.
        scope.launch {
            val t = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { read(context, uri) } ?: return@launch
            save(context, t)
            who = t
        }
    }
    androidx.compose.runtime.LaunchedEffect(pickRequest) { if (pickRequest > 0 && !callOnly) runCatching { pick.launch(Unit) } }
    fun open(intent: Intent) {
        // No phone app or WhatsApp to take it: said, so a hard moment's tap never does nothing.
        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure {
            android.widget.Toast.makeText(context, R.string.trusted_open_failed, android.widget.Toast.LENGTH_LONG).show()
        }
    }
    // During bedtime the contact picker (the Contacts app) is closed too: the card shows only a person already chosen.
    if (callOnly && who == null) return
    RuwanoCard(padded = true) {
        CardTitle(stringResource(R.string.trusted_title))
        val t = who
        val whatsApp = remember(t) { t?.let { whatsAppPackage(context)?.let { pkg -> whatsAppDigits(context, it.number)?.let { d -> pkg to d } } } }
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
                    {
                        beforeCall()
                        open(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", t.number, null)))
                    },
                    Modifier.weight(1f),
                )
                if (whatsApp != null && !callOnly) {
                    val (pkg, digits) = whatsApp
                    TonalButton(
                        stringResource(R.string.trusted_whatsapp),
                        {
                            val chat = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$digits")).setPackage(pkg)
                            if (onOpenApp != null) onOpenApp(chat, R.string.trusted_open_failed) else open(chat)
                        },
                        Modifier.weight(1f),
                        compact = true,
                    )
                }
            }
            if (!callOnly) {
                Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    com.ruwano.launcher.ui.TextAction(stringResource(R.string.trusted_change)) { runCatching { pick.launch(Unit) } }
                    // Coral: it removes something. In muted gray it read as a note, not as something to tap.
                    com.ruwano.launcher.ui.TextAction(stringResource(R.string.trusted_remove), com.ruwano.launcher.ui.RuwanoCoral) {
                        save(context, null)
                        who = null
                    }
                }
            }
        }
    }
}
