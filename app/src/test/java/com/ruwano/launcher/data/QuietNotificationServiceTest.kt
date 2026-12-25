package com.ruwano.launcher.data

import android.app.Application
import android.app.Notification
import android.content.ComponentName
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.provider.Settings
import android.service.notification.StatusBarNotification
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter.from

/** The listener itself, with Android's side played by Robolectric: what leaves the shade when a switch changes. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class QuietNotificationServiceTest {
    private val context: Application = ApplicationProvider.getApplicationContext()

    @Before
    fun allowAccessAndInstallAChatApp() {
        AppPrefsStore.init(context)
        AppPrefsStore.update { it.setOtherNotices(true) }
        Settings.Secure.putString(
            context.contentResolver,
            "enabled_notification_listeners",
            ComponentName(context, QuietNotificationService::class.java).flattenToString(),
        )
        shadowOf(context.packageManager).installPackage(
            PackageInfo().apply {
                packageName = "com.chat"
                applicationInfo = ApplicationInfo().apply { packageName = "com.chat" }
            },
        )
    }

    @Test
    fun switchingOtherAppsOffClearsWhatAlreadyShows() {
        val service = Robolectric.buildService(QuietNotificationService::class.java).create().get()
        service.onListenerConnected()
        val shade = shadowOf(service)
        shade.addActiveNotification(posted(1, Notification.CATEGORY_MESSAGE))
        shade.addActiveNotification(posted(2, Notification.CATEGORY_MISSED_CALL))

        AppPrefsStore.update { it.setOtherNotices(false) }
        QuietNotificationService.refresh(context)

        // The check runs on the listener's own thread.
        val end = System.currentTimeMillis() + 10_000
        while (service.activeNotifications.size > 1 && System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }
        // The message is gone; the missed call stays.
        assertEquals(listOf(2), service.activeNotifications.map { it.id })
    }

    // Posted by this phone's own user: Robolectric's short form says "the current user", which the listener leaves alone.
    private fun posted(id: Int, category: String): StatusBarNotification {
        val notice = Notification.Builder(context, "chat").setCategory(category).build()
        return ReflectionHelpers.callConstructor(
            StatusBarNotification::class.java,
            from(String::class.java, "com.chat"),
            from(String::class.java, "com.chat"),
            from(Int::class.javaPrimitiveType, id),
            from(String::class.java, null),
            from(Int::class.javaPrimitiveType, 10_001),
            from(Int::class.javaPrimitiveType, 1),
            from(Int::class.javaPrimitiveType, 0),
            from(Notification::class.java, notice),
            from(UserHandle::class.java, Process.myUserHandle()),
            from(Long::class.javaPrimitiveType, 0L),
        )
    }
}
