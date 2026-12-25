package com.ruwano.launcher.shots

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.ruwano.launcher.HomeScreen
import com.ruwano.launcher.core.AppInfo
import com.ruwano.launcher.core.Mode
import com.ruwano.launcher.ui.ProtectionUi
import com.ruwano.launcher.ui.RuwanoSurfaceScreen
import com.ruwano.launcher.ui.RuwanoTheme
import com.ruwano.launcher.ui.protection.PinPromptScreen
import java.io.File
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What the screenshot tests share: one screen drawn to a PNG file, and the pages that several of them show. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = PHONE)
abstract class ShotTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun onlyWhenAsked() = assumeTrue(System.getProperty("ruwano.shots") == "true")

    protected val now = 1_763_900_000_000L

    protected val favorites = listOf(
        AppInfo("Phone", "com.android.dialer", essential = true),
        AppInfo("Messages", "com.google.android.apps.messaging"),
        AppInfo("Camera", "com.android.camera", essential = true),
        AppInfo("Maps", "com.google.android.apps.maps"),
        AppInfo("Quran", "com.quran.labs"),
        AppInfo("Calendar", "com.google.android.calendar"),
    )

    /** Home's most. */
    protected val eightFavorites = (favorites + favorites).take(8).mapIndexed { i, a -> a.copy(packageName = "p$i") }

    protected fun shot(name: String, act: () -> Unit = {}, content: @Composable () -> Unit) {
        compose.setContent {
            RuwanoTheme { Box(Modifier.fillMaxSize().background(RuwanoSurfaceScreen)) { content() } }
        }
        compose.waitForIdle()
        act()
        compose.waitForIdle()
        // Drawn in software straight from the window: PixelCopy (captureToImage) never answers under Robolectric.
        // A page that is a dialog is a window of its own: the last one opened is the one on top.
        val view = (org.robolectric.shadows.ShadowDialog.getLatestDialog()?.window ?: compose.activity.window).decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        val dir = File(System.getProperty("ruwano.shotsDir") ?: "build/design-shots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Composable
    protected fun Home() = HomeScreen(
        nowMs = now,
        favorites = favorites,
        onOpenApp = {},
        onLongPressApp = {},
        onOpenList = {},
        onOpenSettings = {},
    )

    /** Android's largest text. */
    @Composable
    protected fun Large(content: @Composable () -> Unit) {
        val d = androidx.compose.ui.platform.LocalDensity.current
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density, 2f),
            content = content,
        )
    }

    @Composable
    protected fun Pin() =
        PinPromptScreen(ProtectionUi(pinEntry = "123"), onDigit = {}, onDelete = {}, onSubmit = {}, onForgot = {}, onBack = {})
}

internal const val PHONE = "w411dp-h891dp-xxhdpi"

/** A small phone: the least room a page gets. */
internal const val SMALL = "w360dp-h640dp-xhdpi"

internal const val LONG = "w411dp-h4600dp-hdpi"
