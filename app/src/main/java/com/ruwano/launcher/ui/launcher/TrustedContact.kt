package com.ruwano.launcher.ui.launcher

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import com.ruwano.launcher.R
import com.ruwano.launcher.core.TrustedPeople
import com.ruwano.launcher.core.TrustedPerson
import com.ruwano.launcher.ui.CardTitle
import com.ruwano.launcher.ui.RuwanoCard
import com.ruwano.launcher.ui.RuwanoSpace12
import com.ruwano.launcher.ui.RuwanoSpace4
import com.ruwano.launcher.ui.RuwanoSpace8
import com.ruwano.launcher.ui.RuwanoTextSecondary
import com.ruwano.launcher.ui.TonalButton
import kotlinx.coroutines.launch

private const val FILE = "ruwano_trusted"

/** The keys of each place in [TrustedPeople]. The first keeps the names it had when there was one person. */
private val KEYS = listOf("name" to "number", "name2" to "number2")

/** True when a trusted person is chosen, so the break's confirm can say when there is no one to call. */
internal fun trustedChosen(context: Context): Boolean = load(context).isNotEmpty()

/** Kept on this phone only; never sent anywhere. */
private fun load(context: Context): List<TrustedPerson> {
    val p = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    return KEYS.mapNotNull { (name, number) ->
        p.getString(number, null)?.let { TrustedPerson(p.getString(name, null).orEmpty().ifBlank { it }, it) }
    }
}

private fun save(context: Context, people: List<TrustedPerson>) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit {
    clear()
    people.zip(KEYS).forEach { (person, keys) -> putString(keys.first, person.name).putString(keys.second, person.number) }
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

private fun read(context: Context, uri: Uri): TrustedPerson? = runCatching {
    context.contentResolver.query(
        uri,
        arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER),
        null,
        null,
        null,
    )?.use { c ->
        if (!c.moveToFirst()) return@use null
        val number = c.getString(1)?.trim().orEmpty()
        if (number.isEmpty()) null else TrustedPerson(c.getString(0).orEmpty(), number)
    }
}.getOrNull()

internal val WHATSAPP_PACKAGES = listOf("com.whatsapp", "com.whatsapp.w4b")

/** The installed WhatsApp (or WhatsApp Business) package, or null. Needs the <queries> entries in the manifest. */
internal fun whatsAppPackage(context: Context): String? = WHATSAPP_PACKAGES.firstOrNull { pkg ->
    runCatching { context.packageManager.getPackageInfo(pkg, 0) }.isSuccess
}

/**
 * WhatsApp needs the number with its country code and no symbols. A number saved with "+" or "00" already has
 * it; a local one (for example 01...) gets the country of the SIM, else of the phone's region. Null when the
 * number cannot be made international: the button is then hidden instead of opening a wrong chat.
 */
