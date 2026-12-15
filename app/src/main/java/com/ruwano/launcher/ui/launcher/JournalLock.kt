package com.ruwano.launcher.ui.launcher

import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import android.os.CancellationSignal
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.edit
import com.ruwano.launcher.R

/**
 * SU-07: the journal can ask for the phone's own lock (fingerprint, face, PIN, pattern or password) before it
 * opens. Off unless the person turns it on, and only offered on a phone that has a screen lock. Android checks
 * the lock itself; Ruwano never sees the fingerprint or the code. No extra library: Android's own prompt.
 */
internal object JournalLock {
    private const val FILE = "ruwano_journal_lock"
    private const val KEY = "on"

    fun available(context: Context): Boolean =
        context.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true

    fun on(context: Context): Boolean =
        available(context) && context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY, false)

    /** The journal was opened through [rememberJournalOpener] in this process. Not saved: a restart asks again. */
    @Volatile var opened = false

    /** The journal may be on screen: the lock is off, or it was opened through the lock. */
    fun mayShow(context: Context): Boolean = opened || !on(context)

    fun set(context: Context, on: Boolean) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit { putBoolean(KEY, on) }
}

/**
 * Returns a function that opens the journal: at once when the lock is off, after the phone's lock otherwise.
 * A cancelled or failed check leaves the person where they were.
 */
@Composable
internal fun rememberJournalOpener(open: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val newSignal = rememberPromptSignal()
    val title = stringResource(R.string.journal_lock_title)
    val legacy = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == android.app.Activity.RESULT_OK) open()
    }
    return {
        when {
            !JournalLock.on(context) -> open()
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> {
                val prompt = android.hardware.biometrics.BiometricPrompt.Builder(context)
                    .setTitle(title)
                    .setAllowedAuthenticators(
                        android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_WEAK or
                            android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL,
                    )
                    .build()
                runCatching {
                    prompt.authenticate(
                        newSignal(),
                        context.mainExecutor,
                        object : android.hardware.biometrics.BiometricPrompt.AuthenticationCallback() {
                            override fun onAuthenticationSucceeded(result: android.hardware.biometrics.BiometricPrompt.AuthenticationResult?) =
                                open()
                        },
                    )
                }.onFailure { sayPromptFailed(context) }
            }
            else -> {
                @Suppress("DEPRECATION")
                val ask = context.getSystemService(KeyguardManager::class.java)?.createConfirmDeviceCredentialIntent(title, null)
                if (ask == null) open() else runCatching { legacy.launch(ask) }
            }
        }
    }
}

/**
 * The day counter's own lock, the same idea as [JournalLock]: when on, changing the count (a setback, the start
 * day, or turning this lock off) asks for the phone's own lock first, so someone else holding the phone cannot
 * change it. Starting a counter that is not running is not locked.
 */
internal object CounterLock {
    private const val FILE = "ruwano_counter_lock"
    private const val KEY = "on"

    fun on(context: Context): Boolean =
        JournalLock.available(context) && context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY, false)

    fun set(context: Context, on: Boolean) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit { putBoolean(KEY, on) }
}

/**
 * Returns a gate: `gate(action)` runs [action] at once when [locked] says no lock, or after the phone's own lock
 * otherwise. A cancelled or failed check runs nothing.
 */
@Composable
internal fun rememberPhoneLockGate(title: String, locked: (Context) -> Boolean): (() -> Unit) -> Unit {
    val context = LocalContext.current
    val newSignal = rememberPromptSignal()
    val pending = androidx.compose.runtime.remember { arrayOfNulls<() -> Unit>(1) }
    val legacy = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val run = pending[0]
        pending[0] = null
        if (r.resultCode == android.app.Activity.RESULT_OK) run?.invoke()
    }
    return { action ->
        when {
            !locked(context) -> action()
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> {
                val prompt = android.hardware.biometrics.BiometricPrompt.Builder(context)
                    .setTitle(title)
                    .setAllowedAuthenticators(
                        android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_WEAK or
                            android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL,
                    )
                    .build()
                runCatching {
                    prompt.authenticate(
                        newSignal(),
                        context.mainExecutor,
                        object : android.hardware.biometrics.BiometricPrompt.AuthenticationCallback() {
                            override fun onAuthenticationSucceeded(result: android.hardware.biometrics.BiometricPrompt.AuthenticationResult?) =
                                action()
                        },
                    )
                }.onFailure { sayPromptFailed(context) }
            }
            else -> {
                @Suppress("DEPRECATION")
                val ask = context.getSystemService(KeyguardManager::class.java)?.createConfirmDeviceCredentialIntent(title, null)
                if (ask == null) {
                    action()
                } else {
                    pending[0] = action
                    runCatching { legacy.launch(ask) }
                }
            }
        }
    }
}

/** The phone's own lock could not be asked (Android refused the prompt): said, instead of a tap that does nothing. */
private fun sayPromptFailed(context: android.content.Context) {
    android.widget.Toast.makeText(context.applicationContext, com.ruwano.launcher.R.string.lock_prompt_failed, android.widget.Toast.LENGTH_LONG).show()
}

/**
 * The phone-lock prompt in flight, cancelled when the screen that asked leaves composition: a check passed after the
 * person pressed Home used to run its action on a page that was gone (council review).
 */
@Composable
private fun rememberPromptSignal(): () -> CancellationSignal {
    val held = androidx.compose.runtime.remember { arrayOfNulls<CancellationSignal>(1) }
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose {
            held[0]?.cancel()
            held[0] = null
        }
    }
    return {
        held[0]?.cancel()
        CancellationSignal().also { held[0] = it }
    }
}