private fun whatsAppDigits(context: Context, number: String): String? {
    // A contact saved with Arabic-Indic digits: ASCII digits first, so the "00" check and the link see the same
    // number. Left as they were, those digits went into the wa.me link as they are, and the chat did not open.
    val trimmed = number.trim().map { c -> c.digitToIntOrNull()?.let { '0' + it } ?: c }.joinToString("")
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
    var people by remember { mutableStateOf(load(context)) }
    // Which place the open picker fills. Saved: Android may end Ruwano while the Contacts app is in front.
    var picking by rememberSaveable { mutableIntStateOf(0) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val pick = rememberLauncherForActivityResult(PickPhone) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        // The contacts app answers in its own process: asked off the main thread.
        scope.launch {
            val t = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { read(context, uri) }
            if (t == null) {
                // Said, instead of the card staying as it was as if nothing had been chosen.
                android.widget.Toast.makeText(context, R.string.trusted_read_failed, android.widget.Toast.LENGTH_LONG).show()
                return@launch
            }
            people = TrustedPeople.put(people, picking, t)
            save(context, people)
        }
    }
    // Only a new request opens the picker. The card is built again when the page moves between its two frames (a
    // break starting or ending on this page): keyed on the value alone, the effect ran again with the old request and
    // the contact picker opened by itself.
    var pickHandled by remember { mutableIntStateOf(pickRequest) }
    fun choose(index: Int) {
        picking = index
        runCatching { pick.launch(Unit) }
    }
    androidx.compose.runtime.LaunchedEffect(pickRequest) {
        if (pickRequest != pickHandled) {
            pickHandled = pickRequest
            if (!callOnly) choose(people.size)
        }
    }
    fun open(intent: Intent) {
        // No phone app or WhatsApp to take it: said, so a hard moment's tap never does nothing.
        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure {
            android.widget.Toast.makeText(context, R.string.trusted_open_failed, android.widget.Toast.LENGTH_LONG).show()
        }
    }
    // During bedtime the contact picker (the Contacts app) is closed too: the card shows only a person already chosen.
    if (callOnly && people.isEmpty()) return
    RuwanoCard(padded = true) {
        CardTitle(stringResource(R.string.trusted_title))
        if (people.isEmpty()) {
            Text(stringResource(R.string.trusted_body), style = MaterialTheme.typography.bodyMedium, color = RuwanoTextSecondary)
            Spacer(Modifier.height(RuwanoSpace12))
            TonalButton(stringResource(R.string.trusted_choose), { choose(0) })
        }
        people.forEachIndexed { index, person ->
            if (index > 0) Spacer(Modifier.height(RuwanoSpace12))
            PersonRows(
                person = person,
                callOnly = callOnly,
                onChange = { choose(index) },
                onRemove = {
                    people = TrustedPeople.remove(people, index)
                    save(context, people)
                },
                onCall = {
                    beforeCall()
                    open(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", person.number, null)))
                },
                onChat = { chat -> if (onOpenApp != null) onOpenApp(chat, R.string.trusted_open_failed) else open(chat) },
            )
        }
        // One more, for when the first does not answer. A quiet button: with someone chosen, Call is what the card is for.
        if (!callOnly && people.isNotEmpty() && people.size < TrustedPeople.MAX) {
            com.ruwano.launcher.ui.SmallButton(stringResource(R.string.trusted_add), { choose(people.size) }, Modifier.padding(top = RuwanoSpace12))
        }
    }
}

/**
 * One person: the name with its menu on one line, Call and WhatsApp on the next. The buttons keep their place and size
 * whatever the name: beside a short name and under a long one, two people in one card had two layouts (owner, 2026-12-25).
 * During a break or bedtime ([callOnly]) there is one button, always at the end of the name's line. TalkBack hears the
 * name on each button, since two people have the same ones.
 */
@Composable
private fun PersonRows(
    person: TrustedPerson,
    callOnly: Boolean,
    onChange: () -> Unit,
    onRemove: () -> Unit,
    onCall: () -> Unit,
    onChat: (Intent) -> Unit,
) {
    val context = LocalContext.current
    val whatsApp = remember(person) {
        whatsAppPackage(context)?.let { pkg -> whatsAppDigits(context, person.number)?.let { d -> pkg to d } }
    }
    // A contact with no name shows its number: isolated as one left-to-right unit (LRI ... PDI), so on an
    // Arabic page "+20 100 123 4567" keeps its order instead of its groups being reversed.
    val shown = if (person.name == person.number) "\u2066" + person.number + "\u2069" else person.name
    // Change and Remove sat under the buttons as two links of equal weight, and one tap on Remove dropped the
    // person at once (owner, 2026-12-17). Both are rare, so they live in the menu beside the name: the card shows
    // one thing to do, Call, and Remove takes two deliberate taps.
    val call = stringResource(R.string.trusted_call)
    val callNamed = Modifier.semantics { contentDescription = "$call: $shown" }
    if (callOnly) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp),
            horizontalArrangement = Arrangement.spacedBy(RuwanoSpace12),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            Text(shown, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = RuwanoTextSecondary)
            com.ruwano.launcher.ui.SmallButton(call, onCall, callNamed)
        }
        return
    }
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(bottom = RuwanoSpace4), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Text(
            shown,
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
            color = RuwanoTextSecondary,
            maxLines = 2,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        )
        PersonMenu(shown, onChange, onRemove)
    }
    // Both as tall as the taller one: at large text only one of them wraps.
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(RuwanoSpace8)) {
        // Tonal: breathing, right above, is the page's one yellow button (DESIGN.md).
        TonalButton(call, onCall, callNamed.weight(1f).fillMaxHeight(), compact = true)
        if (whatsApp != null) {
            val (pkg, digits) = whatsApp
            val label = stringResource(R.string.trusted_whatsapp)
            TonalButton(
                label,
                { onChat(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$digits")).setPackage(pkg)) },
                Modifier.semantics { contentDescription = "$label: $shown" }.weight(1f).fillMaxHeight(),
                compact = true,
            )
        }
    }
}

/** Change and Remove, behind the three dots at the end edge of the name's line. */
@Composable
private fun PersonMenu(shown: String, onChange: () -> Unit, onRemove: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    // The dots stand on the card's edge, over the end of the buttons below; the room around them is for the touch.
    androidx.compose.foundation.layout.Box(Modifier.offset(x = 12.dp)) {
        androidx.compose.material3.IconButton({ menu = true }) {
            androidx.compose.material3.Icon(
                Icons.Filled.MoreVert,
                stringResource(R.string.trusted_more, shown),
                tint = com.ruwano.launcher.ui.RuwanoTextSecondary,
            )
        }
        androidx.compose.material3.DropdownMenu(
            menu,
            { menu = false },
            containerColor = com.ruwano.launcher.ui.RuwanoSurfaceHighest,
        ) {
            androidx.compose.material3.DropdownMenuItem(
                { Text(stringResource(R.string.trusted_change)) },
                {
                    menu = false
                    onChange()
                },
            )
            androidx.compose.material3.DropdownMenuItem(
                // Coral: it removes something.
                { Text(stringResource(R.string.trusted_remove), color = com.ruwano.launcher.ui.RuwanoStatusDanger) },
                {
                    menu = false
                    onRemove()
                },
            )
        }
    }
}
